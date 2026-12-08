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
import androidx.compose.ui.test.performTextReplacement
import com.example.data.model.AppSettingsEntity
import com.example.data.model.DashboardSummary
import com.example.data.model.FuelType
import com.example.data.model.MemberPermissions
import com.example.data.model.PaymentSummary
import com.example.data.model.PetrolPump
import com.example.data.model.PetrolPumpSanitizer
import com.example.data.model.PumpMember
import com.example.data.model.PumpRole
import com.example.data.model.TankSummary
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
import com.example.ui.screens.AccountManagementScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.viewmodel.OnboardingStep
import com.example.ui.viewmodel.PumpWorkspaceUiState
import com.example.ui.viewmodel.PumpWorkspaceViewModel
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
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
class Phase4MultiAccountRobolectricTest {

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

  private class FakeMultiAccountWorkspaceRepository : PumpWorkspaceRepository {
    var nextCheckResult: Result<PumpWorkspaceLookup> = Result.success(PumpWorkspaceLookup.Unlinked)
    val observedPumpFlow = MutableStateFlow<Result<PetrolPump?>>(Result.success(null))
    val observedCurrentMemberFlow = MutableStateFlow<Result<PumpMember?>>(Result.success(null))
    val observedMembersFlow = MutableStateFlow<Result<List<PumpMember>>>(Result.success(emptyList()))

    val updatedMembers = mutableListOf<Triple<String, PumpRole, String>>()
    val removedMemberUids = mutableListOf<String>()
    val unlinkedUids = mutableListOf<String>()

    override suspend fun checkUserWorkspace(
      user: AccountUser,
      isOnline: Boolean,
    ): Result<PumpWorkspaceLookup> = nextCheckResult

    override fun observePump(pumpId: String, uid: String): Flow<Result<PetrolPump?>> =
      observedPumpFlow

    override fun observeCurrentMember(pumpId: String, uid: String): Flow<Result<PumpMember?>> =
      observedCurrentMemberFlow

    override fun observePumpMembers(pumpId: String, uid: String): Flow<Result<List<PumpMember>>> =
      observedMembersFlow

    override suspend fun registerPetrolPump(
      user: AccountUser,
      pumpName: String,
      address: String?,
      contactNumber: String?,
    ): Result<PumpRegistrationOutcome> =
      Result.failure(UnsupportedOperationException("Not used in Phase 4 test"))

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
    ): Result<Unit> {
      updatedMembers += Triple(targetUid, newRole, newStatus)
      return Result.success(Unit)
    }

    override suspend fun removeMember(pumpId: String, ownerUid: String, targetUid: String): Result<Unit> {
      removedMemberUids += targetUid
      return Result.success(Unit)
    }

    override suspend fun unlinkInactiveMembership(uid: String): Result<Unit> {
      unlinkedUids += uid
      return Result.success(Unit)
    }

