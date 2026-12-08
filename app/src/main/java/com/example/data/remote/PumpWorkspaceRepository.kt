package com.example.data.remote

import android.content.Context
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
import com.example.data.model.QrInvitationStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserProfileSanitizer
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Date

sealed class PumpWorkspaceLookup {
  data class Linked(
    val pump: PetrolPump,
    val role: PumpRole,
    val fromCache: Boolean = false,
    val member: PumpMember? = null,
    val permissions: MemberPermissions = MemberPermissions.defaultForRole(role),
  ) : PumpWorkspaceLookup()

  data object Unlinked : PumpWorkspaceLookup()
}

data class PumpRegistrationOutcome(
  val pump: PetrolPump,
  val createdNew: Boolean,
)

interface PumpWorkspaceRepository {
  suspend fun checkUserWorkspace(user: AccountUser, isOnline: Boolean): Result<PumpWorkspaceLookup>

  fun observePump(pumpId: String, uid: String): Flow<Result<PetrolPump?>>

  fun observeCurrentMember(pumpId: String, uid: String): Flow<Result<PumpMember?>>

  fun observePumpMembers(pumpId: String, uid: String): Flow<Result<List<PumpMember>>>

  suspend fun registerPetrolPump(
    user: AccountUser,
    pumpName: String,
    address: String?,
    contactNumber: String?,
  ): Result<PumpRegistrationOutcome>

  suspend fun updatePumpDetails(
    pumpId: String,
    ownerUid: String,
    pumpName: String,
    address: String?,
    contactNumber: String?,
  ): Result<Unit>

  suspend fun updateMemberAccess(
    pumpId: String,
    ownerUid: String,
    targetUid: String,
    newRole: PumpRole,
    newPermissions: MemberPermissions,
    newStatus: String,
  ): Result<Unit>

  suspend fun removeMember(pumpId: String, ownerUid: String, targetUid: String): Result<Unit>

  suspend fun unlinkInactiveMembership(uid: String): Result<Unit>

  suspend fun ensurePumpDirectory(pump: PetrolPump, ownerUid: String): Result<Unit> =
    Result.success(Unit)

  suspend fun lookupPumpForJoin(pumpId: String): Result<PumpDirectoryEntry?> =
    Result.success(null)

  suspend fun validateQrForJoin(
    pumpId: String,
    qrId: String,
    token: String,
  ): Result<PumpQrInvitation> =
    Result.failure(IllegalStateException("QR validation is unavailable offline."))

  fun observeOwnerQrInvitations(
    pumpId: String,
    ownerUid: String,
  ): Flow<Result<List<PumpQrInvitation>>> = flowOf(Result.success(emptyList()))

  suspend fun createQrInvitation(
    owner: AccountUser,
    pump: PetrolPump,
    defaultRole: PumpRole,
    defaultPermissions: MemberPermissions,
    expiryMillis: Long,
  ): Result<PumpQrInvitation> =
    Result.failure(IllegalStateException("QR code creation is unavailable."))

  suspend fun revokeQrInvitation(ownerUid: String, qrId: String): Result<Unit> =
    Result.success(Unit)

  suspend fun regenerateQrInvitation(
    owner: AccountUser,
    pump: PetrolPump,
    previousQrId: String?,
    defaultRole: PumpRole,
    defaultPermissions: MemberPermissions,
    expiryMillis: Long,
  ): Result<PumpQrInvitation> =
    createQrInvitation(owner, pump, defaultRole, defaultPermissions, expiryMillis)

  suspend fun submitAccessRequest(
    user: AccountUser,
    pumpId: String,
    pumpName: String,
    requestedRole: PumpRole,
    source: AccessRequestSource,
    qrId: String? = null,
    qrToken: String? = null,
    note: String? = null,
  ): Result<PumpAccessRequest> =
    Result.failure(IllegalStateException("Join request submission is unavailable."))

  suspend fun cancelAccessRequest(userUid: String, requestId: String): Result<Unit> =
    Result.success(Unit)

  fun observeWorkerAccessRequests(userUid: String): Flow<Result<List<PumpAccessRequest>>> =
    flowOf(Result.success(emptyList()))

  fun observeOwnerAccessRequests(
    pumpId: String,
    ownerUid: String,
  ): Flow<Result<List<PumpAccessRequest>>> = flowOf(Result.success(emptyList()))

  suspend fun approveAccessRequest(
    owner: AccountUser,
    pump: PetrolPump,
    request: PumpAccessRequest,
    assignedRole: PumpRole,
    assignedPermissions: MemberPermissions,
  ): Result<Unit> = Result.failure(IllegalStateException("Request approval is unavailable."))

  suspend fun rejectAccessRequest(ownerUid: String, requestId: String): Result<Unit> =
    Result.failure(IllegalStateException("Request rejection is unavailable."))

  suspend fun linkApprovedMembership(
    user: AccountUser,
    pumpId: String,
  ): Result<PumpWorkspaceLookup.Linked> =
    Result.failure(IllegalStateException("Workspace linking is unavailable."))

  suspend fun listUserMemberships(user: AccountUser): Result<List<PumpMembershipSummary>> =
    Result.success(emptyList())

  suspend fun switchActivePump(
    user: AccountUser,
    targetPumpId: String,
  ): Result<PumpWorkspaceLookup.Linked> =
    Result.failure(IllegalStateException("Pump switching is unavailable."))

  fun clearLocalCache(uid: String)
}

data class CachedWorkspace(
  val pump: PetrolPump,
  val role: PumpRole,
  val permissions: MemberPermissions,
)

class LocalPumpWorkspaceCache(context: Context) {
  private val prefs =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun save(
    uid: String,
    pump: PetrolPump,
    role: PumpRole,
    permissions: MemberPermissions = MemberPermissions.defaultForRole(role),
  ) {
    if (uid.isBlank() || pump.pumpId.isBlank()) return
    val resolvedPerms =
      if (role == PumpRole.OWNER || pump.ownerUid == uid) MemberPermissions.allEnabled() else permissions
    prefs
      .edit()
      .putString(key(uid, "pumpId"), pump.pumpId)
      .putString(key(uid, "pumpName"), pump.pumpName)
      .putString(key(uid, "address"), pump.address)
      .putString(key(uid, "contactNumber"), pump.contactNumber)
      .putString(key(uid, "ownerUid"), pump.ownerUid)
      .putString(key(uid, "status"), pump.status)
      .putString(key(uid, "role"), role.firestoreValue)
      .putLong(key(uid, "createdAtMs"), pump.createdAt?.toDate()?.time ?: -1L)
      .putBoolean(key(uid, "perm_sales"), resolvedPerms.canRecordSales)
      .putBoolean(key(uid, "perm_stock"), resolvedPerms.canManageStock)
      .putBoolean(key(uid, "perm_expenses"), resolvedPerms.canManageExpenses)
      .putBoolean(key(uid, "perm_credit"), resolvedPerms.canManageCredit)
      .putBoolean(key(uid, "perm_reports"), resolvedPerms.canViewReports)
      .putBoolean(key(uid, "perm_profit"), resolvedPerms.canViewProfit)
      .putBoolean(key(uid, "perm_employees"), resolvedPerms.canManageEmployees)
      .putBoolean(key(uid, "perm_settings"), resolvedPerms.canManageSettings)
      .putBoolean(key(uid, "perm_saved"), true)
      .apply()
  }

