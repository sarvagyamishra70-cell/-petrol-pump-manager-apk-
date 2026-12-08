package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AccessRequestSource
import com.example.data.model.AccessRequestStatus
import com.example.data.model.MemberPermissions
import com.example.data.model.PetrolPump
import com.example.data.model.PetrolPumpSanitizer
import com.example.data.model.PumpAccessRequest
import com.example.data.model.PumpDirectoryEntry
import com.example.data.model.PumpMember
import com.example.data.model.PumpMembershipSummary
import com.example.data.model.PumpQrInvitation
import com.example.data.model.PumpRole
import com.example.data.model.UserProfile
import com.example.data.model.UserProfileSanitizer
import com.example.data.remote.AccountRepository
import com.example.data.remote.AccountUser
import com.example.data.remote.ConnectivityObserver
import com.example.data.remote.ParsedJoinInput
import com.example.data.remote.PumpIdGenerator
import com.example.data.remote.PumpOperationContext
import com.example.data.remote.PumpWorkspaceLookup
import com.example.data.remote.PumpWorkspaceRepository
import com.example.data.remote.mapAccountErrorToUserMessage
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

enum class OnboardingStep {
  NONE,
  ROLE_SELECTION,
  OWNER_REGISTRATION,
  WORKER_NOT_LINKED,
  REGISTRATION_SUCCESS,
}

sealed interface JoinPumpPreview {
  data object Loading : JoinPumpPreview

  data class PumpIdFound(val entry: PumpDirectoryEntry) : JoinPumpPreview

  data class QrVerified(val qrInvitation: PumpQrInvitation) : JoinPumpPreview

  data class Error(val message: String) : JoinPumpPreview
}

data class PumpWorkspaceUiState(
  val isFirebaseAvailable: Boolean = true,
  val isSignedIn: Boolean = false,
  val isOnline: Boolean = true,
  val userId: String = "",
  val userName: String = "",
  val userEmail: String = "",
  val userPhotoUrl: String? = null,
  val isEmailVerified: Boolean = true,
  val continuedOfflineMode: Boolean = false,
  val isCheckingWorkspace: Boolean = false,
  val isWorkspaceCheckError: Boolean = false,
  val isOfflineError: Boolean = false,
  val onboardingStep: OnboardingStep = OnboardingStep.NONE,
  val isRegistering: Boolean = false,
  val isUpdatingDetails: Boolean = false,
  val updatingMemberUid: String? = null,
  val linkedPump: PetrolPump? = null,
  val memberRole: PumpRole? = null,
  val currentMember: PumpMember? = null,
  val effectivePermissions: MemberPermissions = MemberPermissions.allEnabled(),
  val members: List<PumpMember> = emptyList(),
  val justRegisteredPump: PetrolPump? = null,
  val errorMessage: String? = null,
  val statusMessage: String? = null,
  val isFromOfflineCache: Boolean = false,
  val availableMemberships: List<PumpMembershipSummary> = emptyList(),
  val ownerQrInvitations: List<PumpQrInvitation> = emptyList(),
  val activeQrInvitation: PumpQrInvitation? = null,
  val ownerAccessRequests: List<PumpAccessRequest> = emptyList(),
  val workerAccessRequests: List<PumpAccessRequest> = emptyList(),
  val joinPreview: JoinPumpPreview? = null,
  val isGeneratingQr: Boolean = false,
  val isSubmittingAccessRequest: Boolean = false,
  val processingRequestId: String? = null,
  val isSwitchingPump: Boolean = false,
) {
  val isOwner: Boolean
    get() {
      val pump = linkedPump ?: return false
      return memberRole == PumpRole.OWNER || (userId.isNotBlank() && pump.ownerUid == userId)
    }
}