    override fun clearLocalCache(uid: String) {}
  }

  private fun samplePump(
    pumpId: String = "PUMP-7K92X4B8",
    pumpName: String = "Apex Highway Fuels",
    ownerUid: String = "owner_uid",
  ) =
    PetrolPump(
      id = pumpId,
      pumpId = pumpId,
      pumpName = pumpName,
      address = "NH-48 Sector 14",
      contactNumber = "+91 9876543210",
      ownerUid = ownerUid,
      status = "ACTIVE",
      createdAt = Timestamp(Date(1_764_000_000_000L)),
    )

  private fun sampleDashboardSummary(themeMode: ThemeMode = ThemeMode.LIGHT): DashboardSummary =
    DashboardSummary(
      settings = AppSettingsEntity(stationName = "Apex Highway Fuels", themeMode = themeMode),
      petrolTank =
        TankSummary(
          fuelType = FuelType.PETROL,
          capacityLitres = 20000.0,
          baseOpeningStockLitres = 5000.0,
          currentStockLitres = 8200.0,
          lowStockLimitLitres = 1500.0,
          defaultPricePerLitre = 104.5,
        ),
      dieselTank =
        TankSummary(
          fuelType = FuelType.DIESEL,
          capacityLitres = 20000.0,
          baseOpeningStockLitres = 5000.0,
          currentStockLitres = 400.0, // low stock triggers alert banner
          lowStockLimitLitres = 1500.0,
          defaultPricePerLitre = 92.1,
        ),
      todayPetrolSalesAmount = 42000.0,
      todayPetrolLitresSold = 401.9,
      todayDieselSalesAmount = 28000.0,
      todayDieselLitresSold = 304.0,
      todayTotalSalesAmount = 70000.0,
      todayTotalLitresSold = 705.9,
      todayExpensesAmount = 1200.0,
      todayCashSalesAmount = 32000.0,
      todayCashExpensesAmount = 1000.0,
      todayCashBalance = 31000.0,
      todayPaymentSummary =
        PaymentSummary(
          cashAmount = 32000.0,
          upiAmount = 20000.0,
          cardAmount = 8000.0,
          creditAmount = 10000.0,
        ),
      lowStockAlerts =
        listOf(
          TankSummary(
            fuelType = FuelType.DIESEL,
            capacityLitres = 20000.0,
            currentStockLitres = 400.0,
            lowStockLimitLitres = 1500.0,
            defaultPricePerLitre = 92.1,
          )
        ),
      recentSales = emptyList(),
    )

  @Test
  fun `PumpIdGenerator and PetrolPumpSanitizer generate QR tokens and unlink payloads safely`() {
    val tokens = (1..100).map { PumpIdGenerator.generateInvitationToken() }
    assertEquals(100, tokens.toSet().size)
    tokens.forEach { assertTrue(it.length == 36) }

    val unlinkPayload = PetrolPumpSanitizer.buildUnlinkInactivePumpPayload()
    assertEquals(emptyMap<String, Any>(), unlinkPayload["pumpMemberships"])
    assertTrue(unlinkPayload.containsKey("primaryPumpId"))
    assertTrue(unlinkPayload.containsKey("primaryRole"))
    assertTrue(unlinkPayload["lastLoginAt"] is FieldValue)
  }

  @Test
  fun `ViewModel handles live member deactivation while online`() =
    runTest {
      val dispatcher = StandardTestDispatcher(testScheduler)
      Dispatchers.setMain(dispatcher)
      try {
        val connectivity = FakeConnectivityObserver(initialOnline = true)
        val workerUser =
          AccountUser("worker_uid", "Raju Kumar", "worker@pump.in", null, isEmailVerified = true)
        val accountRepo = FakeAccountRepository(initialUser = workerUser)
        val pumpRepo = FakeMultiAccountWorkspaceRepository()

        val customWorkerPerms =
          MemberPermissions(
            canRecordSales = true,
            canManageStock = false,
            canManageExpenses = true,
            canManageCredit = true,
            canViewReports = false,
            canViewProfit = false,
            canManageEmployees = false,
            canManageSettings = false,
          )
        val pump = samplePump()
        val activeMember =
          PumpMember(
            id = "worker_uid",
            uid = "worker_uid",
            pumpId = pump.pumpId,
            name = "Raju Kumar",
            email = "worker@pump.in",
            emailLower = "worker@pump.in",
            role = PumpRole.WORKER.firestoreValue,
            status = "ACTIVE",
            permissions = customWorkerPerms,
          )
        pumpRepo.nextCheckResult =
          Result.success(
            PumpWorkspaceLookup.Linked(
              pump = pump,
              role = PumpRole.WORKER,
              member = activeMember,
              permissions = customWorkerPerms,
            )
          )
        pumpRepo.observedPumpFlow.value = Result.success(pump)
        pumpRepo.observedCurrentMemberFlow.value = Result.success(activeMember)

        val vm = PumpWorkspaceViewModel(accountRepo, pumpRepo, connectivity)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }
        advanceUntilIdle()

        assertEquals(pump.pumpId, vm.uiState.value.linkedPump?.pumpId)
        assertEquals(PumpRole.WORKER, vm.uiState.value.memberRole)
        assertEquals(customWorkerPerms, vm.uiState.value.effectivePermissions)
        assertEquals(OnboardingStep.NONE, vm.uiState.value.onboardingStep)

        // Live deactivation while online unlinks user from workspace safely
        pumpRepo.observedCurrentMemberFlow.value =
          Result.success(activeMember.copy(status = "INACTIVE"))
        advanceUntilIdle()

        assertTrue(pumpRepo.unlinkedUids.contains("worker_uid"))
        assertNull(vm.uiState.value.linkedPump)
        assertEquals(OnboardingStep.ROLE_SELECTION, vm.uiState.value.onboardingStep)
      } finally {
        Dispatchers.resetMain()
      }
    }

  @Test
  fun `Owner ViewModel actions promote member and remove member`() =
    runTest {
      val dispatcher = StandardTestDispatcher(testScheduler)
      Dispatchers.setMain(dispatcher)
      try {
        val connectivity = FakeConnectivityObserver(initialOnline = true)
        val ownerUser = AccountUser("owner_uid", "Rajesh Sharma", "owner@pump.in", null)
        val accountRepo = FakeAccountRepository(initialUser = ownerUser)
        val pumpRepo = FakeMultiAccountWorkspaceRepository()
        val pump = samplePump()
        val ownerMember =
          PumpMember(
            id = "owner_uid",
            uid = "owner_uid",
            pumpId = pump.pumpId,
            name = "Rajesh Sharma",
            email = "owner@pump.in",
            emailLower = "owner@pump.in",
            role = PumpRole.OWNER.firestoreValue,
            status = "ACTIVE",
            permissions = MemberPermissions.allEnabled(),
          )
        pumpRepo.nextCheckResult =
          Result.success(
            PumpWorkspaceLookup.Linked(
              pump = pump,
              role = PumpRole.OWNER,
              member = ownerMember,
              permissions = MemberPermissions.allEnabled(),
            )
          )
        pumpRepo.observedPumpFlow.value = Result.success(pump)
        pumpRepo.observedCurrentMemberFlow.value = Result.success(ownerMember)
        pumpRepo.observedMembersFlow.value = Result.success(listOf(ownerMember))

        val vm = PumpWorkspaceViewModel(accountRepo, pumpRepo, connectivity)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isOwner)
        assertEquals(MemberPermissions.allEnabled(), vm.uiState.value.effectivePermissions)

        vm.updateMemberAccess("worker_2", PumpRole.MANAGER, MemberPermissions.managerDefaults(), "ACTIVE")
        vm.removeMember("worker_3")
        advanceUntilIdle()

        assertEquals(listOf(Triple("worker_2", PumpRole.MANAGER, "ACTIVE")), pumpRepo.updatedMembers)
        assertEquals(listOf("worker_3"), pumpRepo.removedMemberUids)
      } finally {
        Dispatchers.resetMain()
      }
    }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `AccountManagementScreen supports Owner team management & QR Share and enforces read-only mode for Workers`() {
    val pump = samplePump()
    val ownerMember =
      PumpMember(
        id = "owner_uid",
        uid = "owner_uid",
        pumpId = pump.pumpId,
        name = "Rajesh Sharma",
        email = "owner@pump.in",
        emailLower = "owner@pump.in",
        role = PumpRole.OWNER.firestoreValue,
        status = "ACTIVE",
        permissions = MemberPermissions.allEnabled(),
      )
    val workerMember =
      PumpMember(
        id = "worker_uid",
        uid = "worker_uid",
        pumpId = pump.pumpId,
        name = "Raju Kumar",
        email = "raju@pump.in",
        emailLower = "raju@pump.in",
        role = PumpRole.WORKER.firestoreValue,
        status = "ACTIVE",
        permissions = MemberPermissions.workerDefaults(),
      )

    var uiState by mutableStateOf(
      PumpWorkspaceUiState(
        isFirebaseAvailable = true,
        isSignedIn = true,
        isOnline = true,
        userId = "owner_uid",
        userName = "Rajesh Sharma",
        userEmail = "owner@pump.in",
        linkedPump = pump,
        memberRole = PumpRole.OWNER,
        currentMember = ownerMember,
        effectivePermissions = MemberPermissions.allEnabled(),
        members = listOf(ownerMember, workerMember),
      )
    )

    var removedUid = ""

    composeTestRule.setContent {
      FuelDeskTheme(themeMode = ThemeMode.DARK) {
        AccountManagementScreen(
          uiState = uiState,
          onUpdateMemberAccess = { _, _, _, _ -> },
          onRemoveMember = { removedUid = it },
          onUpdatePumpDetails = { _, _, _ -> },
          onCopyPumpId = {},
          onDismissError = {},
          onNavigateBack = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("acct_pump_name").assertTextContains("Apex Highway Fuels")
    composeTestRule.onNodeWithTag("acct_pump_id").assertTextContains("PUMP-7K92X4B8")
    composeTestRule.onNodeWithTag("acct_total_members_count").assertTextContains("2")
    composeTestRule.onNodeWithTag("acct_active_members_count").assertTextContains("2")
    composeTestRule.onNodeWithTag("acct_share_qr_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("acct_invite_member_button").assertDoesNotExist()

    // Remove non-owner member via confirmation dialog
    composeTestRule
      .onNodeWithTag("account_management_list")
      .performScrollToNode(hasTestTag("acct_remove_member_worker_uid"))
    composeTestRule.onNodeWithTag("acct_remove_member_worker_uid").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("confirm_delete_button").performClick()
    assertEquals("worker_uid", removedUid)

    // Switch to Worker -> read-only banner appears and Owner management buttons disappear
    composeTestRule.runOnUiThread {
      uiState =
        uiState.copy(
          userId = "worker_uid",
          userName = "Raju Kumar",
          userEmail = "raju@pump.in",
          memberRole = PumpRole.WORKER,
          currentMember = workerMember,
          effectivePermissions = MemberPermissions.workerDefaults(),
        )
    }
    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("account_management_list")
      .performScrollToNode(hasTestTag("acct_readonly_banner"))
    composeTestRule.onNodeWithTag("acct_readonly_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("acct_share_qr_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("acct_edit_member_worker_uid").assertDoesNotExist()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `DashboardScreen and MoreScreen enforce granular MemberPermissions while keeping Offline Mode unrestricted`() {
    val workerPermissions =
      MemberPermissions(
        canRecordSales = true,
        canManageStock = false,
        canManageExpenses = true,
        canManageCredit = false,
        canViewReports = false,
        canViewProfit = false,
        canManageEmployees = false,
        canManageSettings = false,
      )
    var currentPerms by mutableStateOf(workerPermissions)
    var currentRole by mutableStateOf<PumpRole?>(PumpRole.WORKER)
    var workspaceLinked by mutableStateOf(true)
    var showMoreScreen by mutableStateOf(true)

    composeTestRule.setContent {
      FuelDeskTheme(themeMode = ThemeMode.LIGHT) {
        if (showMoreScreen) {
          MoreScreen(
            settings = AppSettingsEntity(stationName = "Apex Highway Fuels"),
            activeEmployeeCount = 4,
            totalEmployeeCount = 5,
            savedClosingsCount = 2,
            onOpenDailyClosing = {},
            onOpenReports = {},
            onOpenProfitCalculator = {},
            onOpenEmployees = {},
            onOpenTankConfig = {},
            onOpenSettings = {},
            onOpenCreditManagement = {},
            effectivePermissions = currentPerms,
            memberRole = currentRole,
            isWorkspaceLinked = workspaceLinked,
            memberCount = 6,
            onOpenAccountManagement = {},
          )
        } else {
          DashboardScreen(
            summary = sampleDashboardSummary(ThemeMode.LIGHT),
            onRecordSaleClick = {},
            onRecordDeliveryClick = {},
            onOpenStock = {},
            onOpenSales = {},
            onOpenExpenses = {},
            onOpenDailyClosing = {},
            onOpenReports = {},
            onOpenProfitCalculator = {},
            onOpenEmployees = {},
            onOpenSettings = {},
            onOpenCreditManagement = {},
            effectivePermissions = currentPerms,
            workspacePumpName = "Apex Highway Fuels",
            workspaceRole = currentRole,
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    // Worker sees Account Management + Settings, does NOT see Credit/Reports/Profit/Staff/Tank Config
    composeTestRule.onNodeWithTag("more_account_management").assertIsDisplayed()
    composeTestRule.onNodeWithTag("more_credit_management").assertDoesNotExist()
    composeTestRule.onNodeWithTag("more_daily_closing").assertDoesNotExist()
    composeTestRule.onNodeWithTag("more_reports").assertDoesNotExist()
    composeTestRule.onNodeWithTag("more_profit_calculator").assertDoesNotExist()
    composeTestRule.onNodeWithTag("more_employees").assertDoesNotExist()
    composeTestRule.onNodeWithTag("more_tank_config").assertDoesNotExist()
    composeTestRule.onNodeWithTag("more_list").performScrollToNode(hasTestTag("more_settings"))
    composeTestRule.onNodeWithTag("more_settings").assertIsDisplayed()

    // Dashboard for Worker with canManageStock=false hides Fuel Refill CTA, keeps Record Sale CTA
    composeTestRule.runOnUiThread { showMoreScreen = false }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("hero_record_sale_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("hero_refill_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("qa_credit").assertDoesNotExist()
    composeTestRule.onNodeWithTag("qa_reports").assertDoesNotExist()

    // Switch back to MoreScreen in Offline Local Mode (unlinked, allEnabled) -> 100% access restored
    composeTestRule.runOnUiThread {
      currentPerms = MemberPermissions.allEnabled()
      currentRole = null
      workspaceLinked = false
      showMoreScreen = true
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("more_account_management").assertDoesNotExist()
    composeTestRule.onNodeWithTag("more_credit_management").assertIsDisplayed()
    composeTestRule.onNodeWithTag("more_list").performScrollToNode(hasTestTag("more_tank_config"))
    composeTestRule.onNodeWithTag("more_tank_config").assertIsDisplayed()
  }
}