  fun get(uid: String): CachedWorkspace? {
    if (uid.isBlank()) return null
    val pumpId = prefs.getString(key(uid, "pumpId"), null)?.takeIf { it.isNotBlank() } ?: return null
    val pumpName = prefs.getString(key(uid, "pumpName"), null)?.takeIf { it.isNotBlank() } ?: return null
    val ownerUid = prefs.getString(key(uid, "ownerUid"), "") ?: ""
    val status = prefs.getString(key(uid, "status"), "ACTIVE") ?: "ACTIVE"
    val address = prefs.getString(key(uid, "address"), null)
    val contactNumber = prefs.getString(key(uid, "contactNumber"), null)
    val roleRaw = prefs.getString(key(uid, "role"), PumpRole.OWNER.firestoreValue)
    val role = PumpRole.fromFirestore(roleRaw) ?: PumpRole.OWNER
    val createdAtMs = prefs.getLong(key(uid, "createdAtMs"), -1L)
    val createdAt = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null

    val permissions =
      if (role == PumpRole.OWNER || ownerUid == uid) {
        MemberPermissions.allEnabled()
      } else if (prefs.getBoolean(key(uid, "perm_saved"), false)) {
        val defaults = MemberPermissions.defaultForRole(role)
        MemberPermissions(
          canRecordSales = prefs.getBoolean(key(uid, "perm_sales"), defaults.canRecordSales),
          canManageStock = prefs.getBoolean(key(uid, "perm_stock"), defaults.canManageStock),
          canManageExpenses = prefs.getBoolean(key(uid, "perm_expenses"), defaults.canManageExpenses),
          canManageCredit = prefs.getBoolean(key(uid, "perm_credit"), defaults.canManageCredit),
          canViewReports = prefs.getBoolean(key(uid, "perm_reports"), defaults.canViewReports),
          canViewProfit = prefs.getBoolean(key(uid, "perm_profit"), defaults.canViewProfit),
          canManageEmployees = prefs.getBoolean(key(uid, "perm_employees"), defaults.canManageEmployees),
          canManageSettings = prefs.getBoolean(key(uid, "perm_settings"), defaults.canManageSettings),
        )
      } else {
        MemberPermissions.defaultForRole(role)
      }

    return CachedWorkspace(
      pump =
        PetrolPump(
          id = pumpId,
          pumpId = pumpId,
          pumpName = pumpName,
          address = address,
          contactNumber = contactNumber,
          ownerUid = ownerUid,
          status = status,
          createdAt = createdAt,
        ),
      role = role,
      permissions = permissions,
    )
  }

  fun clear(uid: String) {
    if (uid.isBlank()) return
    prefs
      .edit()
      .remove(key(uid, "pumpId"))
      .remove(key(uid, "pumpName"))
      .remove(key(uid, "address"))
      .remove(key(uid, "contactNumber"))
      .remove(key(uid, "ownerUid"))
      .remove(key(uid, "status"))
      .remove(key(uid, "role"))
      .remove(key(uid, "createdAtMs"))
      .remove(key(uid, "perm_sales"))
      .remove(key(uid, "perm_stock"))
      .remove(key(uid, "perm_expenses"))
      .remove(key(uid, "perm_credit"))
      .remove(key(uid, "perm_reports"))
      .remove(key(uid, "perm_profit"))
      .remove(key(uid, "perm_employees"))
      .remove(key(uid, "perm_settings"))
      .remove(key(uid, "perm_saved"))
      .apply()
  }

  private fun key(uid: String, field: String) = "workspace_${uid}_$field"

  companion object {
    private const val PREFS_NAME = "fueldesk_pump_workspace_cache"
  }
}

