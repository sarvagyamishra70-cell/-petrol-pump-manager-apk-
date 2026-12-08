package com.example.data.remote

import com.example.data.model.UserProfile
import com.example.data.model.UserProfileSanitizer
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

data class AccountUser(
  val uid: String,
  val displayName: String?,
  val email: String?,
  val photoUrl: String?,
  val isEmailVerified: Boolean = true,
)

enum class UserProfileSyncOutcome {
  CREATED,
  UPDATED,
}

interface AccountRepository {
  val isFirebaseAvailable: Boolean
  val currentUser: AccountUser?

  fun authUserFlow(): Flow<AccountUser?>

  fun observeUserProfile(uid: String): Flow<Result<UserProfile?>>

  suspend fun syncUserProfileOnLogin(user: AccountUser): Result<UserProfileSyncOutcome>

  suspend fun verifySession(): Result<AccountUser?>

  suspend fun refreshAuthSessionAndToken(expectedUid: String? = null): Result<AccountUser?> =
    verifySession()
}

class FirebaseAccountRepository(
  private val db: FirebaseFirestore?,
  private val auth: FirebaseAuth?,
  private val usageTracker: FirebaseUsageTracker? = null,
) : AccountRepository {

  override val isFirebaseAvailable: Boolean
    get() = db != null && auth != null

  override val currentUser: AccountUser?
    get() = runCatching { auth?.currentUser?.toAccountUser() }.getOrNull()

  override fun authUserFlow(): Flow<AccountUser?> {
    val firebaseAuth = auth ?: return flowOf(null)
    return callbackFlow {
      trySend(runCatching { firebaseAuth.currentUser?.toAccountUser() }.getOrNull())
      val listener =
        FirebaseAuth.AuthStateListener { updatedAuth ->
          trySend(runCatching { updatedAuth.currentUser?.toAccountUser() }.getOrNull())
        }
      firebaseAuth.addAuthStateListener(listener)
      awaitClose { runCatching { firebaseAuth.removeAuthStateListener(listener) } }
    }
  }

  override fun observeUserProfile(uid: String): Flow<Result<UserProfile?>> = flow {
    val firestore = db
    val firebaseAuth = auth
    if (firestore == null || firebaseAuth == null || uid.isBlank() || firebaseAuth.currentUser?.uid != uid) {
      emit(Result.success(null))
      return@flow
    }

    val path = "users/$uid"
    emitAll(
      firestore
        .collection("users")
        .document(uid)
        .snapshots()
        .map { snapshot ->
          val profile =
            if (snapshot.exists()) {
              snapshot.toObject(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
              )
            } else {
              null
            }
          Result.success(profile)
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && firebaseAuth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path, firebaseAuth)
          }
          emit(Result.failure(firestoreError ?: error))
        }
    )
  }

  override suspend fun syncUserProfileOnLogin(user: AccountUser): Result<UserProfileSyncOutcome> {
    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))

    if (user.uid.isBlank() || firebaseAuth.currentUser?.uid != user.uid) {
      return Result.failure(IllegalStateException("User must be signed in with Google first."))
    }

    val docRef = firestore.collection("users").document(user.uid)
    val docPath = docRef.path

    var lastOp = OperationType.GET
    return try {
      val outcome =
        withTimeoutOrNull(SYNC_TIMEOUT_MS) {
          val snapshot = docRef.get().await()
          usageTracker?.recordReads(1L)
          if (!snapshot.exists()) {
            lastOp = OperationType.CREATE
            val createPayload =
              UserProfileSanitizer.buildCreatePayload(
                uid = user.uid,
                rawName = user.displayName,
                rawEmail = user.email,
                rawPhotoUrl = user.photoUrl,
              )
            docRef.set(createPayload).await()
            usageTracker?.recordWrites(1L)
            usageTracker?.recordAuthOperation(1L)
            UserProfileSyncOutcome.CREATED
          } else {
            lastOp = OperationType.UPDATE
            val updatePayload =
              UserProfileSanitizer.buildUpdatePayload(
                rawName = user.displayName,
                rawEmail = user.email,
                rawPhotoUrl = user.photoUrl,
              )
            docRef.update(updatePayload).await()
            usageTracker?.recordWrites(1L)
            usageTracker?.recordAuthOperation(1L)
            UserProfileSyncOutcome.UPDATED
          }
        }
          ?: return Result.failure(
            IllegalStateException("Cloud profile sync timed out. Please retry when online.")
          )
      Result.success(outcome)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      val fsError =
        generateSequence<Throwable>(e) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
      if (fsError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
        val refreshed = refreshAuthSessionAndToken(user.uid).getOrNull()
        if (refreshed != null && refreshed.uid == user.uid) {
          val retryOutcome =
            runCatching {
              withTimeoutOrNull(SYNC_TIMEOUT_MS) {
                val snapshot = docRef.get().await()
                if (!snapshot.exists()) {
                  docRef
                    .set(
                      UserProfileSanitizer.buildCreatePayload(
                        uid = refreshed.uid,
                        rawName = refreshed.displayName,
                        rawEmail = refreshed.email,
                        rawPhotoUrl = refreshed.photoUrl,
                      )
                    )
                    .await()
                  UserProfileSyncOutcome.CREATED
                } else {
                  docRef
                    .update(
                      UserProfileSanitizer.buildUpdatePayload(
                        rawName = refreshed.displayName,
                        rawEmail = refreshed.email,
                        rawPhotoUrl = refreshed.photoUrl,
                      )
                    )
                    .await()
                  UserProfileSyncOutcome.UPDATED
                }
              }
            }.getOrNull()
          if (retryOutcome != null) {
            return Result.success(retryOutcome)
          }
        }
      }
      handleFirestoreError(e, lastOp, docPath, firebaseAuth)
      Result.failure(e)
    }
  }

  override suspend fun refreshAuthSessionAndToken(expectedUid: String?): Result<AccountUser?> {
    val firebaseAuth = auth ?: return Result.success(null)
    val fbUser = firebaseAuth.currentUser ?: return Result.success(null)
    if (!expectedUid.isNullOrBlank() && fbUser.uid != expectedUid) {
      return Result.failure(IllegalStateException("Authenticated Google account mismatch."))
    }
    return try {
      withTimeoutOrNull(8_000L) {
        fbUser.reload().await()
        fbUser.getIdToken(true).await()
      }
      usageTracker?.recordAuthOperation(1L)
      Result.success(firebaseAuth.currentUser?.toAccountUser())
    } catch (e: CancellationException) {
      throw e
    } catch (e: FirebaseNetworkException) {
      Result.success(fbUser.toAccountUser())
    } catch (e: FirebaseAuthInvalidUserException) {
      runCatching { firebaseAuth.signOut() }
      Result.failure(e)
    } catch (e: FirebaseAuthInvalidCredentialsException) {
      runCatching { firebaseAuth.signOut() }
      Result.failure(e)
    } catch (e: Exception) {
      Result.success(fbUser.toAccountUser())
    }
  }

  override suspend fun verifySession(): Result<AccountUser?> =
    refreshAuthSessionAndToken(expectedUid = null)

  private fun FirebaseUser.toAccountUser(): AccountUser =
    AccountUser(
      uid = uid,
      displayName = displayName,
      email = email,
      photoUrl = photoUrl?.toString(),
      isEmailVerified = isEmailVerified,
    )

  companion object {
    private const val SYNC_TIMEOUT_MS = 12_000L
  }
}
