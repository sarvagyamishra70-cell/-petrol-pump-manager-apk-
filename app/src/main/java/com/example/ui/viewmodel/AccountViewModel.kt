package com.example.ui.viewmodel

import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.UserProfile
import com.example.data.model.UserProfileSanitizer
import com.example.data.remote.AccountRepository
import com.example.data.remote.AccountUser
import com.example.data.remote.ConnectivityObserver
import com.example.data.remote.GoogleAuthHelper
import com.example.data.remote.PumpOperationContext
import com.example.data.remote.UserProfileSyncOutcome
import com.example.data.remote.mapAccountErrorToUserMessage
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AccountUiState(
  val isFirebaseAvailable: Boolean = true,
  val isSignedIn: Boolean = false,
  val isOnline: Boolean = true,
  val isSigningIn: Boolean = false,
  val isSigningOut: Boolean = false,
  val isSyncingProfile: Boolean = false,
  val userId: String = "",
  val displayName: String = "",
  val email: String = "",
  val photoUrl: String? = null,
  val profileSynced: Boolean = false,
  val createdAtMillis: Long? = null,
  val lastLoginAtMillis: Long? = null,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
)

private data class TransientAccountActionState(
  val ownerUid: String? = null,
  val isSigningIn: Boolean = false,
  val isSigningOut: Boolean = false,
  val isSyncingProfile: Boolean = false,
  val profileSyncedForUid: String? = null,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModel(
  private val accountRepository: AccountRepository,
  private val connectivityObserver: ConnectivityObserver,
  private val auth: FirebaseAuth? = null,
) : ViewModel() {

  private val actionState = MutableStateFlow(TransientAccountActionState())
  private var lastSyncedUidInSession: String? = null

  private val authUserFlow =
    accountRepository.authUserFlow().distinctUntilChanged()

  private val remoteProfileFlow: StateFlow<Result<UserProfile?>?> =
    authUserFlow
      .flatMapLatest { user ->
        if (user == null || user.uid.isBlank()) {
          flowOf(null)
        } else {
          accountRepository.observeUserProfile(user.uid)
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
      )

  val uiState: StateFlow<AccountUiState> =
    combine(
        authUserFlow,
        remoteProfileFlow,
        connectivityObserver.isOnline,
        actionState,
      ) { user, profileResult, isOnline, rawTransient ->
        if (user == null) {
          AccountUiState(
            isFirebaseAvailable = accountRepository.isFirebaseAvailable,
            isSignedIn = false,
            isOnline = isOnline,
            isSigningIn = rawTransient.isSigningIn,
            isSigningOut = rawTransient.isSigningOut,
            errorMessage = rawTransient.errorMessage,
          )
        } else {
          val transient =
            if (rawTransient.ownerUid == null || rawTransient.ownerUid == user.uid) {
              rawTransient
            } else {
              TransientAccountActionState(ownerUid = user.uid)
            }
          val profile = profileResult?.getOrNull()
          val profileError = profileResult?.exceptionOrNull()
          val resolvedName =
            profile?.name?.takeIf { it.isNotBlank() }
              ?: UserProfileSanitizer.sanitizeName(user.displayName, user.email)
          val resolvedEmail =
            profile?.email?.takeIf { it.isNotBlank() }
              ?: UserProfileSanitizer.sanitizeEmail(user.email)
          val resolvedPhoto =
            profile?.profilePhoto?.takeIf { it.isNotBlank() }
              ?: UserProfileSanitizer.sanitizePhotoUrl(user.photoUrl)
          val effectiveError =
            transient.errorMessage
              ?: profileError?.let {
                mapAccountErrorToUserMessage(it, isOnline, PumpOperationContext.ACCOUNT_SYNC)
              }

          AccountUiState(
            isFirebaseAvailable = accountRepository.isFirebaseAvailable,
            isSignedIn = true,
            isOnline = isOnline,
            isSigningIn = transient.isSigningIn,
            isSigningOut = transient.isSigningOut,
            isSyncingProfile = transient.isSyncingProfile,
            userId = user.uid,
            displayName = resolvedName,
            email = resolvedEmail,
            photoUrl = resolvedPhoto,
            profileSynced = profile != null || transient.profileSyncedForUid == user.uid,
            createdAtMillis = profile?.createdAt?.toDate()?.time,
            lastLoginAtMillis = profile?.lastLoginAt?.toDate()?.time,
            statusMessage =
              transient.statusMessage
                ?: if (!isOnline) {
                  "Offline mode active. Profile sync will resume automatically when online."
                } else {
                  null
                },
            errorMessage = effectiveError,
          )
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue =
          AccountUiState(
            isFirebaseAvailable = accountRepository.isFirebaseAvailable,
            isSignedIn = accountRepository.currentUser != null,
            isOnline = connectivityObserver.isOnline.value,
            userId = accountRepository.currentUser?.uid.orEmpty(),
            displayName =
              accountRepository.currentUser?.let {
                UserProfileSanitizer.sanitizeName(it.displayName, it.email)
              }.orEmpty(),
            email =
              accountRepository.currentUser?.let {
                UserProfileSanitizer.sanitizeEmail(it.email)
              }.orEmpty(),
            photoUrl = accountRepository.currentUser?.photoUrl,
          ),
      )

  init {
    viewModelScope.launch {
      combine(authUserFlow, connectivityObserver.isOnline) { user, online -> user to online }
        .collect { (user, online) ->
          if (user == null) {
            lastSyncedUidInSession = null
            actionState.value =
              actionState.value.copy(
                ownerUid = null,
                isSyncingProfile = false,
                profileSyncedForUid = null,
                statusMessage = null,
              )
          } else {
            val previousOwner = actionState.value.ownerUid
            if (previousOwner != null && previousOwner != user.uid) {
              lastSyncedUidInSession = null
              actionState.value = TransientAccountActionState(ownerUid = user.uid)
            }
            if (online && lastSyncedUidInSession != user.uid) {
              val verifyResult = accountRepository.verifySession()
              if (verifyResult.isFailure) {
                actionState.value =
                  actionState.value.copy(
                    ownerUid = user.uid,
                    isSigningIn = false,
                    isSyncingProfile = false,
                    errorMessage = "Your Google session expired. Please sign in again.",
                  )
              } else {
                val verifiedUser = verifyResult.getOrNull() ?: user
                syncProfileInternal(verifiedUser)
              }
            }
          }
        }
    }
  }

  fun onSignInStarted() {
    actionState.value =
      TransientAccountActionState(isSigningIn = true)
  }

  fun onSignInSucceeded() {
    val user = accountRepository.currentUser
    actionState.value =
      TransientAccountActionState(
        ownerUid = user?.uid,
        isSigningIn = false,
      )
    if (user != null) {
      if (connectivityObserver.isOnline.value) {
        viewModelScope.launch { syncProfileInternal(user, force = true) }
      } else {
        actionState.value =
          actionState.value.copy(
            ownerUid = user.uid,
            statusMessage = "Signed in. Cloud profile will sync when internet is available.",
          )
      }
    }
  }

  fun onSignInCancelled() {
    actionState.value = actionState.value.copy(isSigningIn = false)
  }

  fun onSignInError(message: String) {
    actionState.value =
      actionState.value.copy(
        isSigningIn = false,
        errorMessage = message.ifBlank { "Google Sign-In failed. Please try again." },
      )
  }

  fun retryProfileSync() {
    val user = accountRepository.currentUser ?: return
    if (!connectivityObserver.isOnline.value) {
      actionState.value =
        actionState.value.copy(
          ownerUid = user.uid,
          errorMessage = "No internet connection. Connect to sync your Google profile.",
        )
      return
    }
    viewModelScope.launch { syncProfileInternal(user, force = true) }
  }

  fun signOut(credentialManager: CredentialManager?) {
    actionState.value = actionState.value.copy(isSigningOut = true, errorMessage = null)
    GoogleAuthHelper.signOut(
      credentialManager = credentialManager,
      auth = auth,
      beforeSignOut = {
        lastSyncedUidInSession = null
        actionState.value = TransientAccountActionState(isSigningOut = true)
      },
      scope = viewModelScope,
      onSignOutComplete = {
        actionState.value = TransientAccountActionState()
      },
    )
  }

  fun dismissError() {
    actionState.value = actionState.value.copy(errorMessage = null)
  }

  private suspend fun syncProfileInternal(user: AccountUser, force: Boolean = false) {
    if (!force && lastSyncedUidInSession == user.uid) return
    actionState.value =
      actionState.value.copy(
        ownerUid = user.uid,
        isSyncingProfile = true,
        errorMessage = null,
        statusMessage = null,
      )
    val result = accountRepository.syncUserProfileOnLogin(user)
    if (result.isSuccess) {
      lastSyncedUidInSession = user.uid
      val outcome = result.getOrNull()
      actionState.value =
        actionState.value.copy(
          ownerUid = user.uid,
          isSyncingProfile = false,
          profileSyncedForUid = user.uid,
          statusMessage =
            if (outcome == UserProfileSyncOutcome.CREATED) {
              "Google profile created in cloud."
            } else {
              "Google profile synced."
            },
          errorMessage = null,
        )
    } else {
      val err = result.exceptionOrNull()
      actionState.value =
        actionState.value.copy(
          ownerUid = user.uid,
          isSyncingProfile = false,
          errorMessage =
            err?.let {
              mapAccountErrorToUserMessage(
                it,
                connectivityObserver.isOnline.value,
                PumpOperationContext.ACCOUNT_SYNC,
              )
            }
              ?: "Failed to sync profile.",
        )
    }
  }

  class Factory(
    private val accountRepository: AccountRepository,
    private val connectivityObserver: ConnectivityObserver,
    private val auth: FirebaseAuth?,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return AccountViewModel(accountRepository, connectivityObserver, auth) as T
    }
  }
}