class FirebasePumpWorkspaceRepository(
  private val db: FirebaseFirestore?,
  private val auth: FirebaseAuth?,
  private val cache: LocalPumpWorkspaceCache? = null,
  private val idGenerator: () -> String = { PumpIdGenerator.generatePumpId() },
  private val invitationTokenGenerator: () -> String = { PumpIdGenerator.generateInvitationToken() },
  private val usageTracker: FirebaseUsageTracker? = null,
  private val qrIdGenerator: () -> String = { PumpIdGenerator.generateQrId() },
  private val requestIdGenerator: () -> String = { PumpIdGenerator.generateRequestId() },
) : PumpWorkspaceRepository {

  override suspend fun checkUserWorkspace(
    user: AccountUser,
    isOnline: Boolean,
  ): Result<PumpWorkspaceLookup> {
    if (user.uid.isBlank()) {
      return Result.failure(IllegalStateException("User must be signed in."))
    }

    val cached = cache?.get(user.uid)
    if (!isOnline) {
      return if (cached != null) {
        Result.success(
          PumpWorkspaceLookup.Linked(
            pump = cached.pump,
            role = cached.role,
            fromCache = true,
            permissions = cached.permissions,
          )
        )
      } else {
        Result.failure(FirebaseNetworkException("Internet connection unavailable."))
      }
    }

    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))

    if (firebaseAuth.currentUser?.uid != user.uid) {
      return Result.failure(IllegalStateException("Authenticated session mismatch."))
    }

    val userRef = firestore.collection("users").document(user.uid)
    var activePath = userRef.path
    return try {
      val result =
        withTimeoutOrNull(OPERATION_TIMEOUT_MS) {
          val userSnap = userRef.get().await()
          val profile =
            if (userSnap.exists()) {
              userSnap.toObject(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
              )
            } else {
              null
            }
          val primaryPumpId = profile?.primaryPumpId?.takeIf { PumpIdGenerator.isValidPumpId(it) }
          if (primaryPumpId == null) {
            val fallbackApproved = findAndLinkAnyActiveMembership(firestore, user, profile)
            if (fallbackApproved != null) {
              cache?.save(
                user.uid,
                fallbackApproved.pump,
                fallbackApproved.role,
                fallbackApproved.permissions,
              )
              return@withTimeoutOrNull fallbackApproved
            }
            cache?.clear(user.uid)
            return@withTimeoutOrNull PumpWorkspaceLookup.Unlinked
          }

          val pumpRef = firestore.collection("petrolPumps").document(primaryPumpId)
          activePath = pumpRef.path
          val pumpSnap = runCatching { pumpRef.get().await() }.getOrNull()
          val pump =
            pumpSnap
              ?.takeIf { it.exists() }
              ?.toObject(
                PetrolPump::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
              )
          if (pump == null || pump.status != "ACTIVE") {
            val fallbackApproved = findAndLinkAnyActiveMembership(firestore, user, profile, excludePumpId = primaryPumpId)
            if (fallbackApproved != null) {
              cache?.save(
                user.uid,
                fallbackApproved.pump,
                fallbackApproved.role,
                fallbackApproved.permissions,
              )
              return@withTimeoutOrNull fallbackApproved
            }
            cache?.clear(user.uid)
            runCatching {
              userRef.update(PetrolPumpSanitizer.buildUnlinkInactivePumpPayload()).await()
            }
            return@withTimeoutOrNull PumpWorkspaceLookup.Unlinked
          }

          val memberRef = pumpRef.collection("members").document(user.uid)
          activePath = memberRef.path
          val memberSnap = runCatching { memberRef.get().await() }.getOrNull()
          val member =
            memberSnap
              ?.takeIf { it.exists() }
              ?.toObject(
                PumpMember::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
              )

          val isPumpOwner = pump.ownerUid == user.uid
          if (!isPumpOwner && (member == null || !member.memberIsActive())) {
            val fallbackApproved = findAndLinkAnyActiveMembership(firestore, user, profile, excludePumpId = primaryPumpId)
            if (fallbackApproved != null) {
              cache?.save(
                user.uid,
                fallbackApproved.pump,
                fallbackApproved.role,
                fallbackApproved.permissions,
              )
              return@withTimeoutOrNull fallbackApproved
            }
            cache?.clear(user.uid)
            runCatching {
              userRef.update(PetrolPumpSanitizer.buildUnlinkInactivePumpPayload()).await()
            }
            return@withTimeoutOrNull PumpWorkspaceLookup.Unlinked
          }

          val resolvedRole =
            if (isPumpOwner) {
              PumpRole.OWNER
            } else {
              member?.resolvedRole()
                ?: PumpRole.fromFirestore(profile.primaryRole)
                ?: PumpRole.WORKER
            }
          val resolvedPerms =
            if (isPumpOwner) {
              MemberPermissions.allEnabled()
            } else {
              member?.resolvedPermissions() ?: MemberPermissions.defaultForRole(resolvedRole)
            }

          cache?.save(user.uid, pump, resolvedRole, resolvedPerms)
          PumpWorkspaceLookup.Linked(
            pump = pump,
            role = resolvedRole,
            fromCache = false,
            member = member,
            permissions = resolvedPerms,
          )
        }
          ?: return if (cached != null) {
            Result.success(
              PumpWorkspaceLookup.Linked(
                pump = cached.pump,
                role = cached.role,
                fromCache = true,
                permissions = cached.permissions,
              )
            )
          } else {
            Result.failure(
              IllegalStateException("Timed out checking petrol pump workspace. Please retry.")
            )
          }
      Result.success(result)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, activePath, firebaseAuth)
      if (cached != null && isNetworkOrUnavailable(e)) {
        Result.success(
          PumpWorkspaceLookup.Linked(
            pump = cached.pump,
            role = cached.role,
            fromCache = true,
            permissions = cached.permissions,
          )
        )
      } else {
        Result.failure(e)
      }
    }
  }

  override fun observePump(pumpId: String, uid: String): Flow<Result<PetrolPump?>> = flow {
    val firestore = db
    val firebaseAuth = auth
    if (
      firestore == null ||
        firebaseAuth == null ||
        uid.isBlank() ||
        !PumpIdGenerator.isValidPumpId(pumpId) ||
        firebaseAuth.currentUser?.uid != uid
    ) {
      emit(Result.success(null))
      return@flow
    }

    val path = "petrolPumps/$pumpId"
    emitAll(
      firestore
        .collection("petrolPumps")
        .document(pumpId)
        .snapshots()
        .map { snapshot ->
          val pump =
            if (snapshot.exists()) {
              snapshot.toObject(
                PetrolPump::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
              )
            } else {
              null
            }
          if (pump != null) {
            val cached = cache?.get(uid)
            val cachedRole =
              cached?.role ?: if (pump.ownerUid == uid) PumpRole.OWNER else PumpRole.WORKER
            val cachedPerms =
              cached?.permissions ?: MemberPermissions.defaultForRole(cachedRole)
            cache?.save(uid, pump, cachedRole, cachedPerms)
          }
          Result.success(pump)
        }
        .catch { error ->
          val firestoreError = unwrapFirestoreException(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && firebaseAuth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path, firebaseAuth)
          }
          emit(Result.failure(firestoreError ?: error))
        }
    )
  }

  override fun observeCurrentMember(pumpId: String, uid: String): Flow<Result<PumpMember?>> = flow {
    val firestore = db
    val firebaseAuth = auth
    if (
      firestore == null ||
        firebaseAuth == null ||
        uid.isBlank() ||
        !PumpIdGenerator.isValidPumpId(pumpId) ||
        firebaseAuth.currentUser?.uid != uid
    ) {
      emit(Result.success(null))
      return@flow
    }

    val path = "petrolPumps/$pumpId/members/$uid"
    emitAll(
      firestore
        .collection("petrolPumps")
        .document(pumpId)
        .collection("members")
        .document(uid)
        .snapshots()
        .map { snapshot ->
          val member =
            if (snapshot.exists()) {
              snapshot.toObject(
                PumpMember::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
              )
            } else {
              null
            }
          if (member != null && member.memberIsActive()) {
            val cached = cache?.get(uid)
            if (cached != null && cached.pump.pumpId == pumpId) {
              cache.save(uid, cached.pump, member.resolvedRole(), member.resolvedPermissions())
            }
          }
          Result.success(member)
        }
        .catch { error ->
          val firestoreError = unwrapFirestoreException(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && firebaseAuth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path, firebaseAuth)
          }
          emit(Result.failure(firestoreError ?: error))
        }
    )
  }

  override fun observePumpMembers(pumpId: String, uid: String): Flow<Result<List<PumpMember>>> = flow {
    val firestore = db
    val firebaseAuth = auth
    if (
      firestore == null ||
        firebaseAuth == null ||
        uid.isBlank() ||
        !PumpIdGenerator.isValidPumpId(pumpId) ||
        firebaseAuth.currentUser?.uid != uid
    ) {
      emit(Result.success(emptyList()))
      return@flow
    }

    val path = "petrolPumps/$pumpId/members"
    emitAll(
      firestore
        .collection("petrolPumps")
        .document(pumpId)
        .collection("members")
        .snapshots()
        .map { snapshot ->
          val members =
            snapshot.documents
              .mapNotNull { doc ->
                doc.toObject(
                  PumpMember::class.java,
                  DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
              }
              .sortedWith(
                compareBy<PumpMember>(
                  { roleSortOrder(it.resolvedRole()) },
                  { if (it.memberIsActive()) 0 else 1 },
                  { it.name.lowercase() },
                )
              )
          Result.success(members)
        }
        .catch { error ->
          val firestoreError = unwrapFirestoreException(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && firebaseAuth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path, firebaseAuth)
          }
          emit(Result.failure(firestoreError ?: error))
        }
    )
  }

  override suspend fun registerPetrolPump(
    user: AccountUser,
    pumpName: String,
    address: String?,
    contactNumber: String?,
  ): Result<PumpRegistrationOutcome> {
    val validationError = PetrolPumpSanitizer.validatePumpName(pumpName)
    if (validationError != null) {
      return Result.failure(IllegalArgumentException(validationError))
    }

    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))

    if (user.uid.isBlank() || firebaseAuth.currentUser?.uid != user.uid) {
      return Result.failure(IllegalStateException("Please sign in with Google before registering."))
    }

    val cleanPumpName = PetrolPumpSanitizer.sanitizePumpName(pumpName)
    val cleanAddress = PetrolPumpSanitizer.sanitizeOptionalAddress(address)
    val cleanContact = PetrolPumpSanitizer.sanitizeOptionalContact(contactNumber)
    val userRef = firestore.collection("users").document(user.uid)

    var trackedPath = userRef.path
    return try {
      val outcome =
        withTimeoutOrNull(OPERATION_TIMEOUT_MS) {
          val txOutcome =
            firestore
              .runTransaction { transaction ->
                val userSnap = transaction.get(userRef)
                val existingPumpId =
                  userSnap.getString("primaryPumpId")?.takeIf { PumpIdGenerator.isValidPumpId(it) }
                if (existingPumpId != null) {
                  val existingPumpRef = firestore.collection("petrolPumps").document(existingPumpId)
                  trackedPath = existingPumpRef.path
                  val existingPumpSnap = transaction.get(existingPumpRef)
                  val existingPump =
                    existingPumpSnap.toObject(
                      PetrolPump::class.java,
                      DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                  if (existingPump != null) {
                    return@runTransaction existingPump to false
                  }
                }

                var chosenPumpId: String? = null
                for (attempt in 0 until MAX_ID_ATTEMPTS) {
                  val candidate = idGenerator()
                  if (!PumpIdGenerator.isValidPumpId(candidate)) continue
                  val candidateRef = firestore.collection("petrolPumps").document(candidate)
                  trackedPath = candidateRef.path
                  val candidateSnap = transaction.get(candidateRef)
                  if (!candidateSnap.exists()) {
                    chosenPumpId = candidate
                    break
                  }
                }

                val finalPumpId =
                  chosenPumpId
                    ?: throw IllegalStateException(
                      "Could not allocate a unique Petrol Pump ID. Please try again."
                    )

                val pumpRef = firestore.collection("petrolPumps").document(finalPumpId)
                val memberRef = pumpRef.collection("members").document(user.uid)
                val dirRef = firestore.collection("pumpDirectory").document(finalPumpId)

                transaction.set(
                  pumpRef,
                  PetrolPumpSanitizer.buildCreatePumpPayload(
                    pumpId = finalPumpId,
                    pumpName = cleanPumpName,
                    address = cleanAddress,
                    contactNumber = cleanContact,
                    ownerUid = user.uid,
                  ),
                )
                transaction.set(
                  dirRef,
                  PetrolPumpSanitizer.buildPumpDirectoryPayload(
                    pumpId = finalPumpId,
                    pumpName = cleanPumpName,
                    status = "ACTIVE",
                  ),
                )
                transaction.set(
                  memberRef,
                  PetrolPumpSanitizer.buildCreateOwnerMemberPayload(
                    pumpId = finalPumpId,
                    uid = user.uid,
                    rawName = user.displayName,
                    rawEmail = user.email,
                  ),
                )

                if (userSnap.exists()) {
                  val existingMemberships = extractRawMemberships(userSnap)
                  transaction.update(
                    userRef,
                    buildUserLinkUpdateWithRawMemberships(
                      pumpId = finalPumpId,
                      pumpName = cleanPumpName,
                      role = PumpRole.OWNER,
                      existingRawMemberships = existingMemberships,
                    ),
                  )
                } else {
                  transaction.set(
                    userRef,
                    PetrolPumpSanitizer.buildUserPumpLinkCreatePayload(
                      uid = user.uid,
                      rawName = user.displayName,
                      rawEmail = user.email,
                      rawPhotoUrl = user.photoUrl,
                      pumpId = finalPumpId,
                      pumpName = cleanPumpName,
                      role = PumpRole.OWNER,
                    ),
                  )
                }

                PetrolPump(
                  id = finalPumpId,
                  pumpId = finalPumpId,
                  pumpName = cleanPumpName,
                  address = cleanAddress,
                  contactNumber = cleanContact,
                  ownerUid = user.uid,
                  status = "ACTIVE",
                  createdAt = Timestamp.now(),
                  updatedAt = Timestamp.now(),
                ) to true
              }
              .await()

          val fetchedPump =
            runCatching {
                firestore
                  .collection("petrolPumps")
                  .document(txOutcome.first.pumpId)
                  .get()
                  .await()
                  .toObject(
                    PetrolPump::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                  )
              }
              .getOrNull()
              ?: txOutcome.first

          cache?.save(
            uid = user.uid,
            pump = fetchedPump,
            role = PumpRole.OWNER,
            permissions = MemberPermissions.allEnabled(),
          )
          PumpRegistrationOutcome(pump = fetchedPump, createdNew = txOutcome.second)
        }
          ?: return Result.failure(
            IllegalStateException(
              "Registration timed out. Please verify your internet connection and try again."
            )
          )
      Result.success(outcome)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, trackedPath, firebaseAuth)
      Result.failure(e)
    }
  }

  override suspend fun updatePumpDetails(
    pumpId: String,
    ownerUid: String,
    pumpName: String,
    address: String?,
    contactNumber: String?,
  ): Result<Unit> {
    val validationError = PetrolPumpSanitizer.validatePumpName(pumpName)
    if (validationError != null) {
      return Result.failure(IllegalArgumentException(validationError))
    }

    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))

    if (
      ownerUid.isBlank() ||
        !PumpIdGenerator.isValidPumpId(pumpId) ||
        firebaseAuth.currentUser?.uid != ownerUid
    ) {
      return Result.failure(IllegalStateException("Only the registered owner can update pump details."))
    }

    val pumpRef = firestore.collection("petrolPumps").document(pumpId)
    val dirRef = firestore.collection("pumpDirectory").document(pumpId)
    val payload =
      PetrolPumpSanitizer.buildUpdatePumpDetailsPayload(
        pumpName = pumpName,
        address = address,
        contactNumber = contactNumber,
      )

    return try {
      withTimeoutOrNull(OPERATION_TIMEOUT_MS) {
        pumpRef.update(payload).await()
        runCatching {
          dirRef
            .set(
              PetrolPumpSanitizer.buildPumpDirectoryPayload(
                pumpId = pumpId,
                pumpName = pumpName,
                status = "ACTIVE",
              ),
              SetOptions.merge(),
            )
            .await()
        }
      }
        ?: return Result.failure(
          IllegalStateException("Timed out updating petrol pump details. Please try again.")
        )

      val existingCached = cache?.get(ownerUid)
      if (existingCached != null && existingCached.pump.pumpId == pumpId) {
        cache.save(
          ownerUid,
          existingCached.pump.copy(
            pumpName = PetrolPumpSanitizer.sanitizePumpName(pumpName),
            address = PetrolPumpSanitizer.sanitizeOptionalAddress(address),
            contactNumber = PetrolPumpSanitizer.sanitizeOptionalContact(contactNumber),
          ),
          existingCached.role,
          existingCached.permissions,
        )
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, pumpRef.path, firebaseAuth)
      Result.failure(e)
    }
  }

  override suspend fun updateMemberAccess(
    pumpId: String,
    ownerUid: String,
    targetUid: String,
    newRole: PumpRole,
    newPermissions: MemberPermissions,
    newStatus: String,
  ): Result<Unit> {
    if (newRole == PumpRole.OWNER) {
      return Result.failure(IllegalArgumentException("Owner role cannot be assigned to another member."))
    }
    if (targetUid == ownerUid) {
      return Result.failure(IllegalArgumentException("The Petrol Pump Owner cannot modify or deactivate themselves."))
    }

    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))

    if (
      ownerUid.isBlank() ||
        targetUid.isBlank() ||
        !PumpIdGenerator.isValidPumpId(pumpId) ||
        firebaseAuth.currentUser?.uid != ownerUid
    ) {
      return Result.failure(IllegalStateException("Only the Petrol Pump Owner can update member permissions."))
    }

    val memberRef =
      firestore.collection("petrolPumps").document(pumpId).collection("members").document(targetUid)
    val payload =
      PetrolPumpSanitizer.buildUpdateMemberAccessPayload(
        role = newRole,
        permissions = newPermissions,
        status = newStatus,
      )

    return try {
      withTimeoutOrNull(OPERATION_TIMEOUT_MS) { memberRef.update(payload).await() }
        ?: return Result.failure(
          IllegalStateException("Timed out updating member permissions. Please try again.")
        )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, memberRef.path, firebaseAuth)
      Result.failure(e)
    }
  }

  override suspend fun removeMember(
    pumpId: String,
    ownerUid: String,
    targetUid: String,
  ): Result<Unit> {
    if (targetUid == ownerUid) {
      return Result.failure(IllegalArgumentException("The Petrol Pump Owner cannot be removed."))
    }

    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))

    if (
      ownerUid.isBlank() ||
        targetUid.isBlank() ||
        !PumpIdGenerator.isValidPumpId(pumpId) ||
        firebaseAuth.currentUser?.uid != ownerUid
    ) {
      return Result.failure(IllegalStateException("Only the Petrol Pump Owner can remove members."))
    }

    val memberRef =
      firestore.collection("petrolPumps").document(pumpId).collection("members").document(targetUid)
    return try {
      withTimeoutOrNull(OPERATION_TIMEOUT_MS) { memberRef.delete().await() }
        ?: return Result.failure(
          IllegalStateException("Timed out removing member. Please try again.")
        )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, memberRef.path, firebaseAuth)
      Result.failure(e)
    }
  }

  override suspend fun unlinkInactiveMembership(uid: String): Result<Unit> {
    cache?.clear(uid)
    val firestore = db ?: return Result.success(Unit)
    val firebaseAuth = auth ?: return Result.success(Unit)
    if (uid.isBlank() || firebaseAuth.currentUser?.uid != uid) {
      return Result.success(Unit)
    }
    val userRef = firestore.collection("users").document(uid)
    return try {
      withTimeoutOrNull(8_000L) {
        val snap = userRef.get().await()
        if (snap.exists() && snap.contains("primaryPumpId")) {
          userRef.update(PetrolPumpSanitizer.buildUnlinkInactivePumpPayload()).await()
        }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, userRef.path, firebaseAuth)
      Result.failure(e)
    }
  }

  override suspend fun ensurePumpDirectory(pump: PetrolPump, ownerUid: String): Result<Unit> {
    val firestore = db ?: return Result.success(Unit)
    val firebaseAuth = auth ?: return Result.success(Unit)
    if (
      ownerUid.isBlank() ||
        pump.ownerUid != ownerUid ||
        !PumpIdGenerator.isValidPumpId(pump.pumpId) ||
        firebaseAuth.currentUser?.uid != ownerUid
    ) {
      return Result.success(Unit)
    }
    val dirRef = firestore.collection("pumpDirectory").document(pump.pumpId)
    return try {
      withTimeoutOrNull(8_000L) {
        val snap = dirRef.get().await()
        val payload =
          PetrolPumpSanitizer.buildPumpDirectoryPayload(
            pumpId = pump.pumpId,
            pumpName = pump.pumpName,
            status = pump.status,
          )
        if (!snap.exists()) {
          dirRef.set(payload).await()
        } else if (
          snap.getString("pumpName") != PetrolPumpSanitizer.sanitizePumpName(pump.pumpName) ||
            snap.getString("status") != pump.status
        ) {
          dirRef.update(payload).await()
        }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  override suspend fun lookupPumpForJoin(pumpId: String): Result<PumpDirectoryEntry?> {
    val normalizedId = PumpIdGenerator.normalizePumpId(pumpId)
    if (!PumpIdGenerator.isValidPumpId(normalizedId)) {
      return Result.failure(
        IllegalArgumentException("Enter a valid Petrol Pump ID (for example, PUMP-7K9A2M4X).")
      )
    }
    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))
    if (firebaseAuth.currentUser == null) {
      return Result.failure(IllegalStateException("Please sign in with Google first."))
    }

    val dirRef = firestore.collection("pumpDirectory").document(normalizedId)
    return try {
      val entry =
        withTimeoutOrNull(OPERATION_TIMEOUT_MS) {
          val snap = dirRef.get().await()
          if (!snap.exists()) {
            null
          } else {
            snap.toObject(
              PumpDirectoryEntry::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          }
        }
          ?: return Result.failure(
            IllegalStateException("No petrol pump found for ID $normalizedId.")
          )
      if (entry.status != "ACTIVE") {
        return Result.failure(
          IllegalStateException("${entry.pumpName} ($normalizedId) is currently inactive.")
        )
      }
      Result.success(entry)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, dirRef.path, firebaseAuth)
      Result.failure(e)
    }
  }

  override suspend fun validateQrForJoin(
    pumpId: String,
    qrId: String,
    token: String,
  ): Result<PumpQrInvitation> {
    val normalizedPumpId = PumpIdGenerator.normalizePumpId(pumpId)
    if (!PumpIdGenerator.isValidPumpId(normalizedPumpId) || !PumpIdGenerator.isValidId(qrId) || token.length !in 24..128) {
      return Result.failure(IllegalArgumentException("Invalid QR code format for Petrol Pump join."))
    }
    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))
    if (firebaseAuth.currentUser == null) {
      return Result.failure(IllegalStateException("Please sign in with Google first."))
    }

    val qrRef = firestore.collection("pumpQrInvitations").document(qrId)
    return try {
      val qr =
        withTimeoutOrNull(OPERATION_TIMEOUT_MS) {
          val snap = qrRef.get().await()
          if (!snap.exists()) null
          else {
            snap.toObject(
              PumpQrInvitation::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          }
        }
          ?: return Result.failure(
            IllegalStateException("This QR code is no longer valid or has been deleted.")
          )

      if (qr.pumpId != normalizedPumpId || qr.qrToken != token) {
        return Result.failure(
          IllegalStateException("This QR code token does not match an active Petrol Pump invite.")
        )
      }
      when (qr.effectiveStatus()) {
        QrInvitationStatus.REVOKED ->
          return Result.failure(
            IllegalStateException("This QR code was revoked by the Petrol Pump Owner. Ask for a new QR code.")
          )
        QrInvitationStatus.EXPIRED ->
          return Result.failure(
            IllegalStateException("This QR code has expired. Ask the Petrol Pump Owner to regenerate one.")
          )
        QrInvitationStatus.ACTIVE -> Unit
      }
      Result.success(qr)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, qrRef.path, firebaseAuth)
      Result.failure(e)
    }
  }

  override fun observeOwnerQrInvitations(
    pumpId: String,
    ownerUid: String,
  ): Flow<Result<List<PumpQrInvitation>>> = flow {
    val firestore = db
    val firebaseAuth = auth
    if (
      firestore == null ||
        firebaseAuth == null ||
        ownerUid.isBlank() ||
        !PumpIdGenerator.isValidPumpId(pumpId) ||
        firebaseAuth.currentUser?.uid != ownerUid
    ) {
      emit(Result.success(emptyList()))
      return@flow
    }

    val path = "pumpQrInvitations"
    emitAll(
      firestore
        .collection(path)
        .whereEqualTo("pumpId", pumpId)
        .snapshots()
        .map { snapshot ->
          val list =
            snapshot.documents
              .mapNotNull { doc ->
                doc.toObject(
                  PumpQrInvitation::class.java,
                  DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
              }
              .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
          Result.success(list)
        }
        .catch { error ->
          val firestoreError = unwrapFirestoreException(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && firebaseAuth.currentUser?.uid == ownerUid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path, firebaseAuth)
          }
          emit(Result.failure(firestoreError ?: error))
        }
    )
  }

  override suspend fun createQrInvitation(
    owner: AccountUser,
    pump: PetrolPump,
    defaultRole: PumpRole,
    defaultPermissions: MemberPermissions,
    expiryMillis: Long,
  ): Result<PumpQrInvitation> {
    if (defaultRole == PumpRole.OWNER) {
      return Result.failure(IllegalArgumentException("QR invitations can only assign Manager or Worker roles."))
    }
    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))
    if (
      owner.uid.isBlank() ||
        pump.ownerUid != owner.uid ||
        !PumpIdGenerator.isValidPumpId(pump.pumpId) ||
        firebaseAuth.currentUser?.uid != owner.uid
    ) {
      return Result.failure(IllegalStateException("Only the Petrol Pump Owner can generate QR codes."))
    }

    val qrId = qrIdGenerator()
    val qrToken = invitationTokenGenerator()
    val nowMs = System.currentTimeMillis()
    val expiresAt = PetrolPumpSanitizer.expiryTimestampForDuration(expiryMillis, nowMs)
    val qrRef = firestore.collection("pumpQrInvitations").document(qrId)
    val payload =
      PetrolPumpSanitizer.buildCreateQrInvitationPayload(
        qrId = qrId,
        pumpId = pump.pumpId,
        pumpName = pump.pumpName,
        qrToken = qrToken,
        defaultRole = defaultRole,
        defaultPermissions = defaultPermissions,
        createdByUid = owner.uid,
        expiresAt = expiresAt,
      )

    return try {
      withTimeoutOrNull(OPERATION_TIMEOUT_MS) {
        ensurePumpDirectory(pump, owner.uid)
        qrRef.set(payload).await()
      }
        ?: return Result.failure(
          IllegalStateException("Timed out creating QR code. Please try again.")
        )
      Result.success(
        PumpQrInvitation(
          id = qrId,
          qrId = qrId,
          pumpId = pump.pumpId,
          pumpName = PetrolPumpSanitizer.sanitizePumpName(pump.pumpName),
          qrToken = qrToken,
          defaultRole = defaultRole.firestoreValue,
          defaultPermissions = defaultPermissions,
          status = QrInvitationStatus.ACTIVE.firestoreValue,
          createdByUid = owner.uid,
          createdAt = Timestamp(Date(nowMs)),
          updatedAt = Timestamp(Date(nowMs)),
          expiresAt = expiresAt,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, qrRef.path, firebaseAuth)
      Result.failure(e)
    }
  }

  override suspend fun revokeQrInvitation(ownerUid: String, qrId: String): Result<Unit> {
    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))
    if (
      ownerUid.isBlank() ||
        !PumpIdGenerator.isValidId(qrId) ||
        firebaseAuth.currentUser?.uid != ownerUid
    ) {
      return Result.failure(IllegalStateException("Only the Petrol Pump Owner can revoke QR codes."))
    }

    val qrRef = firestore.collection("pumpQrInvitations").document(qrId)
    return try {
      withTimeoutOrNull(OPERATION_TIMEOUT_MS) {
        qrRef.update(PetrolPumpSanitizer.buildRevokeQrInvitationPayload()).await()
      }
        ?: return Result.failure(
          IllegalStateException("Timed out revoking QR code. Please try again.")
        )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, qrRef.path, firebaseAuth)
      Result.failure(e)
    }
  }

  override suspend fun regenerateQrInvitation(
    owner: AccountUser,
    pump: PetrolPump,
    previousQrId: String?,
    defaultRole: PumpRole,
    defaultPermissions: MemberPermissions,
    expiryMillis: Long,
  ): Result<PumpQrInvitation> {
    if (!previousQrId.isNullOrBlank() && PumpIdGenerator.isValidId(previousQrId)) {
      runCatching { revokeQrInvitation(owner.uid, previousQrId) }
    }
    return createQrInvitation(
      owner = owner,
      pump = pump,
      defaultRole = defaultRole,
      defaultPermissions = defaultPermissions,
      expiryMillis = expiryMillis,
    )
  }

  override suspend fun submitAccessRequest(
    user: AccountUser,
    pumpId: String,
    pumpName: String,
    requestedRole: PumpRole,
    source: AccessRequestSource,
    qrId: String?,
    qrToken: String?,
    note: String?,
  ): Result<PumpAccessRequest> {
    val normalizedPumpId = PumpIdGenerator.normalizePumpId(pumpId)
    if (!PumpIdGenerator.isValidPumpId(normalizedPumpId)) {
      return Result.failure(IllegalArgumentException("Enter a valid Petrol Pump ID."))
    }
    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))

    val activeUser = refreshTokenSafely(firebaseAuth, user.uid, force = !user.isEmailVerified) ?: user
    if (activeUser.uid.isBlank() || firebaseAuth.currentUser?.uid != activeUser.uid) {
      return Result.failure(IllegalStateException("Please sign in with Google first."))
    }
    val userEmail = activeUser.email?.trim().orEmpty()
    if (userEmail.isBlank() || !activeUser.isEmailVerified) {
      return Result.failure(
        IllegalStateException("A verified Google email address is required to request access.")
      )
    }
    if (source == AccessRequestSource.QR_CODE && (qrId.isNullOrBlank() || qrToken.isNullOrBlank())) {
      return Result.failure(IllegalArgumentException("QR invitation details are incomplete."))
    }

    val safeRole = if (requestedRole == PumpRole.OWNER) PumpRole.MANAGER else requestedRole
    val memberRef =
      firestore.collection("petrolPumps").document(normalizedPumpId).collection("members").document(activeUser.uid)
    var trackedPath = memberRef.path
    var trackedOp = OperationType.GET

    return try {
      val created =
        withTimeoutOrNull(OPERATION_TIMEOUT_MS) {
          val memberSnap = runCatching { memberRef.get().await() }.getOrNull()
          if (memberSnap != null && memberSnap.exists() && memberSnap.getString("status") == "ACTIVE") {
            throw IllegalStateException("You are already an active member of $pumpName ($normalizedPumpId).")
          }

          trackedPath = "pumpAccessRequests"
          trackedOp = OperationType.LIST
          val existingReqs =
            firestore
              .collection("pumpAccessRequests")
              .whereEqualTo("requesterUid", activeUser.uid)
              .get()
              .await()
              .documents
              .mapNotNull {
                it.toObject(PumpAccessRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
              }

          val duplicatePending =
            existingReqs.firstOrNull { req ->
              req.pumpId == normalizedPumpId && req.resolvedStatus() == AccessRequestStatus.PENDING
            }
          if (duplicatePending != null) {
            throw IllegalStateException(
              "You already have a pending join request for ${duplicatePending.pumpName} ($normalizedPumpId)."
            )
          }

          val requestId = requestIdGenerator()
          val reqRef = firestore.collection("pumpAccessRequests").document(requestId)
          trackedPath = reqRef.path
          trackedOp = OperationType.CREATE
          val nowMs = System.currentTimeMillis()
          val payload =
            PetrolPumpSanitizer.buildCreateAccessRequestPayload(
              requestId = requestId,
              pumpId = normalizedPumpId,
              pumpName = pumpName,
              requesterUid = activeUser.uid,
              requesterName = activeUser.displayName,
              requesterEmail = userEmail,
              requesterPhotoUrl = activeUser.photoUrl,
              requestedRole = safeRole,
              source = source,
              qrId = qrId,
              qrToken = qrToken,
              note = note,
            )
          reqRef.set(payload).await()

          PumpAccessRequest(
            id = requestId,
            requestId = requestId,
            pumpId = normalizedPumpId,
            pumpName = PetrolPumpSanitizer.sanitizePumpName(pumpName),
            requesterUid = activeUser.uid,
            requesterName = UserProfileSanitizer.sanitizeName(activeUser.displayName, userEmail),
            requesterEmail = PetrolPumpSanitizer.sanitizeEmail(userEmail),
            requesterEmailLower = PumpIdGenerator.normalizeEmailLower(userEmail),
            requesterPhotoUrl = UserProfileSanitizer.sanitizePhotoUrl(activeUser.photoUrl),
            requestedRole = safeRole.firestoreValue,
            source = source.firestoreValue,
            qrId = qrId,
            qrToken = qrToken,
            note = PetrolPumpSanitizer.sanitizeOptionalNote(note),
            status = AccessRequestStatus.PENDING.firestoreValue,
            createdAt = Timestamp(Date(nowMs)),
            updatedAt = Timestamp(Date(nowMs)),
          )
        }
          ?: return Result.failure(
            IllegalStateException("Timed out submitting join request. Please try again.")
          )
      Result.success(created)
    } catch (e: CancellationException) {
      throw e
    } catch (e: IllegalStateException) {
      Result.failure(e)
    } catch (e: Exception) {
      handleFirestoreError(e, trackedOp, trackedPath, firebaseAuth)
      Result.failure(e)
    }
  }

  override suspend fun cancelAccessRequest(userUid: String, requestId: String): Result<Unit> {
    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))
    if (
      userUid.isBlank() ||
        !PumpIdGenerator.isValidId(requestId) ||
        firebaseAuth.currentUser?.uid != userUid
    ) {
      return Result.failure(IllegalStateException("Only the requester can cancel this request."))
    }

    val reqRef = firestore.collection("pumpAccessRequests").document(requestId)
    return try {
      withTimeoutOrNull(OPERATION_TIMEOUT_MS) {
        reqRef.update(PetrolPumpSanitizer.buildCancelAccessRequestPayload()).await()
      }
        ?: return Result.failure(IllegalStateException("Timed out cancelling request."))
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, reqRef.path, firebaseAuth)
      Result.failure(e)
    }
  }

  override fun observeWorkerAccessRequests(userUid: String): Flow<Result<List<PumpAccessRequest>>> =
    flow {
      val firestore = db
      val firebaseAuth = auth
      if (
        firestore == null ||
          firebaseAuth == null ||
          userUid.isBlank() ||
          firebaseAuth.currentUser?.uid != userUid
      ) {
        emit(Result.success(emptyList()))
        return@flow
      }

      val path = "pumpAccessRequests"
      emitAll(
        firestore
          .collection(path)
          .whereEqualTo("requesterUid", userUid)
          .snapshots()
          .map { snapshot ->
            val list =
              snapshot.documents
                .mapNotNull { doc ->
                  doc.toObject(
                    PumpAccessRequest::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                  )
                }
                .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
            Result.success(list)
          }
          .catch { error ->
            val firestoreError = unwrapFirestoreException(error)
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && firebaseAuth.currentUser?.uid == userUid) {
              handleFirestoreError(exceptionToLog, OperationType.LIST, path, firebaseAuth)
            }
            emit(Result.failure(firestoreError ?: error))
          }
      )
    }

  override fun observeOwnerAccessRequests(
    pumpId: String,
    ownerUid: String,
  ): Flow<Result<List<PumpAccessRequest>>> = flow {
    val firestore = db
    val firebaseAuth = auth
    if (
      firestore == null ||
        firebaseAuth == null ||
        ownerUid.isBlank() ||
        !PumpIdGenerator.isValidPumpId(pumpId) ||
        firebaseAuth.currentUser?.uid != ownerUid
    ) {
      emit(Result.success(emptyList()))
      return@flow
    }

    val path = "pumpAccessRequests"
    emitAll(
      firestore
        .collection(path)
        .whereEqualTo("pumpId", pumpId)
        .snapshots()
        .map { snapshot ->
          val list =
            snapshot.documents
              .mapNotNull { doc ->
                doc.toObject(
                  PumpAccessRequest::class.java,
                  DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
              }
              .sortedWith(
                compareBy<PumpAccessRequest>(
                  { if (it.resolvedStatus() == AccessRequestStatus.PENDING) 0 else 1 },
                  { -(it.createdAt?.toDate()?.time ?: 0L) },
                )
              )
          Result.success(list)
        }
        .catch { error ->
          val firestoreError = unwrapFirestoreException(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && firebaseAuth.currentUser?.uid == ownerUid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path, firebaseAuth)
          }
          emit(Result.failure(firestoreError ?: error))
        }
    )
  }

  override suspend fun approveAccessRequest(
    owner: AccountUser,
    pump: PetrolPump,
    request: PumpAccessRequest,
    assignedRole: PumpRole,
    assignedPermissions: MemberPermissions,
  ): Result<Unit> {
    if (assignedRole == PumpRole.OWNER) {
      return Result.failure(IllegalArgumentException("Owner role cannot be assigned via request approval."))
    }
    if (request.requesterUid == owner.uid) {
      return Result.failure(IllegalArgumentException("You are already the Owner of this petrol pump."))
    }
    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))

    if (
      owner.uid.isBlank() ||
        pump.ownerUid != owner.uid ||
        request.pumpId != pump.pumpId ||
        !PumpIdGenerator.isValidId(request.requestId) ||
        firebaseAuth.currentUser?.uid != owner.uid
    ) {
      return Result.failure(IllegalStateException("Only the Petrol Pump Owner can approve join requests."))
    }

    val reqRef = firestore.collection("pumpAccessRequests").document(request.requestId)
    val memberRef =
      firestore
        .collection("petrolPumps")
        .document(pump.pumpId)
        .collection("members")
        .document(request.requesterUid)

    var trackedPath = reqRef.path
    return try {
      withTimeoutOrNull(OPERATION_TIMEOUT_MS) {
        firestore
          .runTransaction { transaction ->
            trackedPath = reqRef.path
            val reqSnap = transaction.get(reqRef)
            trackedPath = memberRef.path
            val memberSnap = transaction.get(memberRef)

            val liveReq =
              reqSnap
                .takeIf { it.exists() }
                ?.toObject(PumpAccessRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("This join request is no longer available.")

            if (liveReq.resolvedStatus() != AccessRequestStatus.PENDING) {
              throw IllegalStateException("This request has already been ${liveReq.status.lowercase()}.")
            }

            if (memberSnap.exists() && memberSnap.getString("role") == PumpRole.OWNER.firestoreValue) {
              throw IllegalStateException("Requester cannot overwrite the Owner record.")
            }

            trackedPath = reqRef.path
            transaction.update(
              reqRef,
              PetrolPumpSanitizer.buildApproveAccessRequestPayload(
                reviewedByUid = owner.uid,
                assignedRole = assignedRole,
                assignedPermissions = assignedPermissions,
              ),
            )

            trackedPath = memberRef.path
            if (memberSnap.exists()) {
              transaction.update(
                memberRef,
                PetrolPumpSanitizer.buildReactivateApprovedMemberPayload(
                  rawName = liveReq.requesterName,
                  rawEmail = liveReq.requesterEmail,
                  role = assignedRole,
                  permissions = assignedPermissions,
                  requestId = liveReq.requestId,
                ),
              )
            } else {
              transaction.set(
                memberRef,
                PetrolPumpSanitizer.buildCreateApprovedMemberPayload(
                  pumpId = pump.pumpId,
                  uid = liveReq.requesterUid,
                  rawName = liveReq.requesterName,
                  rawEmail = liveReq.requesterEmail,
                  role = assignedRole,
                  permissions = assignedPermissions,
                  requestId = liveReq.requestId,
                ),
              )
            }
          }
          .await()
      }
        ?: return Result.failure(IllegalStateException("Timed out approving request. Please try again."))
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: IllegalStateException) {
      Result.failure(e)
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, trackedPath, firebaseAuth)
      Result.failure(e)
    }
  }

  override suspend fun rejectAccessRequest(ownerUid: String, requestId: String): Result<Unit> {
    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))
    if (
      ownerUid.isBlank() ||
        !PumpIdGenerator.isValidId(requestId) ||
        firebaseAuth.currentUser?.uid != ownerUid
    ) {
      return Result.failure(IllegalStateException("Only the Petrol Pump Owner can reject join requests."))
    }

    val reqRef = firestore.collection("pumpAccessRequests").document(requestId)
    return try {
      withTimeoutOrNull(OPERATION_TIMEOUT_MS) {
        reqRef.update(PetrolPumpSanitizer.buildRejectAccessRequestPayload(ownerUid)).await()
      }
        ?: return Result.failure(IllegalStateException("Timed out rejecting request."))
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, reqRef.path, firebaseAuth)
      Result.failure(e)
    }
  }

  override suspend fun linkApprovedMembership(
    user: AccountUser,
    pumpId: String,
  ): Result<PumpWorkspaceLookup.Linked> = switchActivePump(user = user, targetPumpId = pumpId)

  override suspend fun listUserMemberships(user: AccountUser): Result<List<PumpMembershipSummary>> {
    val firestore = db ?: return Result.success(emptyList())
    val firebaseAuth = auth ?: return Result.success(emptyList())
    if (user.uid.isBlank() || firebaseAuth.currentUser?.uid != user.uid) {
      return Result.success(emptyList())
    }

    return try {
      val list =
        withTimeoutOrNull(10_000L) {
          val userSnap = firestore.collection("users").document(user.uid).get().await()
          val profile =
            if (userSnap.exists()) {
              userSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
              null
            }
          val map = linkedMapOf<String, PumpMembershipSummary>()
          profile?.pumpMemberships?.forEach { (id, summary) ->
            if (PumpIdGenerator.isValidPumpId(id)) {
              map[id] = summary
            }
          }

          val approvedReqs =
            runCatching {
                firestore
                  .collection("pumpAccessRequests")
                  .whereEqualTo("requesterUid", user.uid)
                  .get()
                  .await()
                  .documents
                  .mapNotNull {
                    it.toObject(PumpAccessRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                  }
                  .filter { it.resolvedStatus() == AccessRequestStatus.APPROVED }
              }
              .getOrNull()
              .orEmpty()

          approvedReqs.forEach { req ->
            if (!map.containsKey(req.pumpId)) {
              val memberSnap =
                runCatching {
                    firestore
                      .collection("petrolPumps")
                      .document(req.pumpId)
                      .collection("members")
                      .document(user.uid)
                      .get()
                      .await()
                  }
                  .getOrNull()
              if (memberSnap != null && memberSnap.exists() && memberSnap.getString("status") == "ACTIVE") {
                map[req.pumpId] =
                  PumpMembershipSummary(
                    pumpId = req.pumpId,
                    pumpName = req.pumpName,
                    role = memberSnap.getString("role") ?: req.resolvedAssignedRole().firestoreValue,
                    status = "ACTIVE",
                  )
              }
            }
          }

          map.values.sortedBy { it.pumpName.lowercase() }
        }.orEmpty()
      Result.success(list)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  override suspend fun switchActivePump(
    user: AccountUser,
    targetPumpId: String,
  ): Result<PumpWorkspaceLookup.Linked> {
    val normalizedId = PumpIdGenerator.normalizePumpId(targetPumpId)
    if (!PumpIdGenerator.isValidPumpId(normalizedId)) {
      return Result.failure(IllegalArgumentException("Invalid Petrol Pump ID."))
    }
    val firestore =
      db ?: return Result.failure(IllegalStateException("Cloud Firestore is not configured."))
    val firebaseAuth =
      auth ?: return Result.failure(IllegalStateException("Firebase Auth is not configured."))
    val activeUser = refreshTokenSafely(firebaseAuth, user.uid) ?: user
    if (activeUser.uid.isBlank() || firebaseAuth.currentUser?.uid != activeUser.uid) {
      return Result.failure(IllegalStateException("Please sign in with Google first."))
    }

    val pumpRef = firestore.collection("petrolPumps").document(normalizedId)
    val memberRef = pumpRef.collection("members").document(activeUser.uid)
    val userRef = firestore.collection("users").document(activeUser.uid)
    var trackedPath = pumpRef.path

    suspend fun performSwitch(): PumpWorkspaceLookup.Linked? =
      withTimeoutOrNull(OPERATION_TIMEOUT_MS) {
        val txLinked =
          firestore
            .runTransaction { transaction ->
              trackedPath = userRef.path
              val userSnap = transaction.get(userRef)
              trackedPath = pumpRef.path
              val pumpSnap = transaction.get(pumpRef)
              trackedPath = memberRef.path
              val memberSnap = transaction.get(memberRef)

              val pump =
                pumpSnap
                  .takeIf { it.exists() }
                  ?.toObject(PetrolPump::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                  ?: throw IllegalStateException("Petrol pump $normalizedId was not found.")

              if (pump.status != "ACTIVE") {
                throw IllegalStateException("${pump.pumpName} is currently inactive.")
              }

              val member =
                memberSnap
                  .takeIf { it.exists() }
                  ?.toObject(PumpMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

              val isOwner = pump.ownerUid == activeUser.uid
              if (!isOwner && (member == null || !member.memberIsActive())) {
                throw IllegalStateException("Your access to ${pump.pumpName} ($normalizedId) is not active.")
              }

              val resolvedRole = if (isOwner) PumpRole.OWNER else member!!.resolvedRole()
              val resolvedPermissions =
                if (isOwner) MemberPermissions.allEnabled() else member!!.resolvedPermissions()

              trackedPath = userRef.path
              if (userSnap.exists()) {
                val existingMemberships = extractRawMemberships(userSnap)
                transaction.update(
                  userRef,
                  buildUserLinkUpdateWithRawMemberships(
                    pumpId = pump.pumpId,
                    pumpName = pump.pumpName,
                    role = resolvedRole,
                    existingRawMemberships = existingMemberships,
                  ),
                )
              } else {
                transaction.set(
                  userRef,
                  PetrolPumpSanitizer.buildUserPumpLinkCreatePayload(
                    uid = activeUser.uid,
                    rawName = activeUser.displayName,
                    rawEmail = activeUser.email,
                    rawPhotoUrl = activeUser.photoUrl,
                    pumpId = pump.pumpId,
                    pumpName = pump.pumpName,
                    role = resolvedRole,
                  ),
                )
              }

              PumpWorkspaceLookup.Linked(
                pump = pump,
                role = resolvedRole,
                fromCache = false,
                member = member,
                permissions = resolvedPermissions,
              )
            }
            .await()

        cache?.save(activeUser.uid, txLinked.pump, txLinked.role, txLinked.permissions)
        txLinked
      }

    return try {
      val linked =
        performSwitch()
          ?: return Result.failure(IllegalStateException("Timed out switching petrol pump."))
      Result.success(linked)
    } catch (e: CancellationException) {
      throw e
    } catch (e: IllegalStateException) {
      Result.failure(e)
    } catch (e: Exception) {
      val fsErr = unwrapFirestoreException(e)
      if (fsErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
        refreshTokenSafely(firebaseAuth, activeUser.uid, force = true)
        val retry = runCatching { performSwitch() }.getOrNull()
        if (retry != null) return Result.success(retry)
      }
      handleFirestoreError(e, OperationType.WRITE, trackedPath, firebaseAuth)
      Result.failure(e)
    }
  }

  override fun clearLocalCache(uid: String) {
    cache?.clear(uid)
  }

  private suspend fun refreshTokenSafely(
    firebaseAuth: FirebaseAuth,
    expectedUid: String,
    force: Boolean = false,
  ): AccountUser? {
    val fbUser = firebaseAuth.currentUser ?: return null
    if (fbUser.uid != expectedUid) return null
    return runCatching {
      withTimeoutOrNull(6_000L) {
        fbUser.reload().await()
        fbUser.getIdToken(force).await()
      }
      val updated = firebaseAuth.currentUser ?: fbUser
      AccountUser(
        uid = updated.uid,
        displayName = updated.displayName,
        email = updated.email,
        photoUrl = updated.photoUrl?.toString(),
        isEmailVerified = updated.isEmailVerified,
      )
    }.getOrNull()
  }

  @Suppress("UNCHECKED_CAST")
  private fun extractRawMemberships(userSnap: DocumentSnapshot): Map<String, Map<String, Any>> {
    val raw = userSnap.get("pumpMemberships") as? Map<*, *> ?: return emptyMap()
    val out = linkedMapOf<String, Map<String, Any>>()
    raw.forEach { (k, v) ->
      val key = k as? String
      val mapVal = v as? Map<*, *>
      if (key != null && PumpIdGenerator.isValidPumpId(key) && mapVal != null) {
        val cleaned = buildMap<String, Any> {
          (mapVal["pumpId"] as? String)?.let { put("pumpId", it) }
          (mapVal["pumpName"] as? String)?.let { put("pumpName", it) }
          (mapVal["role"] as? String)?.let { put("role", it) }
          (mapVal["status"] as? String)?.let { put("status", it) }
          val joinedAtVal = mapVal["joinedAt"]
          if (joinedAtVal is Timestamp) put("joinedAt", joinedAtVal)
        }
        if (cleaned.containsKey("pumpId") && cleaned.containsKey("pumpName")) {
          out[key] = cleaned
        }
      }
    }
    return out
  }

  private fun buildUserLinkUpdateWithRawMemberships(
    pumpId: String,
    pumpName: String,
    role: PumpRole,
    existingRawMemberships: Map<String, Map<String, Any>>,
  ): Map<String, Any> {
    val merged = LinkedHashMap<String, Any>(existingRawMemberships)
    merged[pumpId] = mapOf(
      "pumpId" to pumpId,
      "pumpName" to PetrolPumpSanitizer.sanitizePumpName(pumpName),
      "role" to role.firestoreValue,
      "status" to "ACTIVE",
    )
    return mapOf(
      "primaryPumpId" to pumpId,
      "primaryRole" to role.firestoreValue,
      "pumpMemberships" to merged,
      "lastLoginAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
    )
  }

  private suspend fun findAndLinkAnyActiveMembership(
    firestore: FirebaseFirestore,
    user: AccountUser,
    profile: UserProfile?,
    excludePumpId: String? = null,
  ): PumpWorkspaceLookup.Linked? {
    val candidatePumpIds = linkedSetOf<String>()
    profile?.pumpMemberships?.keys?.forEach { key ->
      if (PumpIdGenerator.isValidPumpId(key) && key != excludePumpId) {
        candidatePumpIds.add(key)
      }
    }
    val approvedReqs =
      runCatching {
          firestore
            .collection("pumpAccessRequests")
            .whereEqualTo("requesterUid", user.uid)
            .get()
            .await()
            .documents
            .mapNotNull {
              it.toObject(PumpAccessRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .filter { it.resolvedStatus() == AccessRequestStatus.APPROVED && it.pumpId != excludePumpId }
        }
        .getOrNull()
        .orEmpty()
    approvedReqs.forEach { candidatePumpIds.add(it.pumpId) }

    for (candidateId in candidatePumpIds) {
      val switched = switchActivePump(user, candidateId).getOrNull()
      if (switched != null) {
        return switched
      }
    }
    return null
  }

  private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
    generateSequence(error) { it.cause }
      .filterIsInstance<FirebaseFirestoreException>()
      .firstOrNull()

  private fun isNetworkOrUnavailable(e: Throwable): Boolean {
    val causes = generateSequence(e) { it.cause }.toList()
    if (causes.any { it is FirebaseNetworkException }) return true
    val fs = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    return fs?.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
      fs?.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
  }

  private fun roleSortOrder(role: PumpRole): Int =
    when (role) {
      PumpRole.OWNER -> 0
      PumpRole.MANAGER -> 1
      PumpRole.WORKER -> 2
    }

  companion object {
    private const val MAX_ID_ATTEMPTS = 8
    private const val OPERATION_TIMEOUT_MS = 15_000L
  }
}
