package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.example.data.model.AppSettingsEntity
import com.example.data.model.MemberPermissions
import com.example.data.model.PetrolPump
import com.example.data.model.PetrolPumpSanitizer
import com.example.data.model.PumpMember
import com.example.data.model.PumpRole
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.example.data.remote.AccountRepository
import com.example.data.remote.AccountUser
import com.example.data.remote.ConnectivityObserver
import com.example.data.remote.PumpIdGenerator
import com.example.data.remote.PumpRegistrationOutcome
import com.example.data.remote.PumpWorkspaceLookup
import com.example.data.remote.PumpWorkspaceRepository
import com.example.data.remote.UserProfileSyncOutcome
import com.example.ui.screens.GoogleSignInScreen
import com.example.ui.screens.PumpOnboardingScreen
import com.example.ui.screens.PumpRegistrationScreen
import com.example.ui.screens.PumpRegistrationSuccessScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WorkerNotLinkedScreen
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.viewmodel.AccountUiState
import com.example.ui.viewmodel.OnboardingStep
import com.example.ui.viewmodel.PumpWorkspaceUiState
import com.example.ui.viewmodel.PumpWorkspaceViewModel
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
class Phase3PumpWorkspaceRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private class FakeConnectivityObserver(initialOnline: Boolean = true) : ConnectivityObserver {
    val mutableOnline = MutableStateFlow(initialOnline)
    override val isOnline: StateFlow<Boolean> = mutableOnline
  }

  private class FakeAccountRepository(
    initialUser: AccountUser? = null,
    override val isFirebaseAvailable: Boolean = true,
  ) : AccountRepository {
    val authFlow = MutableStateFlow(initialUser)

    override val currentUser: AccountUser?
      get() = authFlow.value

    override fun authUserFlow(): Flow<AccountUser?> = authFlow

    override fun observeUserProfile(uid: String): Flow<Result<UserProfile?>> =
      flow { emit(Result.success(null)) }

    override suspend fun syncUserProfileOnLogin(user: AccountUser): Result<UserProfileSyncOutcome> =
      Result.success(UserProfileSyncOutcome.UPDATED)

    override suspend fun verifySession(): Result<AccountUser?> = Result.success(authFlow.value)
  }

  private class FakePumpWorkspaceRepository : PumpWorkspaceRepository {
    var nextCheckResult: Result<PumpWorkspaceLookup> = Result.success(PumpWorkspaceLookup.Unlinked)
    var nextRegisterResult: Result<PumpRegistrationOutcome>? = null
    var nextUpdateResult: Result<Unit> = Result.success(Unit)
    val observedPumpFlow = MutableStateFlow<Result<PetrolPump?>>(Result.success(null))

    var checkCallCount = 0
    var registerCallCount = 0
    var updateCallCount = 0
    val clearedUids = mutableListOf<String>()
    var pendingRegisterDeferred: CompletableDeferred<Result<PumpRegistrationOutcome>>? = null

    override suspend fun checkUserWorkspace(
      user: AccountUser,
      isOnline: Boolean,
    ): Result<PumpWorkspaceLookup> {
      checkCallCount++
      return nextCheckResult
    }

    override fun observePump(pumpId: String, uid: String): Flow<Result<PetrolPump?>> =
      observedPumpFlow

    override fun observeCurrentMember(pumpId: String, uid: String): Flow<Result<PumpMember?>> =
      flow { emit(Result.success(null)) }

    override fun observePumpMembers(pumpId: String, uid: String): Flow<Result<List<PumpMember>>> =
      flow { emit(Result.success(emptyList())) }

    override suspend fun registerPetrolPump(
      user: AccountUser,
      pumpName: String,
      address: String?,
      contactNumber: String?,
    ): Result<PumpRegistrationOutcome> {
      registerCallCount++
      val gate = pendingRegisterDeferred
      if (gate != null) {
        return gate.await()
      }
      return nextRegisterResult
        ?: Result.success(
          PumpRegistrationOutcome(
            pump =
              PetrolPump(
                id = "PUMP-9A7K2M4X",
                pumpId = "PUMP-9A7K2M4X",
                pumpName = PetrolPumpSanitizer.sanitizePumpName(pumpName),
                address = PetrolPumpSanitizer.sanitizeOptionalAddress(address),
                contactNumber = PetrolPumpSanitizer.sanitizeOptionalContact(contactNumber),
                ownerUid = user.uid,
                status = "ACTIVE",
                createdAt = Timestamp(Date(1_764_000_000_000L)),
              ),
            createdNew = true,
          )
        )
    }

    override suspend fun updatePumpDetails(
      pumpId: String,
      ownerUid: String,
      pumpName: String,
      address: String?,
      contactNumber: String?,
    ): Result<Unit> {
      updateCallCount++
      return nextUpdateResult
    }

    override suspend fun updateMemberAccess(
      pumpId: String,
      ownerUid: String,
      targetUid: String,
      newRole: PumpRole,
      newPermissions: MemberPermissions,
      newStatus: String,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun removeMember(pumpId: String, ownerUid: String, targetUid: String): Result<Unit> =
      Result.success(Unit)

    override suspend fun unlinkInactiveMembership(uid: String): Result<Unit> = Result.success(Unit)

    override fun clearLocalCache(uid: String) {
      clearedUids += uid
    }
  }

  @Test
  fun `PumpIdGenerator creates valid unique PUMP-XXXXXXXX identifiers without ambiguous characters`() {
    val ids = (1..500).map { PumpIdGenerator.generatePumpId() }
    assertEquals("Generated IDs should have very high uniqueness", 500, ids.toSet().size)
    ids.forEach { id ->
      assertTrue("Expected valid pump ID format: $id", PumpIdGenerator.isValidPumpId(id))
      assertEquals(13, id.length)
      val code = id.removePrefix("PUMP-")
      assertFalse(code.contains('0'))
      assertFalse(code.contains('O'))
      assertFalse(code.contains('1'))
      assertFalse(code.contains('I'))
      assertFalse(code.contains('L'))
    }

    assertTrue(PumpIdGenerator.isValidPumpId("PUMP-AB12CD"))
    assertTrue(PumpIdGenerator.isValidPumpId("PUMP-7K9A2M4X9Q"))
    assertFalse(PumpIdGenerator.isValidPumpId(""))
    assertFalse(PumpIdGenerator.isValidPumpId("pump-7K9A2M4X"))
    assertFalse(PumpIdGenerator.isValidPumpId("STATION-7K9A2M4X"))
    assertFalse(PumpIdGenerator.isValidPumpId("PUMP-123"))
  }

  @Test
  fun `PetrolPumpSanitizer validates pump name and builds Firestore rule-compliant payloads`() {
    assertNotNull(PetrolPumpSanitizer.validatePumpName(""))
    assertNotNull(PetrolPumpSanitizer.validatePumpName("A"))
    assertNull(PetrolPumpSanitizer.validatePumpName("Shree Ganesh Fuels"))

    val pumpPayload =
      PetrolPumpSanitizer.buildCreatePumpPayload(
        pumpId = "PUMP-7K9A2M4X",
        pumpName = "  Shree Ganesh Fuels  ",
        address = "  ",
        contactNumber = "  +91 9876543210  ",
        ownerUid = "owner_uid_1",
      )
    assertFalse(pumpPayload.containsKey("id"))
    assertEquals("PUMP-7K9A2M4X", pumpPayload["pumpId"])
    assertEquals("Shree Ganesh Fuels", pumpPayload["pumpName"])
    assertFalse(pumpPayload.containsKey("address"))
    assertEquals("+91 9876543210", pumpPayload["contactNumber"])
    assertEquals("owner_uid_1", pumpPayload["ownerUid"])
    assertEquals("ACTIVE", pumpPayload["status"])
    assertTrue(pumpPayload["createdAt"] is FieldValue)
    assertTrue(pumpPayload["updatedAt"] is FieldValue)

    val memberPayload =
      PetrolPumpSanitizer.buildCreateOwnerMemberPayload(
        pumpId = "PUMP-7K9A2M4X",
        uid = "owner_uid_1",
        rawName = "Rajesh Sharma",
        rawEmail = "rajesh@pump.in",
      )
    assertEquals("owner_uid_1", memberPayload["uid"])
    assertEquals("PUMP-7K9A2M4X", memberPayload["pumpId"])
    assertEquals("rajesh@pump.in", memberPayload["emailLower"])
    assertEquals("OWNER", memberPayload["role"])
    assertEquals("ACTIVE", memberPayload["status"])
    assertEquals(MemberPermissions.allEnabled().toMap(), memberPayload["permissions"])
    assertTrue(memberPayload["joinedAt"] is FieldValue)
    assertTrue(memberPayload["updatedAt"] is FieldValue)

    val userLinkUpdate =
      PetrolPumpSanitizer.buildUserPumpLinkUpdatePayload(
        pumpId = "PUMP-7K9A2M4X",
        pumpName = "Shree Ganesh Fuels",
      )
    assertEquals("PUMP-7K9A2M4X", userLinkUpdate["primaryPumpId"])
    assertEquals("OWNER", userLinkUpdate["primaryRole"])
    @Suppress("UNCHECKED_CAST")
    val memberships = userLinkUpdate["pumpMemberships"] as Map<String, Map<String, String>>
    assertEquals("OWNER", memberships["PUMP-7K9A2M4X"]?.get("role"))
    assertEquals("ACTIVE", memberships["PUMP-7K9A2M4X"]?.get("status"))
  }

  @Test
  fun `Case A & F - Unlinked owner registers once, blocks double-tap duplicates, and shows success before dashboard`() =
    runTest {
      val dispatcher = StandardTestDispatcher(testScheduler)
      Dispatchers.setMain(dispatcher)
      try {
        val connectivity = FakeConnectivityObserver(initialOnline = true)
        val user = AccountUser("owner_1", "Rajesh Patel", "rajesh@pump.in", null)
        val accountRepo = FakeAccountRepository(initialUser = user)
        val pumpRepo = FakePumpWorkspaceRepository()
        val deferred = CompletableDeferred<Result<PumpRegistrationOutcome>>()
        pumpRepo.pendingRegisterDeferred = deferred

        val vm = PumpWorkspaceViewModel(accountRepo, pumpRepo, connectivity)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }
        advanceUntilIdle()

        assertEquals(OnboardingStep.ROLE_SELECTION, vm.uiState.value.onboardingStep)
        assertNull(vm.uiState.value.linkedPump)

        vm.selectOwnerRole()
        advanceUntilIdle()
        assertEquals(OnboardingStep.OWNER_REGISTRATION, vm.uiState.value.onboardingStep)

        // Rapid double click triggers only ONE Firestore registration call
        vm.registerPetrolPump("Apex Highway Fuels", "NH-48", "9876543210")
        vm.registerPetrolPump("Apex Highway Fuels", "NH-48", "9876543210")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isRegistering)
        assertEquals(1, pumpRepo.registerCallCount)

        val registeredPump =
          PetrolPump(
            id = "PUMP-9A7K2M4X",
            pumpId = "PUMP-9A7K2M4X",
            pumpName = "Apex Highway Fuels",
            address = "NH-48",
            contactNumber = "9876543210",
            ownerUid = "owner_1",
            status = "ACTIVE",
          )
        deferred.complete(Result.success(PumpRegistrationOutcome(registeredPump, createdNew = true)))
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isRegistering)
        assertEquals("PUMP-9A7K2M4X", vm.uiState.value.justRegisteredPump?.pumpId)
        assertEquals(OnboardingStep.REGISTRATION_SUCCESS, vm.uiState.value.onboardingStep)
        assertEquals(PumpRole.OWNER, vm.uiState.value.memberRole)

        vm.continueToDashboardAfterRegistration()
        advanceUntilIdle()
        assertNull(vm.uiState.value.justRegisteredPump)
        assertEquals(OnboardingStep.NONE, vm.uiState.value.onboardingStep)
        assertEquals("PUMP-9A7K2M4X", vm.uiState.value.linkedPump?.pumpId)
      } finally {
        Dispatchers.resetMain()
      }
    }

  @Test
  fun `Case B, C, D & E - Existing owner opens workspace, worker cannot create pump, offline fails safely, and sign-out clears state`() =
    runTest {
      val dispatcher = StandardTestDispatcher(testScheduler)
      Dispatchers.setMain(dispatcher)
      try {
        val connectivity = FakeConnectivityObserver(initialOnline = true)
        val existingPump =
          PetrolPump(
            id = "PUMP-EXIST12",
            pumpId = "PUMP-EXIST12",
            pumpName = "Star Fuel Station",
            ownerUid = "owner_existing",
            status = "ACTIVE",
          )
        val existingUser = AccountUser("owner_existing", "Existing Owner", "existing@pump.in", null)
        val accountRepo = FakeAccountRepository(initialUser = existingUser)
        val pumpRepo = FakePumpWorkspaceRepository()
        pumpRepo.nextCheckResult =
          Result.success(PumpWorkspaceLookup.Linked(existingPump, PumpRole.OWNER))

        val vm = PumpWorkspaceViewModel(accountRepo, pumpRepo, connectivity)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }
        advanceUntilIdle()

        // Case B: Existing owner opens directly into workspace with zero onboarding
        assertEquals("PUMP-EXIST12", vm.uiState.value.linkedPump?.pumpId)
        assertEquals(PumpRole.OWNER, vm.uiState.value.memberRole)
        assertEquals(OnboardingStep.NONE, vm.uiState.value.onboardingStep)
        assertNull(vm.uiState.value.justRegisteredPump)

        // Case D: Owner updates pump details successfully
        vm.updatePumpDetails("Star Fuel Station Revised", "Ring Road", "9998887776")
        advanceUntilIdle()
        assertEquals(1, pumpRepo.updateCallCount)
        assertEquals("Star Fuel Station Revised", vm.uiState.value.linkedPump?.pumpName)

        // Sign out clears everything and clears cache
        vm.onUserSignedOut()
        accountRepo.authFlow.value = null
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isSignedIn)
        assertNull(vm.uiState.value.linkedPump)
        assertTrue(pumpRepo.clearedUids.contains("owner_existing"))

        // Case E: Offline check for unlinked user shows offline error cleanly without creating anything
        connectivity.mutableOnline.value = false
        pumpRepo.nextCheckResult = Result.failure(FirebaseNetworkException("Offline"))
        val workerUser = AccountUser("worker_1", "Suresh Kumar", "worker@pump.in", null)
        accountRepo.authFlow.value = workerUser
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isWorkspaceCheckError)
        assertTrue(vm.uiState.value.isOfflineError)

        // Reconnect and check returns Unlinked -> Case C Worker onboarding
        pumpRepo.nextCheckResult = Result.success(PumpWorkspaceLookup.Unlinked)
        connectivity.mutableOnline.value = true
        advanceUntilIdle()
        assertEquals(OnboardingStep.ROLE_SELECTION, vm.uiState.value.onboardingStep)

        vm.selectWorkerRole()
        advanceUntilIdle()
        assertEquals(OnboardingStep.WORKER_NOT_LINKED, vm.uiState.value.onboardingStep)

        // Offline blocks registration even if registerPetrolPump is invoked directly
        val ownerUnlinked = AccountUser("owner_offline", "Off User", "off@pump.in", null)
        accountRepo.authFlow.value = ownerUnlinked
        advanceUntilIdle()
        connectivity.mutableOnline.value = false
        advanceUntilIdle()
        vm.registerPetrolPump("Offline Attempt Station", null, null)
        advanceUntilIdle()
        assertEquals(0, pumpRepo.registerCallCount)
        assertTrue(vm.uiState.value.isOfflineError)
      } finally {
        Dispatchers.resetMain()
      }
    }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `GoogleSignInScreen and Onboarding, Registration, Worker, Success screens render and enforce validation in Light & Dark themes`() {
    var mode by mutableStateOf(ThemeMode.DARK)
    var activeScreen by mutableStateOf("signin")
    var offlineClicked = 0
    var ownerRoleClicked = 0
    var workerRoleClicked = 0
    var submittedPumpName = ""
    var copiedPumpId = ""
    var continueDashboardClicked = 0

    val samplePump =
      PetrolPump(
        id = "PUMP-7K9A2M4X",
        pumpId = "PUMP-7K9A2M4X",
        pumpName = "Highway Star Fuel",
        address = "NH-48 Bypass",
        contactNumber = "9876543210",
        ownerUid = "owner_1",
        status = "ACTIVE",
        createdAt = Timestamp(Date(1_764_000_000_000L)),
      )

    var workspaceState by mutableStateOf(
      PumpWorkspaceUiState(
        isFirebaseAvailable = true,
        isSignedIn = true,
        isOnline = true,
        userId = "owner_1",
        userName = "Rajesh Patel",
        userEmail = "rajesh@pump.in",
        onboardingStep = OnboardingStep.ROLE_SELECTION,
      )
    )

    composeTestRule.setContent {
      FuelDeskTheme(themeMode = mode) {
        when (activeScreen) {
          "signin" ->
            GoogleSignInScreen(
              accountUiState = AccountUiState(isFirebaseAvailable = true, isSignedIn = false, isOnline = true),
              onGoogleSignIn = {},
              onContinueOfflineMode = { offlineClicked++ },
              onDismissError = {},
            )
          "onboarding" ->
            PumpOnboardingScreen(
              uiState = workspaceState,
              onSelectOwnerRole = { ownerRoleClicked++ },
              onSelectWorkerRole = { workerRoleClicked++ },
              onSignOut = {},
            )
          "register" ->
            PumpRegistrationScreen(
              uiState = workspaceState,
              onRegisterPump = { name, _, _ -> submittedPumpName = name },
              onBackToRoleSelection = {},
              onDismissError = {},
            )
          "worker" ->
            WorkerNotLinkedScreen(
              uiState = workspaceState,
              onRefreshCheck = {},
              onBackToRoleSelection = {},
              onSignOut = {},
            )
          "success" ->
            PumpRegistrationSuccessScreen(
              pump = samplePump,
              ownerName = "Rajesh Patel",
              ownerEmail = "rajesh@pump.in",
              onCopyPumpId = { copiedPumpId = it },
              onContinueToDashboard = { continueDashboardClicked++ },
            )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("launch_google_sign_in_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("google_sign_in_list").performScrollToNode(hasTestTag("continue_offline_mode_button"))
    composeTestRule.onNodeWithTag("continue_offline_mode_button").performClick()
    assertEquals(1, offlineClicked)

    // Onboarding role cards
    composeTestRule.runOnUiThread { activeScreen = "onboarding" }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("role_owner_card").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("role_worker_card").assertIsDisplayed().performClick()
    assertEquals(1, ownerRoleClicked)
    assertEquals(1, workerRoleClicked)

    // Owner Registration: no manual ID input, required Pump Name validation, submit disables when registering
    composeTestRule.runOnUiThread { activeScreen = "register" }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Enter Petrol Pump ID").assertDoesNotExist()
    composeTestRule.onNodeWithTag("pump_registration_list").performScrollToNode(hasTestTag("pump_reg_submit_button"))
    composeTestRule.onNodeWithTag("pump_reg_submit_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals("", submittedPumpName)
    composeTestRule.onNodeWithTag("pump_registration_list").performScrollToNode(hasTestTag("pump_reg_name_input"))
    composeTestRule.onNodeWithText("Please enter your petrol pump name.").assertIsDisplayed()

    composeTestRule.onNodeWithTag("pump_reg_name_input").performTextReplacement("Highway Star Fuel")
    composeTestRule.onNodeWithTag("pump_registration_list").performScrollToNode(hasTestTag("pump_reg_submit_button"))
    composeTestRule.onNodeWithTag("pump_reg_submit_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Highway Star Fuel", submittedPumpName)

    composeTestRule.runOnUiThread {
      mode = ThemeMode.LIGHT
      workspaceState = workspaceState.copy(isRegistering = true, isOnline = false)
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Registering Petrol Pump...").assertIsDisplayed()
    composeTestRule.onNodeWithTag("pump_reg_offline_banner").assertIsDisplayed()

    // Worker Not Linked screen shows exact message and zero registration fields
    composeTestRule.runOnUiThread { activeScreen = "worker" }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("No Petrol Pump Linked Yet").assertIsDisplayed()
    composeTestRule
      .onNodeWithText(
        "Scan your Petrol Pump Owner's official QR code or enter your Petrol Pump ID below to request access."
      )
      .assertIsDisplayed()
    composeTestRule.onNodeWithTag("pump_reg_name_input").assertDoesNotExist()
    composeTestRule.onNodeWithTag("worker_signed_in_email").assertTextContains("rajesh@pump.in")

    // Registration Success screen shows Pump ID, Copy ID, View Details dialog, Continue to Dashboard
    composeTestRule.runOnUiThread { activeScreen = "success" }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("success_pump_name").assertTextContains("Highway Star Fuel")
    composeTestRule.onNodeWithTag("success_pump_id", useUnmergedTree = true).assertTextContains("PUMP-7K9A2M4X")
    composeTestRule.onNodeWithTag("copy_pump_id_button").performClick()
    assertEquals("PUMP-7K9A2M4X", copiedPumpId)

    composeTestRule.onNodeWithTag("pump_registration_success_list").performScrollToNode(hasTestTag("view_pump_details_button"))
    composeTestRule.onNodeWithTag("view_pump_details_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Petrol Pump Details").assertIsDisplayed()
    composeTestRule.onNodeWithText("Close").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("pump_registration_success_list").performScrollToNode(hasTestTag("continue_to_dashboard_button"))
    composeTestRule.onNodeWithTag("continue_to_dashboard_button").performClick()
    assertEquals(1, continueDashboardClicked)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `SettingsScreen shows Petrol Pump Workspace card, Copy ID, Owner-only Edit dialog, and hides Edit for Workers`() {
    val pump =
      PetrolPump(
        id = "PUMP-8M2X4K9P",
        pumpId = "PUMP-8M2X4K9P",
        pumpName = "Sunrise Petrol Station",
        address = "MG Road",
        contactNumber = "9123456789",
        ownerUid = "owner_1",
        status = "ACTIVE",
        createdAt = Timestamp(Date(1_764_000_000_000L)),
      )

    var pumpState by mutableStateOf(
      PumpWorkspaceUiState(
        isFirebaseAvailable = true,
        isSignedIn = true,
        isOnline = true,
        userId = "owner_1",
        userName = "Owner One",
        userEmail = "owner@pump.in",
        linkedPump = pump,
        memberRole = PumpRole.OWNER,
      )
    )
    var copiedId = ""
    var updatedName = ""

    composeTestRule.setContent {
      FuelDeskTheme(themeMode = ThemeMode.DARK) {
        SettingsScreen(
          settings = AppSettingsEntity(stationName = "Sunrise Petrol Station", themeMode = ThemeMode.DARK),
          onSaveSettings = { _, _ -> },
          onGenerateBackupJson = { "{}" },
          onRestoreBackupJson = {},
          onResetAllData = {},
          onNotify = {},
          onNavigateBack = {},
          accountUiState =
            AccountUiState(
              isFirebaseAvailable = true,
              isSignedIn = true,
              isOnline = true,
              userId = pumpState.userId,
              displayName = pumpState.userName,
              email = pumpState.userEmail,
              profileSynced = true,
            ),
          pumpUiState = pumpState,
          onCopyPumpId = { copiedId = it },
          onUpdatePumpDetails = { name, _, _ -> updatedName = name },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("petrol_pump_workspace_card"))
    composeTestRule.onNodeWithTag("settings_pump_name").assertTextContains("Sunrise Petrol Station")
    composeTestRule.onNodeWithTag("settings_pump_id").assertTextContains("PUMP-8M2X4K9P")
    composeTestRule.onNodeWithTag("settings_pump_role_badge").assertTextContains("OWNER")

    composeTestRule.onNodeWithTag("settings_copy_pump_id_button").performClick()
    assertEquals("PUMP-8M2X4K9P", copiedId)

    // Owner can edit details
    composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_edit_pump_button"))
    composeTestRule.onNodeWithTag("settings_edit_pump_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("edit_pump_details_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("edit_pump_name_input").performTextReplacement("Sunrise Fuels Updated")
    composeTestRule.onNodeWithTag("edit_pump_save_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Sunrise Fuels Updated", updatedName)

    // Switch to Worker role -> Edit Pump Details button must NOT be shown
    composeTestRule.runOnUiThread {
      pumpState =
        pumpState.copy(
          userId = "worker_2",
          userEmail = "worker@pump.in",
          memberRole = PumpRole.WORKER,
        )
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_pump_role_badge").assertTextContains("WORKER")
    composeTestRule.onNodeWithTag("settings_edit_pump_button").assertDoesNotExist()
  }
}