private data class InternalWorkspaceState(
  val stateOwnerUid: String? = null,
  val continuedOfflineMode: Boolean = false,
  val isCheckingWorkspace: Boolean = false,
  val isWorkspaceCheckError: Boolean = false,
  val isOfflineError: Boolean = false,
  val onboardingStep: OnboardingStep = OnboardingStep.NONE,
  val isRegistering: Boolean = false,
  val isUpdatingDetails: Boolean = false,
  val updatingMemberUid: String? = null,
  val linkedPump: PetrolPump? = null,
  val memberRole: PumpRole? = null,
  val permissions: MemberPermissions? = null,
  val justRegisteredPump: PetrolPump? = null,
  val errorMessage: String? = null,
  val statusMessage: String? = null,
  val isFromOfflineCache: Boolean = false,
  val joinPreview: JoinPumpPreview? = null,
  val isGeneratingQr: Boolean = false,
  val isSubmittingAccessRequest: Boolean = false,
  val processingRequestId: String? = null,
  val isSwitchingPump: Boolean = false,
  val fetchedMemberships: List<PumpMembershipSummary> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class PumpWorkspaceViewModel(
  private val accountRepository: AccountRepository,
  private val pumpWorkspaceRepository: PumpWorkspaceRepository,
  private val connectivityObserver: ConnectivityObserver,
) : ViewModel() {

  private val internalState = MutableStateFlow(InternalWorkspaceState())
  private val registrationMutex = Mutex()
  private val lookupMutex = Mutex()
  private val memberUpdateMutex = Mutex()
  private val qrActionMutex = Mutex()
  private val requestActionMutex = Mutex()
  private val switchPumpMutex = Mutex()
  private var lastCheckedUid: String? = null
  private val ensuredDirectoryKeys = mutableSetOf<String>()
  private val autoLinkedRequestIds = mutableSetOf<String>()

  private val authUserFlow =
    accountRepository.authUserFlow().distinctUntilChanged()

  private val activePumpKeyFlow =
    combine(authUserFlow, internalState) { user, state ->
        val pumpId = state.linkedPump?.pumpId
        if (
          user != null &&
            user.uid.isNotBlank() &&
            state.stateOwnerUid == user.uid &&
            !pumpId.isNullOrBlank()
        ) {
          user.uid to pumpId
        } else {
          null
        }
      }
      .distinctUntilChanged()

  private val ownerPumpKeyFlow =
    combine(authUserFlow, internalState) { user, state ->
        val pump = state.linkedPump
        val isOwner =
          pump != null &&
            user != null &&
            user.uid.isNotBlank() &&
            state.stateOwnerUid == user.uid &&
            (state.memberRole == PumpRole.OWNER || pump.ownerUid == user.uid)
        if (isOwner && pump != null && user != null) {
          user.uid to pump.pumpId
        } else {
          null
        }
      }
      .distinctUntilChanged()

  private val observedUserProfileFlow: StateFlow<Result<UserProfile?>?> =
    authUserFlow
      .flatMapLatest { user ->
        if (user == null || user.uid.isBlank()) flowOf(null)
        else accountRepository.observeUserProfile(user.uid)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
      )

  private val observedPumpFlow: StateFlow<Result<PetrolPump?>?> =
    activePumpKeyFlow
      .flatMapLatest { key ->
        if (key == null) flowOf(null)
        else pumpWorkspaceRepository.observePump(pumpId = key.second, uid = key.first)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
      )

  private val observedCurrentMemberFlow: StateFlow<Result<PumpMember?>?> =
    activePumpKeyFlow
      .flatMapLatest { key ->
        if (key == null) flowOf(null)
        else pumpWorkspaceRepository.observeCurrentMember(pumpId = key.second, uid = key.first)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
      )

  private val observedMembersFlow: StateFlow<Result<List<PumpMember>>?> =
    activePumpKeyFlow
      .flatMapLatest { key ->
        if (key == null) flowOf(null)
        else pumpWorkspaceRepository.observePumpMembers(pumpId = key.second, uid = key.first)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
      )

  private val observedOwnerQrFlow: StateFlow<Result<List<PumpQrInvitation>>?> =
    ownerPumpKeyFlow
      .flatMapLatest { key ->
        if (key == null) flowOf(null)
        else pumpWorkspaceRepository.observeOwnerQrInvitations(pumpId = key.second, ownerUid = key.first)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
      )

  private val observedOwnerAccessRequestsFlow: StateFlow<Result<List<PumpAccessRequest>>?> =
    ownerPumpKeyFlow
      .flatMapLatest { key ->
        if (key == null) flowOf(null)
        else pumpWorkspaceRepository.observeOwnerAccessRequests(pumpId = key.second, ownerUid = key.first)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
      )

  private val observedWorkerAccessRequestsFlow: StateFlow<Result<List<PumpAccessRequest>>?> =
    authUserFlow
      .flatMapLatest { user ->
        if (user == null || user.uid.isBlank()) flowOf(null)
        else pumpWorkspaceRepository.observeWorkerAccessRequests(user.uid)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
      )

  private val phase7StreamsFlow =
    combine(
      observedUserProfileFlow,
      observedOwnerQrFlow,
      observedOwnerAccessRequestsFlow,
      observedWorkerAccessRequestsFlow,
    ) { userProfile, ownerQrs, ownerReqs, workerReqs ->
      Quadruple(userProfile, ownerQrs, ownerReqs, workerReqs)
    }

  val uiState: StateFlow<PumpWorkspaceUiState> =
    combine(
        combine(
          authUserFlow,
          connectivityObserver.isOnline,
          observedPumpFlow,
          observedCurrentMemberFlow,
        ) { user, isOnline, observedPumpResult, observedMemberResult ->
          Quadruple(user, isOnline, observedPumpResult, observedMemberResult)
        },
        combine(
          observedMembersFlow,
          internalState,
        ) { membersResult, local ->
          membersResult to local
        },
        phase7StreamsFlow,
      ) { left, right, extra ->
        val (user, isOnline, observedPumpResult, observedMemberResult) = left
        val (membersResult, rawLocal) = right
        val (userProfileResult, ownerQrResult, ownerRequestsResult, workerRequestsResult) = extra

        if (user == null) {
          PumpWorkspaceUiState(
            isFirebaseAvailable = accountRepository.isFirebaseAvailable,
            isSignedIn = false,
            isOnline = isOnline,
            continuedOfflineMode = rawLocal.continuedOfflineMode,
            effectivePermissions = MemberPermissions.allEnabled(),
            errorMessage = rawLocal.errorMessage,
            statusMessage = rawLocal.statusMessage,
          )
        } else {
          val local =
            if (rawLocal.stateOwnerUid == user.uid) rawLocal
            else InternalWorkspaceState(stateOwnerUid = user.uid, isCheckingWorkspace = true)

          val livePump = observedPumpResult?.getOrNull()
          val effectivePump = livePump ?: local.linkedPump
          val liveMember = observedMemberResult?.getOrNull()
          val isOwnerResolved =
            effectivePump != null &&
              (effectivePump.ownerUid == user.uid ||
                liveMember?.resolvedRole() == PumpRole.OWNER ||
                local.memberRole == PumpRole.OWNER)

          val effectiveRole =
            when {
              effectivePump == null -> null
              isOwnerResolved -> PumpRole.OWNER
              liveMember != null -> liveMember.resolvedRole()
              else -> local.memberRole
            }

          val effectivePermissions =
            when {
              effectivePump == null -> MemberPermissions.allEnabled()
              isOwnerResolved -> MemberPermissions.allEnabled()
              liveMember != null -> liveMember.resolvedPermissions()
              local.permissions != null -> local.permissions
              effectiveRole != null -> MemberPermissions.defaultForRole(effectiveRole)
              else -> MemberPermissions.allEnabled()
            }

          val effectiveJustRegistered =
            if (
              local.justRegisteredPump != null &&
                livePump != null &&
                livePump.pumpId == local.justRegisteredPump.pumpId
            ) {
              livePump
            } else {
              local.justRegisteredPump
            }

          val nowMs = System.currentTimeMillis()
          val resolvedName = UserProfileSanitizer.sanitizeName(user.displayName, user.email)
          val resolvedEmail = UserProfileSanitizer.sanitizeEmail(user.email)
          val resolvedPhoto = UserProfileSanitizer.sanitizePhotoUrl(user.photoUrl)

          val profileMemberships =
            userProfileResult?.getOrNull()?.pumpMemberships?.values
              ?.filter { it.status == "ACTIVE" && it.pumpId.isNotBlank() }
              ?.sortedBy { it.pumpName.lowercase() }
              ?: local.fetchedMemberships

          val effectiveMemberships =
            if (profileMemberships.isNotEmpty()) {
              profileMemberships
            } else if (effectivePump != null) {
              listOf(
                PumpMembershipSummary(
                  pumpId = effectivePump.pumpId,
                  pumpName = effectivePump.pumpName,
                  role = (effectiveRole ?: PumpRole.WORKER).firestoreValue,
                  status = "ACTIVE",
                )
              )
            } else {
              emptyList()
            }

          val ownerQrs = ownerQrResult?.getOrNull().orEmpty()
          val activeQr = ownerQrs.firstOrNull { it.qrIsUsable(nowMs) }

          PumpWorkspaceUiState(
            isFirebaseAvailable = accountRepository.isFirebaseAvailable,
            isSignedIn = true,
            isOnline = isOnline,
            userId = user.uid,
            userName = resolvedName,
            userEmail = resolvedEmail,
            userPhotoUrl = resolvedPhoto,
            isEmailVerified = user.isEmailVerified,
            continuedOfflineMode = false,
            isCheckingWorkspace = local.isCheckingWorkspace,
            isWorkspaceCheckError = local.isWorkspaceCheckError,
            isOfflineError = local.isOfflineError,
            onboardingStep = local.onboardingStep,
            isRegistering = local.isRegistering,
            isUpdatingDetails = local.isUpdatingDetails,
            updatingMemberUid = local.updatingMemberUid,
            linkedPump = effectivePump,
            memberRole = effectiveRole,
            currentMember = liveMember,
            effectivePermissions = effectivePermissions,
            members = membersResult?.getOrNull().orEmpty(),
            justRegisteredPump = effectiveJustRegistered,
            errorMessage = local.errorMessage,
            statusMessage = local.statusMessage,
            isFromOfflineCache = local.isFromOfflineCache && livePump == null,
            availableMemberships = effectiveMemberships,
            ownerQrInvitations = ownerQrs,
            activeQrInvitation = activeQr,
            ownerAccessRequests = ownerRequestsResult?.getOrNull().orEmpty(),
            workerAccessRequests = workerRequestsResult?.getOrNull().orEmpty(),
            joinPreview = local.joinPreview,
            isGeneratingQr = local.isGeneratingQr,
            isSubmittingAccessRequest = local.isSubmittingAccessRequest,
            processingRequestId = local.processingRequestId,
            isSwitchingPump = local.isSwitchingPump,
          )
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue =
          PumpWorkspaceUiState(
            isFirebaseAvailable = accountRepository.isFirebaseAvailable,
            isSignedIn = accountRepository.currentUser != null,
            isOnline = connectivityObserver.isOnline.value,
            userId = accountRepository.currentUser?.uid.orEmpty(),
            userName =
              accountRepository.currentUser?.let {
                UserProfileSanitizer.sanitizeName(it.displayName, it.email)
              }.orEmpty(),
            userEmail =
              accountRepository.currentUser?.let {
                UserProfileSanitizer.sanitizeEmail(it.email)
              }.orEmpty(),
            userPhotoUrl = accountRepository.currentUser?.photoUrl,
            isCheckingWorkspace = accountRepository.currentUser != null,
          ),
      )

  init {
    viewModelScope.launch {
      combine(authUserFlow, connectivityObserver.isOnline) { user, online -> user to online }
        .collect { (user, online) ->
          if (user == null) {
            lastCheckedUid = null
            autoLinkedRequestIds.clear()
            ensuredDirectoryKeys.clear()
            internalState.update { current ->
              InternalWorkspaceState(continuedOfflineMode = current.continuedOfflineMode)
            }
          } else {
            val uidChanged = lastCheckedUid != user.uid
            if (uidChanged) {
              autoLinkedRequestIds.clear()
              ensuredDirectoryKeys.clear()
              internalState.value =
                InternalWorkspaceState(
                  stateOwnerUid = user.uid,
                  isCheckingWorkspace = true,
                )
            }
            val state = internalState.value
            val shouldAutoRetryOnReconnect =
              online && state.isWorkspaceCheckError && state.linkedPump == null
            if (uidChanged || shouldAutoRetryOnReconnect) {
              checkWorkspaceInternal(user, online)
            }
          }
        }
    }

    // Ensure pumpDirectory exists for legacy pumps when an Owner is active & online.
    viewModelScope.launch {
      combine(ownerPumpKeyFlow, connectivityObserver.isOnline) { key, online -> key to online }
        .collect { (key, online) ->
          val pump = internalState.value.linkedPump
          if (online && key != null && pump != null && pump.pumpId == key.second) {
            val cacheKey = "${key.first}_${key.second}"
            if (ensuredDirectoryKeys.add(cacheKey)) {
              pumpWorkspaceRepository.ensurePumpDirectory(pump = pump, ownerUid = key.first)
            }
          }
        }
    }

    // Automatically activate membership when an Owner approves one of the worker's join requests.
    viewModelScope.launch {
      combine(
          authUserFlow,
          connectivityObserver.isOnline,
          observedWorkerAccessRequestsFlow,
          internalState
            .map { Triple(it.stateOwnerUid, it.isCheckingWorkspace, it.linkedPump?.pumpId) }
            .distinctUntilChanged(),
        ) { user, online, reqsResult, workspaceSnapshot ->
          Quadruple(user, online, reqsResult, workspaceSnapshot)
        }
        .collect { (user, online, reqsResult, workspaceSnapshot) ->
          val (stateOwnerUid, isCheckingWorkspace, linkedPumpId) = workspaceSnapshot
          if (user == null || !online || stateOwnerUid != user.uid || isCheckingWorkspace) {
            return@collect
          }
          val requests = reqsResult?.getOrNull().orEmpty()
          val profileMemberships =
            observedUserProfileFlow.value?.getOrNull()?.pumpMemberships.orEmpty()
          val newlyApproved =
            requests.firstOrNull { req ->
              req.resolvedStatus() == AccessRequestStatus.APPROVED &&
                !autoLinkedRequestIds.contains(req.requestId) &&
                (linkedPumpId == null ||
                  (!profileMemberships.containsKey(req.pumpId) && linkedPumpId != req.pumpId))
            }
          if (newlyApproved != null) {
            autoLinkedRequestIds.add(newlyApproved.requestId)
            pumpWorkspaceRepository.linkApprovedMembership(user = user, pumpId = newlyApproved.pumpId)
              .onSuccess { linked ->
                if (accountRepository.currentUser?.uid == user.uid) {
                  internalState.update { current ->
                    current.copy(
                      stateOwnerUid = user.uid,
                      isCheckingWorkspace = false,
                      isWorkspaceCheckError = false,
                      isOfflineError = false,
                      linkedPump = linked.pump,
                      memberRole = linked.role,
                      permissions = linked.permissions,
                      onboardingStep = OnboardingStep.NONE,
                      justRegisteredPump = null,
                      isFromOfflineCache = false,
                      joinPreview = null,
                      statusMessage =
                        "Your join request for ${linked.pump.pumpName} was approved!",
                      errorMessage = null,
                    )
                  }
                }
              }
          }
        }
    }

    // Live enforcement when a non-owner member is deactivated or removed by the Owner while online.
    viewModelScope.launch {
      combine(
          authUserFlow,
          connectivityObserver.isOnline,
          observedCurrentMemberFlow,
        ) { user, online, memberResult ->
          Triple(user, online, memberResult)
        }
        .collect { (user, online, memberResult) ->
          val currentState = internalState.value
          val currentPump = currentState.linkedPump ?: return@collect
          if (
            user == null ||
              !online ||
              currentState.stateOwnerUid != user.uid ||
              currentPump.ownerUid == user.uid
          ) {
            return@collect
          }
          if (memberResult != null && memberResult.isSuccess) {
            val liveMember = memberResult.getOrNull()
            if (liveMember == null || !liveMember.memberIsActive()) {
              pumpWorkspaceRepository.unlinkInactiveMembership(user.uid)
              internalState.update {
                it.copy(
                  stateOwnerUid = user.uid,
                  linkedPump = null,
                  memberRole = null,
                  permissions = null,
                  isFromOfflineCache = false,
                  onboardingStep = OnboardingStep.ROLE_SELECTION,
                  statusMessage =
                    "Your access to ${currentPump.pumpName} was deactivated or removed by the Owner.",
                  errorMessage = null,
                )
              }
            }
          }
        }
    }
  }

  fun refreshWorkspaceCheck() {
    val user = accountRepository.currentUser ?: return
    viewModelScope.launch {
      checkWorkspaceInternal(user, connectivityObserver.isOnline.value, preserveOnboardingStep = true)
    }
  }

  fun selectOwnerRole() {
    val current = internalState.value
    if (current.linkedPump != null) return
    internalState.update {
      it.copy(
        onboardingStep = OnboardingStep.OWNER_REGISTRATION,
        errorMessage = null,
        isOfflineError = false,
      )
    }
  }

  fun selectWorkerRole() {
    val current = internalState.value
    if (current.linkedPump != null) return
    internalState.update {
      it.copy(
        onboardingStep = OnboardingStep.WORKER_NOT_LINKED,
        errorMessage = null,
        isOfflineError = false,
      )
    }
  }

  fun backToRoleSelection() {
    val current = internalState.value
    if (current.isRegistering || current.linkedPump != null) return
    internalState.update {
      it.copy(
        onboardingStep = OnboardingStep.ROLE_SELECTION,
        errorMessage = null,
        isOfflineError = false,
      )
    }
  }

  fun registerPetrolPump(
    pumpName: String,
    address: String?,
    contactNumber: String?,
  ) {
    val validationError = PetrolPumpSanitizer.validatePumpName(pumpName)
    if (validationError != null) {
      internalState.update { it.copy(errorMessage = validationError, isOfflineError = false) }
      return
    }

    val user = accountRepository.currentUser
    if (user == null || user.uid.isBlank()) {
      internalState.update {
        it.copy(errorMessage = "Please sign in with Google before registering a petrol pump.")
      }
      return
    }

    if (internalState.value.linkedPump != null) {
      internalState.update {
        it.copy(
          onboardingStep = OnboardingStep.NONE,
          errorMessage = null,
        )
      }
      return
    }

    if (!connectivityObserver.isOnline.value) {
      internalState.update {
        it.copy(
          isOfflineError = true,
          errorMessage =
            "Internet connection required to register your petrol pump and generate a unique Petrol Pump ID.",
        )
      }
      return
    }

    if (registrationMutex.isLocked || internalState.value.isRegistering) return

    viewModelScope.launch {
      if (!registrationMutex.tryLock()) return@launch
      try {
        if (internalState.value.linkedPump != null) return@launch
        internalState.update {
          it.copy(
            isRegistering = true,
            isOfflineError = false,
            errorMessage = null,
            statusMessage = null,
          )
        }

        val result =
          pumpWorkspaceRepository.registerPetrolPump(
            user = user,
            pumpName = pumpName,
            address = address,
            contactNumber = contactNumber,
          )

        result
          .onSuccess { outcome ->
            internalState.update {
              it.copy(
                stateOwnerUid = user.uid,
                isRegistering = false,
                isWorkspaceCheckError = false,
                isOfflineError = false,
                linkedPump = outcome.pump,
                memberRole = PumpRole.OWNER,
                permissions = MemberPermissions.allEnabled(),
                isFromOfflineCache = false,
                justRegisteredPump = if (outcome.createdNew) outcome.pump else null,
                onboardingStep =
                  if (outcome.createdNew) {
                    OnboardingStep.REGISTRATION_SUCCESS
                  } else {
                    OnboardingStep.NONE
                  },
                statusMessage =
                  if (outcome.createdNew) {
                    "Petrol pump registered with ID ${outcome.pump.pumpId}."
                  } else {
                    "Opened your existing petrol pump (${outcome.pump.pumpId})."
                  },
                errorMessage = null,
              )
            }
          }
          .onFailure { error ->
            val online = connectivityObserver.isOnline.value
            val offline = !online || isNetworkException(error)
            internalState.update {
              it.copy(
                isRegistering = false,
                isOfflineError = offline,
                errorMessage =
                  if (offline) {
                    "Unable to reach cloud servers. Check your internet connection and retry."
                  } else {
                    mapAccountErrorToUserMessage(error, online, PumpOperationContext.GENERAL)
                  },
              )
            }
          }
      } finally {
        registrationMutex.unlock()
      }
    }
  }

  fun continueToDashboardAfterRegistration() {
    internalState.update {
      it.copy(
        justRegisteredPump = null,
        onboardingStep = OnboardingStep.NONE,
        statusMessage = null,
        errorMessage = null,
      )
    }
  }

  fun updatePumpDetails(
    pumpName: String,
    address: String?,
    contactNumber: String?,
  ) {
    val user = accountRepository.currentUser ?: return
    val currentPump = uiState.value.linkedPump ?: return
    if (!uiState.value.isOwner) {
      internalState.update {
        it.copy(errorMessage = "Only the Petrol Pump Owner can update pump details.")
      }
      return
    }
    val validationError = PetrolPumpSanitizer.validatePumpName(pumpName)
    if (validationError != null) {
      internalState.update { it.copy(errorMessage = validationError) }
      return
    }
    if (!connectivityObserver.isOnline.value) {
      internalState.update {
        it.copy(
          isOfflineError = true,
          errorMessage = "Internet connection required to update petrol pump details.",
        )
      }
      return
    }

    viewModelScope.launch {
      internalState.update {
        it.copy(isUpdatingDetails = true, errorMessage = null, statusMessage = null)
      }
      val result =
        pumpWorkspaceRepository.updatePumpDetails(
          pumpId = currentPump.pumpId,
          ownerUid = user.uid,
          pumpName = pumpName,
          address = address,
          contactNumber = contactNumber,
        )
      result
        .onSuccess {
          val updatedPump =
            currentPump.copy(
              pumpName = PetrolPumpSanitizer.sanitizePumpName(pumpName),
              address = PetrolPumpSanitizer.sanitizeOptionalAddress(address),
              contactNumber = PetrolPumpSanitizer.sanitizeOptionalContact(contactNumber),
            )
          internalState.update {
            it.copy(
              isUpdatingDetails = false,
              linkedPump = updatedPump,
              statusMessage = "Petrol pump details updated.",
              errorMessage = null,
            )
          }
        }
        .onFailure { error ->
          val online = connectivityObserver.isOnline.value
          internalState.update {
            it.copy(
              isUpdatingDetails = false,
              isOfflineError = !online || isNetworkException(error),
              errorMessage = mapAccountErrorToUserMessage(error, online, PumpOperationContext.GENERAL),
            )
          }
        }
    }
  }

  fun updateMemberAccess(
    targetUid: String,
    newRole: PumpRole,
    newPermissions: MemberPermissions,
    newStatus: String,
  ) {
    val user = accountRepository.currentUser ?: return
    val currentPump = uiState.value.linkedPump ?: return
    if (!uiState.value.isOwner) return
    if (!connectivityObserver.isOnline.value) {
      internalState.update {
        it.copy(
          isOfflineError = true,
          errorMessage = "Internet connection required to update member permissions.",
        )
      }
      return
    }
    if (memberUpdateMutex.isLocked) return

    viewModelScope.launch {
      if (!memberUpdateMutex.tryLock()) return@launch
      try {
        internalState.update {
          it.copy(updatingMemberUid = targetUid, errorMessage = null, statusMessage = null)
        }
        pumpWorkspaceRepository
          .updateMemberAccess(
            pumpId = currentPump.pumpId,
            ownerUid = user.uid,
            targetUid = targetUid,
            newRole = newRole,
            newPermissions = newPermissions,
            newStatus = newStatus,
          )
          .onSuccess {
            internalState.update {
              it.copy(
                updatingMemberUid = null,
                statusMessage = "Member role & permissions updated.",
              )
            }
          }
          .onFailure { error ->
            val online = connectivityObserver.isOnline.value
            internalState.update {
              it.copy(
                updatingMemberUid = null,
                errorMessage =
                  if (error is IllegalArgumentException) {
                    error.message ?: "Invalid member update."
                  } else {
                    mapAccountErrorToUserMessage(error, online, PumpOperationContext.GENERAL)
                  },
              )
            }
          }
      } finally {
        memberUpdateMutex.unlock()
      }
    }
  }

  fun removeMember(targetUid: String) {
    val user = accountRepository.currentUser ?: return
    val currentPump = uiState.value.linkedPump ?: return
    if (!uiState.value.isOwner) return
    if (!connectivityObserver.isOnline.value) {
      internalState.update {
        it.copy(
          isOfflineError = true,
          errorMessage = "Internet connection required to remove member.",
        )
      }
      return
    }
    if (memberUpdateMutex.isLocked) return

    viewModelScope.launch {
      if (!memberUpdateMutex.tryLock()) return@launch
      try {
        internalState.update {
          it.copy(updatingMemberUid = targetUid, errorMessage = null, statusMessage = null)
        }
        pumpWorkspaceRepository
          .removeMember(
            pumpId = currentPump.pumpId,
            ownerUid = user.uid,
            targetUid = targetUid,
          )
          .onSuccess {
            internalState.update {
              it.copy(
                updatingMemberUid = null,
                statusMessage = "Member removed from petrol pump.",
              )
            }
          }
          .onFailure { error ->
            val online = connectivityObserver.isOnline.value
            internalState.update {
              it.copy(
                updatingMemberUid = null,
                errorMessage =
                  if (error is IllegalArgumentException) {
                    error.message ?: "Cannot remove member."
                  } else {
                    mapAccountErrorToUserMessage(error, online, PumpOperationContext.GENERAL)
                  },
              )
            }
          }
      } finally {
        memberUpdateMutex.unlock()
      }
    }
  }

  fun generateQrCode(
    defaultRole: PumpRole,
    defaultPermissions: MemberPermissions,
    expiryMillis: Long,
  ) {
    val user = accountRepository.currentUser ?: return
    val currentPump = uiState.value.linkedPump ?: return
    if (!uiState.value.isOwner) {
      internalState.update {
        it.copy(errorMessage = "Only the Petrol Pump Owner can generate QR join codes.")
      }
      return
    }
    if (!connectivityObserver.isOnline.value) {
      internalState.update {
        it.copy(
          isOfflineError = true,
          errorMessage = "Internet connection required to generate a QR join code.",
        )
      }
      return
    }
    if (qrActionMutex.isLocked || internalState.value.isGeneratingQr) return

    viewModelScope.launch {
      if (!qrActionMutex.tryLock()) return@launch
      try {
        internalState.update {
          it.copy(isGeneratingQr = true, errorMessage = null, statusMessage = null)
        }
        pumpWorkspaceRepository
          .createQrInvitation(
            owner = user,
            pump = currentPump,
            defaultRole = defaultRole,
            defaultPermissions = defaultPermissions,
            expiryMillis = expiryMillis,
          )
          .onSuccess {
            internalState.update { state ->
              state.copy(
                isGeneratingQr = false,
                statusMessage = "QR join code generated for ${currentPump.pumpName}.",
              )
            }
          }
          .onFailure { error ->
            val online = connectivityObserver.isOnline.value
            internalState.update { state ->
              state.copy(
                isGeneratingQr = false,
                isOfflineError = !online || isNetworkException(error),
                errorMessage =
                  mapAccountErrorToUserMessage(
                    error,
                    online,
                    PumpOperationContext.QR_MANAGEMENT,
                  ),
              )
            }
          }
      } finally {
        qrActionMutex.unlock()
      }
    }
  }

  fun regenerateQrCode(
    defaultRole: PumpRole,
    defaultPermissions: MemberPermissions,
    expiryMillis: Long,
  ) {
    val user = accountRepository.currentUser ?: return
    val currentPump = uiState.value.linkedPump ?: return
    if (!uiState.value.isOwner) return
    if (!connectivityObserver.isOnline.value) {
      internalState.update {
        it.copy(
          isOfflineError = true,
          errorMessage = "Internet connection required to regenerate the QR code.",
        )
      }
      return
    }
    if (qrActionMutex.isLocked || internalState.value.isGeneratingQr) return

    val previousQrId = uiState.value.activeQrInvitation?.qrId
    viewModelScope.launch {
      if (!qrActionMutex.tryLock()) return@launch
      try {
        internalState.update {
          it.copy(isGeneratingQr = true, errorMessage = null, statusMessage = null)
        }
        pumpWorkspaceRepository
          .regenerateQrInvitation(
            owner = user,
            pump = currentPump,
            previousQrId = previousQrId,
            defaultRole = defaultRole,
            defaultPermissions = defaultPermissions,
            expiryMillis = expiryMillis,
          )
          .onSuccess {
            internalState.update { state ->
              state.copy(
                isGeneratingQr = false,
                statusMessage = "New QR join code generated (previous code revoked).",
              )
            }
          }
          .onFailure { error ->
            val online = connectivityObserver.isOnline.value
            internalState.update { state ->
              state.copy(
                isGeneratingQr = false,
                isOfflineError = !online || isNetworkException(error),
                errorMessage =
                  mapAccountErrorToUserMessage(
                    error,
                    online,
                    PumpOperationContext.QR_MANAGEMENT,
                  ),
              )
            }
          }
      } finally {
        qrActionMutex.unlock()
      }
    }
  }

  fun revokeQrCode(qrId: String) {
    val user = accountRepository.currentUser ?: return
    if (!uiState.value.isOwner) return
    if (!connectivityObserver.isOnline.value) {
      internalState.update {
        it.copy(
          isOfflineError = true,
          errorMessage = "Internet connection required to revoke this QR code.",
        )
      }
      return
    }
    viewModelScope.launch {
      internalState.update {
        it.copy(isGeneratingQr = true, errorMessage = null, statusMessage = null)
      }
      pumpWorkspaceRepository
        .revokeQrInvitation(ownerUid = user.uid, qrId = qrId)
        .onSuccess {
          internalState.update { state ->
            state.copy(
              isGeneratingQr = false,
              statusMessage = "QR code revoked. New scans will be rejected.",
            )
          }
        }
        .onFailure { error ->
          val online = connectivityObserver.isOnline.value
          internalState.update { state ->
            state.copy(
              isGeneratingQr = false,
              errorMessage =
                mapAccountErrorToUserMessage(error, online, PumpOperationContext.QR_MANAGEMENT),
            )
          }
        }
    }
  }

  fun previewJoinInput(rawInput: String) {
    val parsed = PumpIdGenerator.parseQrCodeContent(rawInput)
    if (parsed == null) {
      internalState.update {
        it.copy(
          joinPreview =
            JoinPumpPreview.Error(
              "Enter a valid Petrol Pump ID (such as PUMP-7K9A2M4X) or scan a FuelDesk QR code."
            ),
          errorMessage = null,
        )
      }
      return
    }
    if (!connectivityObserver.isOnline.value) {
      internalState.update {
        it.copy(
          isOfflineError = true,
          joinPreview =
            JoinPumpPreview.Error(
              "Internet connection required to verify the petrol pump details."
            ),
        )
      }
      return
    }

    viewModelScope.launch {
      internalState.update {
        it.copy(joinPreview = JoinPumpPreview.Loading, errorMessage = null, statusMessage = null)
      }
      when (parsed) {
        is ParsedJoinInput.DirectPumpId -> {
          pumpWorkspaceRepository
            .lookupPumpForJoin(parsed.pumpId)
            .onSuccess { entry ->
              internalState.update { state ->
                state.copy(
                  joinPreview =
                    if (entry != null && entry.status == "ACTIVE") {
                      JoinPumpPreview.PumpIdFound(entry)
                    } else {
                      JoinPumpPreview.Error(
                        "No active petrol pump found with ID ${parsed.pumpId}. Confirm the ID with your station Owner."
                      )
                    }
                )
              }
            }
            .onFailure { error ->
              val online = connectivityObserver.isOnline.value
              internalState.update { state ->
                state.copy(
                  joinPreview =
                    JoinPumpPreview.Error(
                      mapAccountErrorToUserMessage(error, online, PumpOperationContext.QR_LOOKUP)
                    )
                )
              }
            }
        }
        is ParsedJoinInput.QrPayload -> {
          pumpWorkspaceRepository
            .validateQrForJoin(
              pumpId = parsed.pumpId,
              qrId = parsed.qrId,
              token = parsed.token,
            )
            .onSuccess { qrInvitation ->
              internalState.update { state ->
                state.copy(joinPreview = JoinPumpPreview.QrVerified(qrInvitation))
              }
            }
            .onFailure { error ->
              val online = connectivityObserver.isOnline.value
              internalState.update { state ->
                state.copy(
                  joinPreview =
                    JoinPumpPreview.Error(
                      mapAccountErrorToUserMessage(error, online, PumpOperationContext.QR_LOOKUP)
                    )
                )
              }
            }
        }
      }
    }
  }

  fun clearJoinPreview() {
    internalState.update { it.copy(joinPreview = null) }
  }

  fun submitJoinRequest(note: String? = null, onSubmitted: () -> Unit = {}) {
    val user = accountRepository.currentUser ?: return
    val preview = internalState.value.joinPreview
    if (preview !is JoinPumpPreview.PumpIdFound && preview !is JoinPumpPreview.QrVerified) {
      return
    }
    if (!connectivityObserver.isOnline.value) {
      internalState.update {
        it.copy(
          isOfflineError = true,
          errorMessage = "Internet connection required to submit a join request.",
        )
      }
      return
    }
    if (requestActionMutex.isLocked || internalState.value.isSubmittingAccessRequest) return

    viewModelScope.launch {
      if (!requestActionMutex.tryLock()) return@launch
      try {
        internalState.update {
          it.copy(isSubmittingAccessRequest = true, errorMessage = null, statusMessage = null)
        }
        val result =
          when (preview) {
            is JoinPumpPreview.PumpIdFound ->
              pumpWorkspaceRepository.submitAccessRequest(
                user = user,
                pumpId = preview.entry.pumpId,
                pumpName = preview.entry.pumpName,
                requestedRole = PumpRole.WORKER,
                source = AccessRequestSource.PUMP_ID,
                note = note,
              )
            is JoinPumpPreview.QrVerified ->
              pumpWorkspaceRepository.submitAccessRequest(
                user = user,
                pumpId = preview.qrInvitation.pumpId,
                pumpName = preview.qrInvitation.pumpName,
                requestedRole = preview.qrInvitation.resolvedRole(),
                source = AccessRequestSource.QR_CODE,
                qrId = preview.qrInvitation.qrId,
                qrToken = preview.qrInvitation.qrToken,
                note = note,
              )
          }

        result
          .onSuccess { req ->
            internalState.update { state ->
              state.copy(
                isSubmittingAccessRequest = false,
                joinPreview = null,
                statusMessage =
                  "Join request sent to ${req.pumpName}. Waiting for Owner approval.",
                errorMessage = null,
              )
            }
            onSubmitted()
          }
          .onFailure { error ->
            val online = connectivityObserver.isOnline.value
            val msg =
              mapAccountErrorToUserMessage(error, online, PumpOperationContext.ACCESS_REQUEST_SUBMIT)
            internalState.update { state ->
              state.copy(
                isSubmittingAccessRequest = false,
                isOfflineError = !online || isNetworkException(error),
                joinPreview = JoinPumpPreview.Error(msg),
                errorMessage = msg,
              )
            }
          }
      } finally {
        requestActionMutex.unlock()
      }
    }
  }

  fun cancelJoinRequest(requestId: String) {
    val user = accountRepository.currentUser ?: return
    if (!connectivityObserver.isOnline.value) {
      internalState.update {
        it.copy(
          isOfflineError = true,
          errorMessage = "Internet connection required to cancel your join request.",
        )
      }
      return
    }
    viewModelScope.launch {
      internalState.update {
        it.copy(processingRequestId = requestId, errorMessage = null, statusMessage = null)
      }
      pumpWorkspaceRepository
        .cancelAccessRequest(userUid = user.uid, requestId = requestId)
        .onSuccess {
          internalState.update { state ->
            state.copy(
              processingRequestId = null,
              statusMessage = "Join request cancelled.",
            )
          }
        }
        .onFailure { error ->
          val online = connectivityObserver.isOnline.value
          internalState.update { state ->
            state.copy(
              processingRequestId = null,
              errorMessage =
                mapAccountErrorToUserMessage(
                  error,
                  online,
                  PumpOperationContext.ACCESS_REQUEST_SUBMIT,
                ),
            )
          }
        }
    }
  }

  fun approveAccessRequest(
    request: PumpAccessRequest,
    assignedRole: PumpRole,
    assignedPermissions: MemberPermissions,
  ) {
    val user = accountRepository.currentUser ?: return
    val currentPump = uiState.value.linkedPump ?: return
    if (!uiState.value.isOwner) return
    if (!connectivityObserver.isOnline.value) {
      internalState.update {
        it.copy(
          isOfflineError = true,
          errorMessage = "Internet connection required to approve this request.",
        )
      }
      return
    }
    if (requestActionMutex.isLocked) return

    viewModelScope.launch {
      if (!requestActionMutex.tryLock()) return@launch
      try {
        internalState.update {
          it.copy(processingRequestId = request.requestId, errorMessage = null, statusMessage = null)
        }
        pumpWorkspaceRepository
          .approveAccessRequest(
            owner = user,
            pump = currentPump,
            request = request,
            assignedRole = assignedRole,
            assignedPermissions = assignedPermissions,
          )
          .onSuccess {
            internalState.update { state ->
              state.copy(
                processingRequestId = null,
                statusMessage =
                  "Approved ${request.requesterName} as ${assignedRole.displayName}.",
              )
            }
          }
          .onFailure { error ->
            val online = connectivityObserver.isOnline.value
            internalState.update { state ->
              state.copy(
                processingRequestId = null,
                errorMessage =
                  mapAccountErrorToUserMessage(
                    error,
                    online,
                    PumpOperationContext.ACCESS_REQUEST_REVIEW,
                  ),
              )
            }
          }
      } finally {
        requestActionMutex.unlock()
      }
    }
  }

  fun rejectAccessRequest(requestId: String) {
    val user = accountRepository.currentUser ?: return
    if (!uiState.value.isOwner) return
    if (!connectivityObserver.isOnline.value) {
      internalState.update {
        it.copy(
          isOfflineError = true,
          errorMessage = "Internet connection required to reject this request.",
        )
      }
      return
    }
    if (requestActionMutex.isLocked) return

    viewModelScope.launch {
      if (!requestActionMutex.tryLock()) return@launch
      try {
        internalState.update {
          it.copy(processingRequestId = requestId, errorMessage = null, statusMessage = null)
        }
        pumpWorkspaceRepository
          .rejectAccessRequest(ownerUid = user.uid, requestId = requestId)
          .onSuccess {
            internalState.update { state ->
              state.copy(
                processingRequestId = null,
                statusMessage = "Join request rejected.",
              )
            }
          }
          .onFailure { error ->
            val online = connectivityObserver.isOnline.value
            internalState.update { state ->
              state.copy(
                processingRequestId = null,
                errorMessage =
                  mapAccountErrorToUserMessage(
                    error,
                    online,
                    PumpOperationContext.ACCESS_REQUEST_REVIEW,
                  ),
              )
            }
          }
      } finally {
        requestActionMutex.unlock()
      }
    }
  }

  fun switchActivePump(targetPumpId: String, onSwitched: () -> Unit = {}) {
    val user = accountRepository.currentUser ?: return
    if (uiState.value.linkedPump?.pumpId == targetPumpId) {
      onSwitched()
      return
    }
    if (!connectivityObserver.isOnline.value) {
      internalState.update {
        it.copy(
          isOfflineError = true,
          errorMessage = "Internet connection required to switch petrol pumps.",
        )
      }
      return
    }
    if (switchPumpMutex.isLocked || internalState.value.isSwitchingPump) return

    viewModelScope.launch {
      if (!switchPumpMutex.tryLock()) return@launch
      try {
        internalState.update {
          it.copy(isSwitchingPump = true, errorMessage = null, statusMessage = null)
        }
        pumpWorkspaceRepository
          .switchActivePump(user = user, targetPumpId = targetPumpId)
          .onSuccess { linked ->
            internalState.update { state ->
              state.copy(
                stateOwnerUid = user.uid,
                isSwitchingPump = false,
                linkedPump = linked.pump,
                memberRole = linked.role,
                permissions = linked.permissions,
                onboardingStep = OnboardingStep.NONE,
                justRegisteredPump = null,
                isFromOfflineCache = false,
                statusMessage = "Switched to ${linked.pump.pumpName} (${linked.pump.pumpId}).",
                errorMessage = null,
              )
            }
            onSwitched()
          }
          .onFailure { error ->
            val online = connectivityObserver.isOnline.value
            internalState.update { state ->
              state.copy(
                isSwitchingPump = false,
                isOfflineError = !online || isNetworkException(error),
                errorMessage =
                  mapAccountErrorToUserMessage(error, online, PumpOperationContext.PUMP_SWITCH),
              )
            }
          }
      } finally {
        switchPumpMutex.unlock()
      }
    }
  }

  fun continueInOfflineLocalMode() {
    internalState.update {
      it.copy(
        continuedOfflineMode = true,
        isWorkspaceCheckError = false,
        isOfflineError = false,
        errorMessage = null,
      )
    }
  }

  fun exitOfflineModeToSignIn() {
    internalState.update {
      it.copy(
        continuedOfflineMode = false,
        errorMessage = null,
        statusMessage = null,
      )
    }
  }

  fun onUserSignedOut() {
    val uid = lastCheckedUid ?: accountRepository.currentUser?.uid
    if (!uid.isNullOrBlank()) {
      pumpWorkspaceRepository.clearLocalCache(uid)
    }
    lastCheckedUid = null
    autoLinkedRequestIds.clear()
    ensuredDirectoryKeys.clear()
    internalState.value = InternalWorkspaceState(continuedOfflineMode = false)
  }

  fun dismissError() {
    internalState.update { it.copy(errorMessage = null, isOfflineError = false) }
  }

  fun clearStatusMessage() {
    internalState.update { it.copy(statusMessage = null) }
  }

  private suspend fun checkWorkspaceInternal(
    user: AccountUser,
    isOnline: Boolean,
    preserveOnboardingStep: Boolean = false,
  ) {
    if (!lookupMutex.tryLock()) return
    try {
      lastCheckedUid = user.uid
      internalState.update {
        it.copy(
          stateOwnerUid = user.uid,
          continuedOfflineMode = false,
          isCheckingWorkspace = true,
          isWorkspaceCheckError = false,
          isOfflineError = false,
          errorMessage = null,
        )
      }

      val memberships =
        if (isOnline) {
          pumpWorkspaceRepository.listUserMemberships(user).getOrNull().orEmpty()
        } else {
          emptyList()
        }

      val result = pumpWorkspaceRepository.checkUserWorkspace(user = user, isOnline = isOnline)
      result
        .onSuccess { lookup ->
          if (accountRepository.currentUser != null && accountRepository.currentUser?.uid != user.uid) {
            return@onSuccess
          }
          when (lookup) {
            is PumpWorkspaceLookup.Linked -> {
              internalState.update {
                it.copy(
                  stateOwnerUid = user.uid,
                  isCheckingWorkspace = false,
                  isWorkspaceCheckError = false,
                  isOfflineError = false,
                  linkedPump = lookup.pump,
                  memberRole = lookup.role,
                  permissions = lookup.permissions,
                  fetchedMemberships = memberships,
                  isFromOfflineCache = lookup.fromCache,
                  onboardingStep = OnboardingStep.NONE,
                  justRegisteredPump = null,
                  statusMessage =
                    if (lookup.fromCache) {
                      "Offline mode active: opened your saved petrol pump workspace."
                    } else {
                      null
                    },
                  errorMessage = null,
                )
              }
            }
            PumpWorkspaceLookup.Unlinked -> {
              internalState.update { current ->
                val nextStep =
                  when {
                    preserveOnboardingStep &&
                      (current.onboardingStep == OnboardingStep.OWNER_REGISTRATION ||
                        current.onboardingStep == OnboardingStep.WORKER_NOT_LINKED) ->
                      current.onboardingStep
                    else -> OnboardingStep.ROLE_SELECTION
                  }
                current.copy(
                  stateOwnerUid = user.uid,
                  isCheckingWorkspace = false,
                  isWorkspaceCheckError = false,
                  isOfflineError = false,
                  linkedPump = null,
                  memberRole = null,
                  permissions = null,
                  fetchedMemberships = memberships,
                  isFromOfflineCache = false,
                  onboardingStep = nextStep,
                  justRegisteredPump = null,
                  errorMessage = null,
                )
              }
            }
          }
        }
        .onFailure { error ->
          val offline = !isOnline || isNetworkException(error)
          internalState.update {
            it.copy(
              stateOwnerUid = user.uid,
              isCheckingWorkspace = false,
              isWorkspaceCheckError = true,
              isOfflineError = offline,
              errorMessage =
                if (offline) {
                  "Internet connection required to check your petrol pump workspace."
                } else {
                  mapAccountErrorToUserMessage(
                    error,
                    isOnline,
                    PumpOperationContext.WORKSPACE_CHECK,
                  )
                },
            )
          }
        }
    } finally {
      lookupMutex.unlock()
    }
  }

  private fun isNetworkException(error: Throwable): Boolean {
    val causes = generateSequence(error) { it.cause }.toList()
    if (causes.any { it is FirebaseNetworkException }) return true
    val fs = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    return fs?.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
      fs?.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
  }

  private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
  )

  class Factory(
    private val accountRepository: AccountRepository,
    private val pumpWorkspaceRepository: PumpWorkspaceRepository,
    private val connectivityObserver: ConnectivityObserver,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return PumpWorkspaceViewModel(
        accountRepository = accountRepository,
        pumpWorkspaceRepository = pumpWorkspaceRepository,
        connectivityObserver = connectivityObserver,
      ) as T
    }
  }
}
