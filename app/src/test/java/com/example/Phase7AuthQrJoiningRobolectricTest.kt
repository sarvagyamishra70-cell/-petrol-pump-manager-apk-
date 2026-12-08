package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.AccessRequestSource
import com.example.data.model.AccessRequestStatus
import com.example.data.model.AppSettingsEntity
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
import com.example.data.remote.AccountRepository
import com.example.data.remote.AccountUser
import com.example.data.remote.ConnectivityObserver
import com.example.data.remote.ParsedJoinInput
import com.example.data.remote.PumpIdGenerator
import com.example.data.remote.PumpOperationContext
import com.example.data.remote.PumpRegistrationOutcome
import com.example.data.remote.PumpWorkspaceLookup
import com.example.data.remote.PumpWorkspaceRepository
import com.example.data.remote.UserProfileSyncOutcome
import com.example.data.remote.mapAccountErrorToUserMessage
import com.example.ui.screens.AccountManagementScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.WorkerNotLinkedScreen
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.viewmodel.AccountViewModel
import com.example.ui.viewmodel.JoinPumpPreview
import com.example.ui.viewmodel.OnboardingStep
import com.example.ui.viewmodel.PumpWorkspaceUiState
import com.example.ui.viewmodel.PumpWorkspaceViewModel
import com.example.util.QrCodeHelper
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase7AuthQrJoiningRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private class FakeConnectivityObserver(initialOnline: Boolean = true) : ConnectivityObserver {
    val mutableOnline = MutableStateFlow(initialOnline)
    override val isOnline: StateFlow<Boolean> = mutableOnline
  }

  private class FakePhase7AccountRepository(
    initialUser: AccountUser? = null,
    override val isFirebaseAvailable: Boolean = true,
  ) : AccountRepository {
    val authFlow = MutableStateFlow(initialUser)
    val profilesByUid = mutableMapOf<String, MutableStateFlow<Result<UserProfile?>>>()
    val syncedUids = mutableListOf<String>()
    val syncResultsByUid = mutableMapOf<String, Result<UserProfileSyncOutcome>>()

    override val currentUser: AccountUser?
      get() = authFlow.value

    override fun authUserFlow(): Flow<AccountUser?> = authFlow

    override fun observeUserProfile(uid: String): Flow<Result<UserProfile?>> =
      profilesByUid.getOrPut(uid) { MutableStateFlow(Result.success(null)) }

    override suspend fun syncUserProfileOnLogin(user: AccountUser): Result<UserProfileSyncOutcome> {
      syncedUids += user.uid
      return syncResultsByUid[user.uid] ?: Result.success(UserProfileSyncOutcome.UPDATED)
    }

    override suspend fun verifySession(): Result<AccountUser?> = Result.success(authFlow.value)
  }

  private class FakePhase7WorkspaceRepository : PumpWorkspaceRepository {
    val checkResultsByUid = mutableMapOf<String, Result<PumpWorkspaceLookup>>()
    val membershipsByUid = mutableMapOf<String, List<PumpMembershipSummary>>()
    val directoryByPumpId = mutableMapOf<String, PumpDirectoryEntry>()
    val qrById = mutableMapOf<String, PumpQrInvitation>()
    val pumpById = mutableMapOf<String, PetrolPump>()
    val membersByPumpId = mutableMapOf<String, List<PumpMember>>()

    val observedPumpFlows = mutableMapOf<String, MutableStateFlow<Result<PetrolPump?>>>()
    val observedCurrentMemberFlows = mutableMapOf<String, MutableStateFlow<Result<PumpMember?>>>()
    val observedMembersFlows = mutableMapOf<String, MutableStateFlow<Result<List<PumpMember>>>>()
    val observedOwnerQrFlows = mutableMapOf<String, MutableStateFlow<Result<List<PumpQrInvitation>>>>()
    val observedOwnerRequestsFlows =
      mutableMapOf<String, MutableStateFlow<Result<List<PumpAccessRequest>>>>()
    val observedWorkerRequestsFlows =
      mutableMapOf<String, MutableStateFlow<Result<List<PumpAccessRequest>>>>()

    val observedPumpQueries = mutableListOf<Pair<String, String>>()
    val cancelledRequestIds = mutableListOf<String>()
    val rejectedRequestIds = mutableListOf<String>()
    val approvedRequests = mutableListOf<Triple<String, PumpRole, MemberPermissions>>()
    val linkedApprovedPairs = mutableListOf<Pair<String, String>>()
    val switchedPairs = mutableListOf<Pair<String, String>>()

    override suspend fun checkUserWorkspace(
      user: AccountUser,
      isOnline: Boolean,
    ): Result<PumpWorkspaceLookup> =
      checkResultsByUid[user.uid] ?: Result.success(PumpWorkspaceLookup.Unlinked)

    override fun observePump(pumpId: String, uid: String): Flow<Result<PetrolPump?>> {
      observedPumpQueries += (uid to pumpId)
      return observedPumpFlows.getOrPut(pumpId) { MutableStateFlow(Result.success(pumpById[pumpId])) }
    }

    override fun observeCurrentMember(pumpId: String, uid: String): Flow<Result<PumpMember?>> =
      observedCurrentMemberFlows.getOrPut("${pumpId}_$uid") {
        MutableStateFlow(Result.success(null))
      }

    override fun observePumpMembers(pumpId: String, uid: String): Flow<Result<List<PumpMember>>> =
      observedMembersFlows.getOrPut(pumpId) {
        MutableStateFlow(Result.success(membersByPumpId[pumpId].orEmpty()))
      }

    override suspend fun registerPetrolPump(
      user: AccountUser,
      pumpName: String,
      address: String?,
      contactNumber: String?,
    ): Result<PumpRegistrationOutcome> =
      Result.failure(UnsupportedOperationException("Not needed"))

    override suspend fun updatePumpDetails(
      pumpId: String,
      ownerUid: String,
      pumpName: String,
      address: String?,
      contactNumber: String?,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun updateMemberAccess(
      pumpId: String,
      ownerUid: String,
      targetUid: String,
      newRole: PumpRole,
      newPermissions: MemberPermissions,
      newStatus: String,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun removeMember(
      pumpId: String,
      ownerUid: String,
      targetUid: String,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun unlinkInactiveMembership(uid: String): Result<Unit> = Result.success(Unit)

    override suspend fun ensurePumpDirectory(pump: PetrolPump, ownerUid: String): Result<Unit> {
      directoryByPumpId[pump.pumpId] =
        PumpDirectoryEntry(pumpId = pump.pumpId, pumpName = pump.pumpName, status = pump.status)
      return Result.success(Unit)
    }

    override suspend fun lookupPumpForJoin(pumpId: String): Result<PumpDirectoryEntry?> =
      Result.success(directoryByPumpId[PumpIdGenerator.normalizePumpId(pumpId)])

    override suspend fun validateQrForJoin(
      pumpId: String,
      qrId: String,
      token: String,
    ): Result<PumpQrInvitation> {
      val qr = qrById[qrId]
        ?: return Result.failure(IllegalStateException("This QR code is invalid or no longer exists."))
      if (qr.pumpId != pumpId || qr.qrToken != token) {
        return Result.failure(IllegalStateException("This QR code does not match the petrol pump."))
      }
      if (!qr.qrIsUsable()) {
        return Result.failure(IllegalStateException("This QR code has expired or was revoked."))
      }
      return Result.success(qr)
    }

    override fun observeOwnerQrInvitations(
      pumpId: String,
      ownerUid: String,
    ): Flow<Result<List<PumpQrInvitation>>> =
      observedOwnerQrFlows.getOrPut(pumpId) { MutableStateFlow(Result.success(emptyList())) }

    override suspend fun createQrInvitation(
      owner: AccountUser,
      pump: PetrolPump,
      defaultRole: PumpRole,
      defaultPermissions: MemberPermissions,
      expiryMillis: Long,
    ): Result<PumpQrInvitation> {
      val qrId = PumpIdGenerator.generateQrId()
      val token = PumpIdGenerator.generateInvitationToken()
      val qr =
        PumpQrInvitation(
          id = qrId,
          qrId = qrId,
          pumpId = pump.pumpId,
          pumpName = pump.pumpName,
          qrToken = token,
          defaultRole = defaultRole.firestoreValue,
          defaultPermissions = defaultPermissions,
          createdByUid = owner.uid,
          status = QrInvitationStatus.ACTIVE.firestoreValue,
          createdAt = Timestamp(Date(System.currentTimeMillis() - 1_000L)),
          expiresAt = PetrolPumpSanitizer.expiryTimestampForDuration(expiryMillis),
        )
      qrById[qrId] = qr
      val list = qrById.values.filter { it.pumpId == pump.pumpId }
      observedOwnerQrFlows.getOrPut(pump.pumpId) { MutableStateFlow(Result.success(emptyList())) }.value =
        Result.success(list)
      return Result.success(qr)
    }

    override suspend fun revokeQrInvitation(ownerUid: String, qrId: String): Result<Unit> {
      val existing = qrById[qrId] ?: return Result.success(Unit)
      val revoked = existing.copy(status = QrInvitationStatus.REVOKED.firestoreValue)
      qrById[qrId] = revoked
      val list = qrById.values.filter { it.pumpId == existing.pumpId }
      observedOwnerQrFlows
        .getOrPut(existing.pumpId) { MutableStateFlow(Result.success(emptyList())) }
        .value = Result.success(list)
      return Result.success(Unit)
    }

    override suspend fun regenerateQrInvitation(
      owner: AccountUser,
      pump: PetrolPump,
      previousQrId: String?,
      defaultRole: PumpRole,
      defaultPermissions: MemberPermissions,
      expiryMillis: Long,
    ): Result<PumpQrInvitation> {
      if (!previousQrId.isNullOrBlank()) {
        revokeQrInvitation(owner.uid, previousQrId)
      }
      return createQrInvitation(owner, pump, defaultRole, defaultPermissions, expiryMillis)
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
      val reqId = PumpIdGenerator.generateRequestId()
      val req =
        PumpAccessRequest(
          id = reqId,
          requestId = reqId,
          pumpId = pumpId,
          pumpName = pumpName,
          requesterUid = user.uid,
          requesterName = user.displayName ?: "Worker",
          requesterEmail = user.email.orEmpty(),
          requesterEmailLower = PetrolPumpSanitizer.normalizeEmailLower(user.email.orEmpty()),
          requestedRole = requestedRole.firestoreValue,
          source = source.firestoreValue,
          qrId = qrId,
          qrToken = qrToken,
          note = PetrolPumpSanitizer.sanitizeOptionalNote(note),
          status = AccessRequestStatus.PENDING.firestoreValue,
          createdAt = Timestamp(Date(System.currentTimeMillis() - 500L)),
        )
      val workerFlow =
        observedWorkerRequestsFlows.getOrPut(user.uid) {
          MutableStateFlow(Result.success(emptyList()))
        }
      workerFlow.value = Result.success(workerFlow.value.getOrNull().orEmpty() + req)
      val ownerFlow =
        observedOwnerRequestsFlows.getOrPut(pumpId) {
          MutableStateFlow(Result.success(emptyList()))
        }
      ownerFlow.value = Result.success(ownerFlow.value.getOrNull().orEmpty() + req)
      return Result.success(req)
    }

    override suspend fun cancelAccessRequest(userUid: String, requestId: String): Result<Unit> {
      cancelledRequestIds += requestId
      val workerFlow = observedWorkerRequestsFlows[userUid]
      if (workerFlow != null) {
        workerFlow.value =
          Result.success(
            workerFlow.value.getOrNull().orEmpty().map {
              if (it.requestId == requestId) {
                it.copy(status = AccessRequestStatus.CANCELLED.firestoreValue)
              } else {
                it
              }
            }
          )
      }
      return Result.success(Unit)
    }

    override fun observeWorkerAccessRequests(userUid: String): Flow<Result<List<PumpAccessRequest>>> =
      observedWorkerRequestsFlows.getOrPut(userUid) {
        MutableStateFlow(Result.success(emptyList()))
      }

    override fun observeOwnerAccessRequests(
      pumpId: String,
      ownerUid: String,
    ): Flow<Result<List<PumpAccessRequest>>> =
      observedOwnerRequestsFlows.getOrPut(pumpId) {
        MutableStateFlow(Result.success(emptyList()))
      }

    override suspend fun approveAccessRequest(
      owner: AccountUser,
      pump: PetrolPump,
      request: PumpAccessRequest,
      assignedRole: PumpRole,
      assignedPermissions: MemberPermissions,
    ): Result<Unit> {
      approvedRequests += Triple(request.requestId, assignedRole, assignedPermissions)
      val approvedMember =
        PumpMember(
          uid = request.requesterUid,
          pumpId = pump.pumpId,
          name = request.requesterName,
          email = request.requesterEmail,
          role = assignedRole.firestoreValue,
          status = "ACTIVE",
          permissions = assignedPermissions,
          acceptedRequestId = request.requestId,
        )
      observedCurrentMemberFlows
        .getOrPut("${pump.pumpId}_${request.requesterUid}") { MutableStateFlow(Result.success(null)) }
        .value = Result.success(approvedMember)
      val ownerFlow = observedOwnerRequestsFlows[pump.pumpId]
      if (ownerFlow != null) {
        ownerFlow.value =
          Result.success(
            ownerFlow.value.getOrNull().orEmpty().map {
              if (it.requestId == request.requestId) {
                it.copy(
                  status = AccessRequestStatus.APPROVED.firestoreValue,
                  assignedRole = assignedRole.firestoreValue,
                  assignedPermissions = assignedPermissions,
                  reviewedByUid = owner.uid,
                )
              } else {
                it
              }
            }
          )
      }
      val workerFlow = observedWorkerRequestsFlows[request.requesterUid]
      if (workerFlow != null) {
        workerFlow.value =
          Result.success(
            workerFlow.value.getOrNull().orEmpty().map {
              if (it.requestId == request.requestId) {
                it.copy(
                  status = AccessRequestStatus.APPROVED.firestoreValue,
                  assignedRole = assignedRole.firestoreValue,
                  assignedPermissions = assignedPermissions,
                  reviewedByUid = owner.uid,
                )
              } else {
                it
              }
            }
          )
      }
      return Result.success(Unit)
    }

    override suspend fun rejectAccessRequest(ownerUid: String, requestId: String): Result<Unit> {
      rejectedRequestIds += requestId
      return Result.success(Unit)
    }

    override suspend fun linkApprovedMembership(
      user: AccountUser,
      pumpId: String,
    ): Result<PumpWorkspaceLookup.Linked> {
      linkedApprovedPairs += (user.uid to pumpId)
      val pump = pumpById[pumpId]
        ?: return Result.failure(IllegalStateException("Pump missing"))
      return Result.success(
        PumpWorkspaceLookup.Linked(
          pump = pump,
          role = PumpRole.WORKER,
          permissions = MemberPermissions.defaultForRole(PumpRole.WORKER),
        )
      )
    }

    override suspend fun listUserMemberships(user: AccountUser): Result<List<PumpMembershipSummary>> =
      Result.success(membershipsByUid[user.uid].orEmpty())

    override suspend fun switchActivePump(
      user: AccountUser,
      targetPumpId: String,
    ): Result<PumpWorkspaceLookup.Linked> {
      switchedPairs += (user.uid to targetPumpId)
      val pump = pumpById[targetPumpId]
        ?: return Result.failure(IllegalStateException("Target pump unavailable"))
      val role =
        if (pump.ownerUid == user.uid) PumpRole.OWNER else PumpRole.MANAGER
      val perms = MemberPermissions.defaultForRole(role)
      observedCurrentMemberFlows
        .getOrPut("${pump.pumpId}_${user.uid}") { MutableStateFlow(Result.success(null)) }
        .value =
        Result.success(
          PumpMember(
            uid = user.uid,
            pumpId = pump.pumpId,
            name = user.displayName ?: "Member",
            email = user.email.orEmpty(),
            role = role.firestoreValue,
            status = "ACTIVE",
            permissions = perms,
          )
        )
      return Result.success(
        PumpWorkspaceLookup.Linked(
          pump = pump,
          role = role,
          permissions = perms,
        )
      )
    }

    override fun clearLocalCache(uid: String) = Unit
  }

  @Test
  fun `PumpIdGenerator parses QR join URIs, normalized Pump IDs, JSON, and rejects invalid inputs`() {
    val qrId = PumpIdGenerator.generateQrId()
    val token = PumpIdGenerator.generateInvitationToken()
    val pumpId = "PUMP-7K9A2M4X"
    val joinUri = PumpIdGenerator.buildQrJoinUri(pumpId = pumpId, qrId = qrId, token = token)

    val parsedUri = PumpIdGenerator.parseQrCodeContent(joinUri)
    assertEquals(ParsedJoinInput.QrPayload(pumpId = pumpId, qrId = qrId, token = token), parsedUri)

    val parsedNormalizedId = PumpIdGenerator.parseQrCodeContent("  pump-7k9a2m4x ")
    assertEquals(ParsedJoinInput.DirectPumpId(pumpId), parsedNormalizedId)

    val parsedJson =
      PumpIdGenerator.parseQrCodeContent("""{"pumpId":"pump-7k9a2m4x","qrId":"$qrId","token":"$token"}""")
    assertEquals(ParsedJoinInput.QrPayload(pumpId = pumpId, qrId = qrId, token = token), parsedJson)

    assertNull(PumpIdGenerator.parseQrCodeContent("invalid-text"))
    assertNull(PumpIdGenerator.parseQrCodeContent("fueldesk://join?pumpId=BAD"))
  }

  @Test
  fun `QrCodeHelper encodes and decodes QR bitmap and shareable card round-trip`() {
    val qrId = PumpIdGenerator.generateQrId()
    val token = PumpIdGenerator.generateInvitationToken()
    val uri = PumpIdGenerator.buildQrJoinUri("PUMP-7K9A2M4X", qrId, token)

    val rawBitmap = QrCodeHelper.generateQrBitmap(uri, sizePx = 512)
    assertNotNull(rawBitmap)
    assertEquals(uri, QrCodeHelper.decodeQrFromBitmap(rawBitmap!!))

    val cardBitmap =
      QrCodeHelper.generateShareableQrCardBitmap(
        content = uri,
        pumpName = "Highway Star Fuels",
        pumpId = "PUMP-7K9A2M4X",
      )
    assertNotNull(cardBitmap)
    assertEquals(uri, QrCodeHelper.decodeQrFromBitmap(cardBitmap!!))
  }

  @Test
  fun `PumpQrInvitation enforces active, expired, and revoked states and payloads omit id and match rules`() {
    val now = 1_750_000_000_000L
    val activeQr =
      PumpQrInvitation(
        qrId = "QR-123456789012",
        pumpId = "PUMP-7K9A2M4X",
        pumpName = "Highway Fuels",
        qrToken = "tok_1234567890123456789012345678",
        status = QrInvitationStatus.ACTIVE.firestoreValue,
        expiresAt = Timestamp(Date(now + 60_000L)),
      )
    assertTrue(activeQr.qrIsUsable(now))
    assertEquals(QrInvitationStatus.ACTIVE, activeQr.effectiveStatus(now))

    val expiredQr = activeQr.copy(expiresAt = Timestamp(Date(now - 1_000L)))
    assertFalse(expiredQr.qrIsUsable(now))
    assertEquals(QrInvitationStatus.EXPIRED, expiredQr.effectiveStatus(now))

    val revokedQr = activeQr.copy(status = QrInvitationStatus.REVOKED.firestoreValue)
    assertFalse(revokedQr.qrIsUsable(now))
    assertEquals(QrInvitationStatus.REVOKED, revokedQr.effectiveStatus(now))

    val reqPayload =
      PetrolPumpSanitizer.buildCreateAccessRequestPayload(
        requestId = "REQ-123456789012",
        pumpId = "PUMP-7K9A2M4X",
        pumpName = "Highway Fuels",
        requesterUid = "worker_1",
        requesterName = "Arjun",
        requesterEmail = "ARJUN@example.com",
        requesterPhotoUrl = null,
        requestedRole = PumpRole.OWNER, // coerced down to MANAGER
        source = AccessRequestSource.QR_CODE,
        qrId = activeQr.qrId,
        qrToken = activeQr.qrToken,
        note = "Night shift operator",
      )
    assertFalse(reqPayload.containsKey("id"))
    assertEquals(PumpRole.MANAGER.firestoreValue, reqPayload["requestedRole"])
    assertEquals("arjun@example.com", reqPayload["requesterEmailLower"])
    assertEquals("PENDING", reqPayload["status"])
    assertTrue(reqPayload["createdAt"] is FieldValue)

    val merged =
      PetrolPumpSanitizer.buildMergedMembershipsMap(
        pumpId = "PUMP-SECOND99",
        pumpName = "Branch 2",
        role = PumpRole.MANAGER,
        existingMemberships =
          mapOf(
            "PUMP-7K9A2M4X" to
              PumpMembershipSummary(
                pumpId = "PUMP-7K9A2M4X",
                pumpName = "Highway Fuels",
                role = PumpRole.WORKER.firestoreValue,
                status = "ACTIVE",
              )
          ),
      )
    assertEquals(2, merged.size)
    assertTrue(merged.containsKey("PUMP-7K9A2M4X"))
    assertTrue(merged.containsKey("PUMP-SECOND99"))
  }

  @Test
  fun `AccountViewModel isolates errors and profile sync when switching Google accounts`() =
    runTest {
      val dispatcher = StandardTestDispatcher(testScheduler)
      Dispatchers.setMain(dispatcher)
      try {
        val userA = AccountUser("uid_A", "Owner A", "a@example.com", null)
        val userB = AccountUser("uid_B", "Worker B", "b@example.com", null)
        val accountRepo = FakePhase7AccountRepository(userA)
        accountRepo.syncResultsByUid[userA.uid] =
          Result.failure(
            FirebaseFirestoreException(
              "PERMISSION_DENIED",
              FirebaseFirestoreException.Code.PERMISSION_DENIED,
            )
          )
        accountRepo.syncResultsByUid[userB.uid] = Result.success(UserProfileSyncOutcome.CREATED)

        val connectivity = FakeConnectivityObserver(true)
        val vm = AccountViewModel(accountRepo, connectivity, auth = null)
        val job = launch { vm.uiState.collect() }
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isSignedIn)
        assertNotNull(vm.uiState.value.errorMessage)
        assertFalse(vm.uiState.value.errorMessage!!.contains("sign out", ignoreCase = true))

        // Switch to User B cleanly resets previous error and syncs User B's profile
        accountRepo.authFlow.value = userB
        advanceUntilIdle()

        assertEquals("uid_B", vm.uiState.value.userId)
        assertNull(vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.profileSynced)
        assertTrue(accountRepo.syncedUids.contains("uid_B"))

        // Context-aware error message check for QR management
        val msg =
          mapAccountErrorToUserMessage(
            FirebaseFirestoreException(
              "PERMISSION_DENIED",
              FirebaseFirestoreException.Code.PERMISSION_DENIED,
            ),
            isOnline = true,
            context = PumpOperationContext.QR_MANAGEMENT,
          )
        assertTrue(msg.contains("QR", ignoreCase = true) || msg.contains("Owner", ignoreCase = true))
        job.cancel()
      } finally {
        Dispatchers.resetMain()
      }
    }

  @Test
  fun `PumpWorkspaceViewModel isolates pump state across user switch and prevents stale pump listener`() =
    runTest {
      val dispatcher = StandardTestDispatcher(testScheduler)
      Dispatchers.setMain(dispatcher)
      try {
        val owner = AccountUser("uid_owner", "Raj", "raj@example.com", null)
        val worker = AccountUser("uid_worker", "Kiran", "kiran@example.com", null)
        val pump1 = PetrolPump("PUMP-111111", "PUMP-111111", "Pump One", ownerUid = owner.uid)

        val accountRepo = FakePhase7AccountRepository(owner)
        val workspaceRepo = FakePhase7WorkspaceRepository()
        workspaceRepo.pumpById[pump1.pumpId] = pump1
        workspaceRepo.checkResultsByUid[owner.uid] =
          Result.success(PumpWorkspaceLookup.Linked(pump = pump1, role = PumpRole.OWNER))
        workspaceRepo.checkResultsByUid[worker.uid] = Result.success(PumpWorkspaceLookup.Unlinked)

        val vm =
          PumpWorkspaceViewModel(
            accountRepository = accountRepo,
            pumpWorkspaceRepository = workspaceRepo,
            connectivityObserver = FakeConnectivityObserver(true),
          )
        val job = launch { vm.uiState.collect() }
        advanceUntilIdle()

        assertEquals(pump1.pumpId, vm.uiState.value.linkedPump?.pumpId)
        assertTrue(workspaceRepo.directoryByPumpId.containsKey(pump1.pumpId))

        // Switch directly to worker account without leaked Pump One state or listener query
        workspaceRepo.observedPumpQueries.clear()
        accountRepo.authFlow.value = worker
        advanceUntilIdle()

        assertNull(vm.uiState.value.linkedPump)
        assertEquals(OnboardingStep.ROLE_SELECTION, vm.uiState.value.onboardingStep)
        assertFalse(
          workspaceRepo.observedPumpQueries.any {
            it.first == worker.uid && it.second == pump1.pumpId
          }
        )
        job.cancel()
      } finally {
        Dispatchers.resetMain()
      }
    }

  @Test
  fun `Owner QR generation, Worker Pump ID & QR request, Owner approval, auto-linking, and multi-pump switching work end-to-end`() =
    runTest {
      val dispatcher = StandardTestDispatcher(testScheduler)
      Dispatchers.setMain(dispatcher)
      try {
        val owner = AccountUser("uid_owner", "Owner", "owner@example.com", null)
        val worker = AccountUser("uid_worker", "Worker", "worker@example.com", null)
        val pump1 = PetrolPump("PUMP-7K9A2M4X", "PUMP-7K9A2M4X", "Apex Fuels", ownerUid = owner.uid)
        val pump2 = PetrolPump("PUMP-9M2P4X7Q", "PUMP-9M2P4X7Q", "Highway 2", ownerUid = owner.uid)

        val accountRepo = FakePhase7AccountRepository(owner)
        val workspaceRepo = FakePhase7WorkspaceRepository()
        workspaceRepo.pumpById[pump1.pumpId] = pump1
        workspaceRepo.pumpById[pump2.pumpId] = pump2
        workspaceRepo.directoryByPumpId[pump1.pumpId] =
          PumpDirectoryEntry(pump1.pumpId, pump1.pumpName, "ACTIVE")
        workspaceRepo.directoryByPumpId[pump2.pumpId] =
          PumpDirectoryEntry(pump2.pumpId, pump2.pumpName, "ACTIVE")

        workspaceRepo.checkResultsByUid[owner.uid] =
          Result.success(PumpWorkspaceLookup.Linked(pump1, PumpRole.OWNER))
        workspaceRepo.checkResultsByUid[worker.uid] = Result.success(PumpWorkspaceLookup.Unlinked)
        workspaceRepo.membershipsByUid[worker.uid] =
          listOf(
            PumpMembershipSummary(pump1.pumpId, pump1.pumpName, PumpRole.WORKER.firestoreValue, "ACTIVE"),
            PumpMembershipSummary(pump2.pumpId, pump2.pumpName, PumpRole.MANAGER.firestoreValue, "ACTIVE"),
          )

        val vm =
          PumpWorkspaceViewModel(
            accountRepository = accountRepo,
            pumpWorkspaceRepository = workspaceRepo,
            connectivityObserver = FakeConnectivityObserver(true),
          )
        val job = launch { vm.uiState.collect() }
        advanceUntilIdle()

        // 1. Owner creates a QR invitation
        vm.generateQrCode(
          defaultRole = PumpRole.WORKER,
          defaultPermissions = MemberPermissions.defaultForRole(PumpRole.WORKER),
          expiryMillis = PetrolPumpSanitizer.QR_EXPIRY_7D_MILLIS,
        )
        advanceUntilIdle()
        val firstQr = vm.uiState.value.activeQrInvitation
        assertNotNull(firstQr)

        // Regenerate revokes previous QR & issues a fresh usable QR
        vm.regenerateQrCode(
          defaultRole = PumpRole.MANAGER,
          defaultPermissions = MemberPermissions.defaultForRole(PumpRole.MANAGER),
          expiryMillis = PetrolPumpSanitizer.QR_EXPIRY_7D_MILLIS,
        )
        advanceUntilIdle()
        val secondQr = vm.uiState.value.activeQrInvitation
        assertNotNull(secondQr)
        assertTrue(firstQr!!.qrId != secondQr!!.qrId)
        assertFalse(workspaceRepo.qrById[firstQr.qrId]!!.qrIsUsable())

        // 2. Worker enters Pump ID manually -> previews -> cancels -> scans valid QR -> submits request
        accountRepo.authFlow.value = worker
        advanceUntilIdle()

        vm.previewJoinInput(pump1.pumpId.lowercase())
        advanceUntilIdle()
        assertTrue(vm.uiState.value.joinPreview is JoinPumpPreview.PumpIdFound)

        val qrUri = PumpIdGenerator.buildQrJoinUri(secondQr.pumpId, secondQr.qrId, secondQr.qrToken)
        vm.previewJoinInput(qrUri)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.joinPreview is JoinPumpPreview.QrVerified)

        var submitted = false
        vm.submitJoinRequest("Morning shift helper") { submitted = true }
        advanceUntilIdle()
        assertTrue(submitted)
        assertEquals(1, vm.uiState.value.workerAccessRequests.size)
        val pendingReq = vm.uiState.value.workerAccessRequests.first()
        assertEquals(AccessRequestStatus.PENDING, pendingReq.resolvedStatus())

        // 3. Owner approves the request
        accountRepo.authFlow.value = owner
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.ownerAccessRequests.size)
        vm.approveAccessRequest(
          request = pendingReq,
          assignedRole = PumpRole.WORKER,
          assignedPermissions = MemberPermissions.defaultForRole(PumpRole.WORKER),
        )
        advanceUntilIdle()
        assertEquals(1, workspaceRepo.approvedRequests.size)

        // 4. Worker auto-links when APPROVED request is observed
        accountRepo.authFlow.value = worker
        advanceUntilIdle()
        assertTrue(workspaceRepo.linkedApprovedPairs.contains(worker.uid to pump1.pumpId))
        assertEquals(pump1.pumpId, vm.uiState.value.linkedPump?.pumpId)

        // 5. Worker switches to Pump 2
        var switched = false
        vm.switchActivePump(pump2.pumpId) { switched = true }
        advanceUntilIdle()
        assertTrue(switched)
        assertEquals(pump2.pumpId, vm.uiState.value.linkedPump?.pumpId)
        assertEquals(PumpRole.MANAGER, vm.uiState.value.memberRole)
        job.cancel()
      } finally {
        Dispatchers.resetMain()
      }
    }

  @Test
  fun `WorkerNotLinkedScreen shows Scan QR, Pump ID, and pending request cancel controls`() {
    val req =
      PumpAccessRequest(
        requestId = "REQ-TEST0001",
        pumpId = "PUMP-7K9A2M4X",
        pumpName = "Apex Highway Fuels",
        requesterUid = "uid_worker",
        requesterName = "Kiran",
        requesterEmail = "kiran@example.com",
        source = AccessRequestSource.PUMP_ID.firestoreValue,
        status = AccessRequestStatus.PENDING.firestoreValue,
      )
    var cancelledId: String? = null

    composeTestRule.setContent {
      FuelDeskTheme {
        WorkerNotLinkedScreen(
          uiState =
            PumpWorkspaceUiState(
              isSignedIn = true,
              isOnline = true,
              userId = "uid_worker",
              userName = "Kiran",
              userEmail = "kiran@example.com",
              workerAccessRequests = listOf(req),
            ),
          onRefreshCheck = {},
          onBackToRoleSelection = {},
          onSignOut = {},
          onCancelJoinRequest = { cancelledId = it },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("worker_scan_qr_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("worker_enter_pump_id_button").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("worker_not_linked_list")
      .performScrollToNode(hasTestTag("worker_cancel_request_REQ-TEST0001"))
    composeTestRule.onNodeWithTag("worker_cancel_request_REQ-TEST0001").performClick()
    composeTestRule.waitForIdle()
    assertEquals("REQ-TEST0001", cancelledId)
  }

  @Test
  fun `AccountManagementScreen displays Requests filter, QR pass status, Switch Pump, and Review sheet`() {
    val pump = PetrolPump("PUMP-7K9A2M4X", "PUMP-7K9A2M4X", "Apex Fuels", ownerUid = "uid_owner")
    val pendingReq =
      PumpAccessRequest(
        requestId = "REQ-999111",
        pumpId = pump.pumpId,
        pumpName = pump.pumpName,
        requesterUid = "uid_worker",
        requesterName = "Suman Rao",
        requesterEmail = "suman@example.com",
        requestedRole = PumpRole.WORKER.firestoreValue,
        source = AccessRequestSource.QR_CODE.firestoreValue,
        status = AccessRequestStatus.PENDING.firestoreValue,
      )
    val activeQr =
      PumpQrInvitation(
        qrId = "QR-TEST12345678",
        pumpId = pump.pumpId,
        pumpName = pump.pumpName,
        qrToken = "tok_123456789012345678901234567890",
        status = QrInvitationStatus.ACTIVE.firestoreValue,
        expiresAt = PetrolPumpSanitizer.expiryTimestampForDuration(PetrolPumpSanitizer.QR_EXPIRY_7D_MILLIS),
      )
    var approvedRequestId: String? = null
    var switchedToPumpId: String? = null

    composeTestRule.setContent {
      FuelDeskTheme {
        AccountManagementScreen(
          uiState =
            PumpWorkspaceUiState(
              isSignedIn = true,
              isOnline = true,
              userId = "uid_owner",
              userName = "Rajesh",
              userEmail = "owner@example.com",
              linkedPump = pump,
              memberRole = PumpRole.OWNER,
              members =
                listOf(
                  PumpMember(
                    uid = "uid_owner",
                    pumpId = pump.pumpId,
                    name = "Rajesh",
                    email = "owner@example.com",
                    role = PumpRole.OWNER.firestoreValue,
                    status = "ACTIVE",
                  )
                ),
              availableMemberships =
                listOf(
                  PumpMembershipSummary(pump.pumpId, pump.pumpName, PumpRole.OWNER.firestoreValue, "ACTIVE"),
                  PumpMembershipSummary("PUMP-SECOND99", "Second Station", PumpRole.MANAGER.firestoreValue, "ACTIVE"),
                ),
              activeQrInvitation = activeQr,
              ownerQrInvitations = listOf(activeQr),
              ownerAccessRequests = listOf(pendingReq),
            ),
          onUpdateMemberAccess = { _, _, _, _ -> },
          onRemoveMember = {},
          onUpdatePumpDetails = { _, _, _ -> },
          onCopyPumpId = {},
          onDismissError = {},
          onNavigateBack = {},
          onApproveAccessRequest = { req, _, _ -> approvedRequestId = req.requestId },
          onSwitchActivePump = { id, onDone ->
            switchedToPumpId = id
            onDone()
          },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("acct_share_qr_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("acct_switch_pump_button").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("switch_pump_option_PUMP-SECOND99").performClick()
    composeTestRule.waitForIdle()
    assertEquals("PUMP-SECOND99", switchedToPumpId)

    composeTestRule
      .onNodeWithTag("account_management_list")
      .performScrollToNode(hasTestTag("acct_review_request_REQ-999111"))
    composeTestRule.onNodeWithTag("acct_review_request_REQ-999111").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("review_approve_button").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals("REQ-999111", approvedRequestId)
  }

  @Test
  fun `MoreScreen shows pending join requests count in Account Management card for Owner`() {
    composeTestRule.setContent {
      FuelDeskTheme {
        MoreScreen(
          settings = AppSettingsEntity(stationName = "Apex Fuels"),
          activeEmployeeCount = 2,
          totalEmployeeCount = 2,
          savedClosingsCount = 0,
          onOpenDailyClosing = {},
          onOpenReports = {},
          onOpenProfitCalculator = {},
          onOpenEmployees = {},
          onOpenTankConfig = {},
          onOpenSettings = {},
          memberRole = PumpRole.OWNER,
          isWorkspaceLinked = true,
          memberCount = 4,
          pendingAccessRequestsCount = 2,
          onOpenAccountManagement = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithText("Members (4), QR code joining & permissions • 2 join requests")
      .assertIsDisplayed()
  }
}
