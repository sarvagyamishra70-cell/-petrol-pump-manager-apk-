package com.example

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.OilBarrel
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.OilBarrel
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.AccessRequestStatus
import com.example.data.model.AppSettingsEntity
import com.example.data.model.DashboardSummary
import com.example.data.model.EmployeeStatus
import com.example.data.model.MemberPermissions
import com.example.data.model.PumpRole
import com.example.data.remote.GoogleAuthHelper
import com.example.data.remote.PumpSyncCoordinator
import com.example.data.remote.SyncStatusUiState
import com.example.data.repository.FuelDeskRepository
import com.example.trial.TrialConfig
import com.example.trial.TrialExpirationScreen
import com.example.trial.TrialExportDialog
import com.example.trial.TrialInformationSettingsCard
import com.example.trial.TrialManager
import com.example.trial.TrialOneDayWarningDialog
import com.example.trial.TrialSnapshot
import com.example.trial.TrialStatus
import com.example.ui.components.AddEditDeliverySheet
import com.example.ui.components.AddEditSaleSheet
import com.example.ui.components.LocalBottomBarScrollController
import com.example.ui.components.rememberBottomBarScrollController
import com.example.ui.screens.AccountManagementScreen
import com.example.ui.screens.CreditManagementScreen
import com.example.ui.screens.DailyClosingScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EmployeesScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.FirstTimeSetupScreen
import com.example.ui.screens.FuelDeskSplashScreen
import com.example.ui.screens.GoogleSignInScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.ProfitCalculatorScreen
import com.example.ui.screens.PumpOnboardingScreen
import com.example.ui.screens.PumpRegistrationScreen
import com.example.ui.screens.PumpRegistrationSuccessScreen
import com.example.ui.screens.PumpWorkspaceCheckingScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StockScreen
import com.example.ui.screens.TankConfigScreen
import com.example.ui.screens.WorkerNotLinkedScreen
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.viewmodel.AccountUiState
import com.example.ui.viewmodel.AccountViewModel
import com.example.ui.viewmodel.FuelDeskViewModel
import com.example.ui.viewmodel.OnboardingStep
import com.example.ui.viewmodel.PumpWorkspaceUiState
import com.example.ui.viewmodel.PumpWorkspaceViewModel
import com.example.util.WorkerPhotoUtils
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_SALES = "sales"
const val ROUTE_STOCK = "stock"
const val ROUTE_EXPENSES = "expenses"
const val ROUTE_MORE = "more"
const val ROUTE_REPORTS = "reports"
const val ROUTE_PROFIT_CALCULATOR = "profit_calculator"
const val ROUTE_DAILY_CLOSING = "daily_closing"
const val ROUTE_EMPLOYEES = "employees"
const val ROUTE_TANK_CONFIG = "tank_stock_config"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_CREDIT_MANAGEMENT = "credit_management"
const val ROUTE_ACCOUNT_MANAGEMENT = "account_management"

private data class TopLevelDestination(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val tag: String,
)

private val topLevelDestinations =
  listOf(
    TopLevelDestination(
      route = ROUTE_DASHBOARD,
      label = "Dashboard",
      selectedIcon = Icons.Filled.Dashboard,
      unselectedIcon = Icons.Outlined.Dashboard,
      tag = "nav_dashboard",
    ),
    TopLevelDestination(
      route = ROUTE_SALES,
      label = "Sales",
      selectedIcon = Icons.Filled.LocalGasStation,
      unselectedIcon = Icons.Outlined.LocalGasStation,
      tag = "nav_sales",
    ),
    TopLevelDestination(
      route = ROUTE_STOCK,
      label = "Stock",
      selectedIcon = Icons.Filled.OilBarrel,
      unselectedIcon = Icons.Outlined.OilBarrel,
      tag = "nav_stock",
    ),
    TopLevelDestination(
      route = ROUTE_EXPENSES,
      label = "Expenses",
      selectedIcon = Icons.AutoMirrored.Filled.ReceiptLong,
      unselectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong,
      tag = "nav_expenses",
    ),
    TopLevelDestination(
      route = ROUTE_MORE,
      label = "More",
      selectedIcon = Icons.Filled.GridView,
      unselectedIcon = Icons.Outlined.GridView,
      tag = "nav_more",
    ),
  )

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val app = application as FuelDeskApplication
    val trialManager = TrialManager.getInstance(applicationContext)
    if (savedInstanceState == null) {
      trialManager.onFreshAppLaunch()
    }
    setContent {
      val viewModel: FuelDeskViewModel =
        viewModel(
          factory =
            FuelDeskViewModel.Factory(
              repository = app.repository,
              syncCoordinator = app.pumpSyncCoordinator,
              usageTracker = app.firebaseUsageTracker,
              dataRetentionManager = app.dataRetentionManager,
              dao = app.database.fuelDeskDao(),
            )
        )
      val accountViewModel: AccountViewModel =
        viewModel(
          factory =
            AccountViewModel.Factory(
              accountRepository = app.accountRepository,
              connectivityObserver = app.connectivityObserver,
              auth = app.firebaseAuth,
            )
        )
      val pumpWorkspaceViewModel: PumpWorkspaceViewModel =
        viewModel(
          factory =
            PumpWorkspaceViewModel.Factory(
              accountRepository = app.accountRepository,
              pumpWorkspaceRepository = app.pumpWorkspaceRepository,
              connectivityObserver = app.connectivityObserver,
            )
        )
      FuelDeskAppRoot(
        viewModel = viewModel,
        accountViewModel = accountViewModel,
        pumpWorkspaceViewModel = pumpWorkspaceViewModel,
        firebaseAuth = app.firebaseAuth,
        repository = app.repository,
        trialManager = trialManager,
        syncCoordinator = app.pumpSyncCoordinator,
      )
    }
  }
}

@Composable
fun FuelDeskAppRoot(
  viewModel: FuelDeskViewModel,
  accountViewModel: AccountViewModel? = null,
  pumpWorkspaceViewModel: PumpWorkspaceViewModel? = null,
  firebaseAuth: FirebaseAuth? = null,
  repository: FuelDeskRepository = (LocalContext.current.applicationContext as FuelDeskApplication).repository,
  trialManager: TrialManager = TrialManager.getInstance(LocalContext.current),
  syncCoordinator: PumpSyncCoordinator? =
    (LocalContext.current.applicationContext as? FuelDeskApplication)?.pumpSyncCoordinator,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val dashboardSummary by viewModel.dashboardSummary.collectAsStateWithLifecycle()
  val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
  val trialSnapshot by trialManager.trialState.collectAsStateWithLifecycle()
  val credentialManager = remember(context) {
    runCatching { CredentialManager.create(context) }.getOrNull()
  }

  val accountUiState =
    if (accountViewModel != null) {
      accountViewModel.uiState.collectAsStateWithLifecycle().value
    } else {
      AccountUiState(isFirebaseAvailable = false)
    }
  val pumpUiState =
    if (pumpWorkspaceViewModel != null) {
      pumpWorkspaceViewModel.uiState.collectAsStateWithLifecycle().value
    } else {
      PumpWorkspaceUiState(isFirebaseAvailable = false, continuedOfflineMode = true)
    }

  DisposableEffect(lifecycleOwner, trialManager) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        trialManager.refresh()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(trialManager) {
    val intervalMs = if (TrialConfig.IS_TESTING_MODE) 1_000L else 15_000L
    while (true) {
      delay(intervalMs)
      trialManager.refresh()
    }
  }

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(viewModel) {
    viewModel.uiMessages.collect { msg -> snackbarHostState.showSnackbar(msg) }
  }

  LaunchedEffect(pumpUiState.statusMessage) {
    val msg = pumpUiState.statusMessage
    if (!msg.isNullOrBlank() && pumpWorkspaceViewModel != null) {
      snackbarHostState.showSnackbar(msg)
      pumpWorkspaceViewModel.clearStatusMessage()
    }
  }

  val isWorkspaceLinked =
    pumpUiState.isSignedIn && pumpUiState.linkedPump != null && !pumpUiState.continuedOfflineMode
  val linkedPump = pumpUiState.linkedPump

  LaunchedEffect(
    syncCoordinator,
    isWorkspaceLinked,
    linkedPump?.pumpId,
    linkedPump?.pumpName,
    pumpUiState.userId,
    pumpUiState.userName,
    pumpUiState.effectivePermissions,
    pumpUiState.isOnline,
  ) {
    val coordinator = syncCoordinator ?: return@LaunchedEffect
    if (isWorkspaceLinked && linkedPump != null && pumpUiState.userId.isNotBlank()) {
      coordinator.activateCloudWorkspace(
        pumpId = linkedPump.pumpId,
        pumpName = linkedPump.pumpName,
        uid = pumpUiState.userId,
        userName = pumpUiState.userName,
        permissions = pumpUiState.effectivePermissions,
        isOnline = pumpUiState.isOnline,
      )
    } else {
      coordinator.deactivateToOfflineLocal()
    }
  }

  LaunchedEffect(syncCoordinator, pumpUiState.isOnline) {
    syncCoordinator?.updateConnectivity(pumpUiState.isOnline)
  }

  var showQuickSaleSheet by remember { mutableStateOf(false) }
  var showQuickDeliverySheet by remember { mutableStateOf(false) }

  val readySummary = dashboardSummary
  val isAppReady = readySummary != null
  var showSlowInitIndicator by remember { mutableStateOf(false) }
  LaunchedEffect(isAppReady) {
    if (isAppReady) {
      showSlowInitIndicator = false
    } else {
      delay(120L)
      if (dashboardSummary == null) {
        showSlowInitIndicator = true
      }
    }
  }

  fun copyPumpId(pumpId: String) {
    copyTextToClipboard(context, label = "Petrol Pump ID", text = pumpId)
    viewModel.showMessage("Petrol Pump ID copied: $pumpId")
  }

  fun copyJoinLink(joinUri: String) {
    copyTextToClipboard(context, label = "Petrol Pump Join Link", text = joinUri)
    viewModel.showMessage("QR join link copied")
  }

  fun handleGoogleSignIn() {
    triggerGoogleSignIn(
      context = context,
      isOnline = accountUiState.isOnline,
      credentialManager = credentialManager,
      firebaseAuth = firebaseAuth,
      accountViewModel = accountViewModel,
      scope = scope,
      onSuccessMessage = { viewModel.showMessage(it) },
    )
  }

  fun handleSignOut() {
    syncCoordinator?.deactivateToOfflineLocal()
    pumpWorkspaceViewModel?.onUserSignedOut()
    accountViewModel?.signOut(credentialManager)
    viewModel.showMessage("Signed out")
  }

  FuelDeskTheme(themeMode = settings.themeMode) {
    val themeColors = FuelDeskTheme.colors
    val view = LocalView.current
    if (!view.isInEditMode) {
      SideEffect {
        val window = (view.context as? Activity)?.window
        window?.setBackgroundDrawable(ColorDrawable(themeColors.canvasTop.toArgb()))
      }
    }
    Box(modifier = Modifier.fillMaxSize().background(themeColors.canvasTop)) {
      if (trialSnapshot.status == TrialStatus.EXPIRED) {
        TrialExpirationScreen(
          snapshot = trialSnapshot,
          repository = repository,
          onDataPurged = { trialManager.purgeAllTrialAppData(repository) },
          onCloseApp = { (context as? Activity)?.finishAffinity() ?: (context as? Activity)?.finish() },
          onNotify = { viewModel.showMessage(it) },
        )
        SnackbarHost(
          hostState = snackbarHostState,
          modifier = Modifier.align(Alignment.BottomCenter),
        )
      } else if (readySummary != null) {
        val showAuthGate =
          pumpWorkspaceViewModel != null &&
            !pumpUiState.isSignedIn &&
            !pumpUiState.continuedOfflineMode
        val justRegistered = pumpUiState.justRegisteredPump
        val showRegistrationSuccess = pumpUiState.isSignedIn && justRegistered != null
        val showWorkspaceGate =
          pumpWorkspaceViewModel != null &&
            pumpUiState.isSignedIn &&
            pumpUiState.linkedPump == null &&
            !pumpUiState.continuedOfflineMode

        when {
          showAuthGate -> {
            GoogleSignInScreen(
              accountUiState = accountUiState,
              onGoogleSignIn = { handleGoogleSignIn() },
              onContinueOfflineMode = { pumpWorkspaceViewModel.continueInOfflineLocalMode() },
              onDismissError = { accountViewModel?.dismissError() },
            )
            SnackbarHost(
              hostState = snackbarHostState,
              modifier = Modifier.align(Alignment.BottomCenter),
            )
          }
          showRegistrationSuccess -> {
            PumpRegistrationSuccessScreen(
              pump = justRegistered,
              ownerName = pumpUiState.userName,
              ownerEmail = pumpUiState.userEmail,
              onCopyPumpId = { copyPumpId(it) },
              onContinueToDashboard = {
                pumpWorkspaceViewModel?.continueToDashboardAfterRegistration()
              },
            )
            SnackbarHost(
              hostState = snackbarHostState,
              modifier = Modifier.align(Alignment.BottomCenter),
            )
          }
          showWorkspaceGate -> {
            when (pumpUiState.onboardingStep) {
              OnboardingStep.ROLE_SELECTION -> {
                if (pumpUiState.isCheckingWorkspace || pumpUiState.isWorkspaceCheckError) {
                  PumpWorkspaceCheckingScreen(
                    uiState = pumpUiState,
                    onRetryCheck = { pumpWorkspaceViewModel.refreshWorkspaceCheck() },
                    onContinueOfflineMode = {
                      pumpWorkspaceViewModel.continueInOfflineLocalMode()
                    },
                    onSignOut = { handleSignOut() },
                  )
                } else {
                  PumpOnboardingScreen(
                    uiState = pumpUiState,
                    onSelectOwnerRole = { pumpWorkspaceViewModel.selectOwnerRole() },
                    onSelectWorkerRole = { pumpWorkspaceViewModel.selectWorkerRole() },
                    onSignOut = { handleSignOut() },
                  )
                }
              }
              OnboardingStep.OWNER_REGISTRATION -> {
                PumpRegistrationScreen(
                  uiState = pumpUiState,
                  onRegisterPump = { name, addr, contact ->
                    pumpWorkspaceViewModel.registerPetrolPump(name, addr, contact)
                  },
                  onBackToRoleSelection = { pumpWorkspaceViewModel.backToRoleSelection() },
                  onDismissError = { pumpWorkspaceViewModel.dismissError() },
                )
              }
              OnboardingStep.WORKER_NOT_LINKED -> {
                WorkerNotLinkedScreen(
                  uiState = pumpUiState,
                  onRefreshCheck = { pumpWorkspaceViewModel.refreshWorkspaceCheck() },
                  onBackToRoleSelection = { pumpWorkspaceViewModel.backToRoleSelection() },
                  onSignOut = { handleSignOut() },
                  onLookupJoinInput = { pumpWorkspaceViewModel.previewJoinInput(it) },
                  onClearJoinPreview = { pumpWorkspaceViewModel.clearJoinPreview() },
                  onSubmitJoinRequest = { note, onSubmitted ->
                    pumpWorkspaceViewModel.submitJoinRequest(note = note, onSubmitted = onSubmitted)
                  },
                  onCancelJoinRequest = { pumpWorkspaceViewModel.cancelJoinRequest(it) },
                  onNotify = { viewModel.showMessage(it) },
                )
              }
              OnboardingStep.NONE, OnboardingStep.REGISTRATION_SUCCESS -> {
                PumpWorkspaceCheckingScreen(
                  uiState = pumpUiState,
                  onRetryCheck = { pumpWorkspaceViewModel.refreshWorkspaceCheck() },
                  onContinueOfflineMode = {
                    pumpWorkspaceViewModel.continueInOfflineLocalMode()
                  },
                  onSignOut = { handleSignOut() },
                )
              }
            }
            SnackbarHost(
              hostState = snackbarHostState,
              modifier = Modifier.align(Alignment.BottomCenter),
            )
          }
          !readySummary.settings.setupCompleted &&
            (!isWorkspaceLinked || pumpUiState.effectivePermissions.canManageSettings) -> {
            FirstTimeSetupScreen(
              initialStationName = pumpUiState.linkedPump?.pumpName.orEmpty(),
              onCompleteSetup = {
                stationName,
                petrolOpening,
                dieselOpening,
                petrolCapacity,
                dieselCapacity,
                petrolLowLimit,
                dieselLowLimit ->
                viewModel.completeFirstTimeSetup(
                  stationName = stationName,
                  petrolOpeningStock = petrolOpening,
                  dieselOpeningStock = dieselOpening,
                  petrolCapacity = petrolCapacity,
                  dieselCapacity = dieselCapacity,
                  petrolLowLimit = petrolLowLimit,
                  dieselLowLimit = dieselLowLimit,
                )
              },
            )
          }
          else -> {
            FuelDeskMainContent(
              viewModel = viewModel,
              accountViewModel = accountViewModel,
              pumpWorkspaceViewModel = pumpWorkspaceViewModel,
              pumpUiState = pumpUiState,
              firebaseAuth = firebaseAuth,
              repository = repository,
              trialManager = trialManager,
              trialSnapshot = trialSnapshot,
              settings = settings,
              dashboardSummary = readySummary,
              syncStatus = syncStatus,
              snackbarHostState = snackbarHostState,
              showQuickSaleSheet = showQuickSaleSheet,
              onShowQuickSaleSheetChange = { showQuickSaleSheet = it },
              showQuickDeliverySheet = showQuickDeliverySheet,
              onShowQuickDeliverySheetChange = { showQuickDeliverySheet = it },
              onCopyPumpId = { copyPumpId(it) },
              onCopyJoinLink = { copyJoinLink(it) },
              onSignOut = { handleSignOut() },
            )
          }
        }
      }

      AnimatedVisibility(
        visible = !isAppReady && trialSnapshot.status != TrialStatus.EXPIRED,
        enter = EnterTransition.None,
        exit = fadeOut(animationSpec = tween(durationMillis = 320)),
      ) {
        FuelDeskSplashScreen(showLoadingIndicator = showSlowInitIndicator)
      }
    }
  }
}

@Composable
private fun FuelDeskMainContent(
  viewModel: FuelDeskViewModel,
  accountViewModel: AccountViewModel?,
  pumpWorkspaceViewModel: PumpWorkspaceViewModel?,
  pumpUiState: PumpWorkspaceUiState,
  firebaseAuth: FirebaseAuth?,
  repository: FuelDeskRepository,
  trialManager: TrialManager,
  trialSnapshot: TrialSnapshot,
  settings: AppSettingsEntity,
  dashboardSummary: DashboardSummary,
  syncStatus: SyncStatusUiState,
  snackbarHostState: SnackbarHostState,
  showQuickSaleSheet: Boolean,
  onShowQuickSaleSheetChange: (Boolean) -> Unit,
  showQuickDeliverySheet: Boolean,
  onShowQuickDeliverySheetChange: (Boolean) -> Unit,
  onCopyPumpId: (String) -> Unit,
  onCopyJoinLink: (String) -> Unit,
  onSignOut: () -> Unit,
) {
  var showTrialExportDialog by remember { mutableStateOf(false) }
  val context = androidx.compose.ui.platform.LocalContext.current
  val scope = rememberCoroutineScope()
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination
  val isWorkspaceLinked =
    pumpUiState.isSignedIn && pumpUiState.linkedPump != null && !pumpUiState.continuedOfflineMode
  val effectivePermissions =
    if (isWorkspaceLinked) pumpUiState.effectivePermissions else MemberPermissions.allEnabled()

  val visibleTopDestinations =
    remember(effectivePermissions) {
      topLevelDestinations.filter { dest ->
        when (dest.route) {
          ROUTE_SALES -> effectivePermissions.canRecordSales
          ROUTE_STOCK -> effectivePermissions.canManageStock
          ROUTE_EXPENSES -> effectivePermissions.canManageExpenses
          else -> true
        }
      }
    }

  val isTopLevel =
    visibleTopDestinations.any { dest ->
      currentDestination?.hierarchy?.any { it.route == dest.route } == true
    }

  fun navigateTopLevel(route: String) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  fun navigateIfAllowed(allowed: Boolean, route: String) {
    if (allowed) {
      navController.navigate(route)
    } else {
      viewModel.showMessage("You do not have permission for this section.")
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = maxWidth >= 600.dp
    val showBottomBarArea = isTopLevel && !useNavRail
    val bottomBarController = rememberBottomBarScrollController()

    SideEffect { bottomBarController.isActive = showBottomBarArea }

    LaunchedEffect(currentDestination?.route, showBottomBarArea) {
      bottomBarController.resetVisible()
    }

    val bottomBarProgress by
      animateFloatAsState(
        targetValue = if (showBottomBarArea && bottomBarController.isVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
        label = "bottom_bar_visibility",
      )

    val themeColors = FuelDeskTheme.colors

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = themeColors.canvasTop,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (showBottomBarArea) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .testTag("bottom_nav_container")
                .clipToBounds()
                .layout { measurable, constraints ->
                  val placeable = measurable.measure(constraints)
                  val visibleHeight =
                    (placeable.height * bottomBarProgress.coerceIn(0f, 1f)).roundToInt()
                  layout(placeable.width, visibleHeight) { placeable.placeRelative(0, 0) }
                }
          ) {
            Column(modifier = Modifier.fillMaxWidth().background(themeColors.navBarContainer)) {
              HorizontalDivider(thickness = 1.dp, color = themeColors.navBarBorder)
              NavigationBar(
                containerColor = themeColors.navBarContainer,
                tonalElevation = 0.dp,
              ) {
                val itemColors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = themeColors.navActiveText,
                    selectedTextColor = themeColors.navActiveText,
                    indicatorColor = themeColors.navIndicator,
                    unselectedIconColor = themeColors.navInactiveIcon,
                    unselectedTextColor = themeColors.navInactiveIcon,
                  )
                visibleTopDestinations.forEach { dest ->
                  val selected =
                    currentDestination?.hierarchy?.any { it.route == dest.route } == true
                  NavigationBarItem(
                    selected = selected,
                    onClick = { navigateTopLevel(dest.route) },
                    colors = itemColors,
                    icon = {
                      Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = dest.label,
                      )
                    },
                    label = {
                      Text(
                        text = dest.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                      )
                    },
                    modifier = Modifier.testTag(dest.tag),
                  )
                }
              }
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier =
          Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)
      ) {
        if (isTopLevel && useNavRail) {
          val railColors =
            NavigationRailItemDefaults.colors(
              selectedIconColor = themeColors.navActiveText,
              selectedTextColor = themeColors.navActiveText,
              indicatorColor = themeColors.navIndicator,
              unselectedIconColor = themeColors.navInactiveIcon,
              unselectedTextColor = themeColors.navInactiveIcon,
            )
          NavigationRail(
            containerColor = themeColors.navBarContainer,
            modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
          ) {
            visibleTopDestinations.forEach { dest ->
              val selected =
                currentDestination?.hierarchy?.any { it.route == dest.route } == true
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTopLevel(dest.route) },
                colors = railColors,
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = dest.label,
                  )
                },
                label = {
                  Text(
                    dest.label,
                    maxLines = 1,
                    softWrap = false,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  )
                },
                modifier = Modifier.testTag(dest.tag),
              )
            }
          }
        }

        CompositionLocalProvider(LocalBottomBarScrollController provides bottomBarController) {
          NavHost(
            navController = navController,
            startDestination = ROUTE_DASHBOARD,
            modifier =
              Modifier.weight(1f)
                .fillMaxHeight()
                .nestedScroll(bottomBarController.nestedScrollConnection),
          ) {
          composable(ROUTE_DASHBOARD) {
            DashboardScreen(
              summary = dashboardSummary,
              onRecordSaleClick = {
                if (effectivePermissions.canRecordSales) onShowQuickSaleSheetChange(true)
              },
              onRecordDeliveryClick = {
                if (effectivePermissions.canManageStock) onShowQuickDeliverySheetChange(true)
              },
              onOpenStock = {
                if (effectivePermissions.canManageStock) navigateTopLevel(ROUTE_STOCK)
              },
              onOpenSales = {
                if (effectivePermissions.canRecordSales) navigateTopLevel(ROUTE_SALES)
              },
              onOpenExpenses = {
                if (effectivePermissions.canManageExpenses) navigateTopLevel(ROUTE_EXPENSES)
              },
              onOpenDailyClosing = {
                navigateIfAllowed(effectivePermissions.canViewReports, ROUTE_DAILY_CLOSING)
              },
              onOpenReports = {
                navigateIfAllowed(effectivePermissions.canViewReports, ROUTE_REPORTS)
              },
              onOpenProfitCalculator = {
                navigateIfAllowed(effectivePermissions.canViewProfit, ROUTE_PROFIT_CALCULATOR)
              },
              onOpenEmployees = {
                navigateIfAllowed(effectivePermissions.canManageEmployees, ROUTE_EMPLOYEES)
              },
              onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
              onOpenCreditManagement = {
                navigateIfAllowed(effectivePermissions.canManageCredit, ROUTE_CREDIT_MANAGEMENT)
              },
              effectivePermissions = effectivePermissions,
              workspacePumpName = if (isWorkspaceLinked) pumpUiState.linkedPump?.pumpName else null,
              workspaceRole = if (isWorkspaceLinked) pumpUiState.memberRole else null,
              syncStatus = syncStatus,
              onRetrySync = { viewModel.retrySyncNow() },
              onImportLocalData = { viewModel.importLocalRecordsToPump() },
              onKeepLocalSeparate = { viewModel.keepLocalRecordsSeparate() },
            )
          }

          composable(ROUTE_SALES) {
            val sales by viewModel.sales.collectAsStateWithLifecycle()
            val tankSummaries by viewModel.tankSummaries.collectAsStateWithLifecycle()
            SalesScreen(
              sales = sales,
              tankSummaries = tankSummaries,
              currencySymbol = settings.currencySymbol,
              onSaveSale = { id, fuel, litres, amt, pay, ts, note ->
                viewModel.saveSale(id, fuel, litres, amt, pay, ts, note)
              },
              onDeleteSale = { viewModel.deleteSale(it) },
            )
          }

          composable(ROUTE_STOCK) {
            val tankSummaries by viewModel.tankSummaries.collectAsStateWithLifecycle()
            val deliveries by viewModel.deliveries.collectAsStateWithLifecycle()
            val adjustments by viewModel.stockAdjustments.collectAsStateWithLifecycle()
            StockScreen(
              tankSummaries = tankSummaries,
              deliveries = deliveries,
              adjustments = adjustments,
              currencySymbol = settings.currencySymbol,
              onSaveDelivery = { id, fuel, litres, amt, ts, note ->
                viewModel.saveDelivery(id, fuel, litres, amt, ts, note)
              },
              onDeleteDelivery = { viewModel.deleteDelivery(it) },
              onUpdateManualStock = { fuel, newStock, reason ->
                viewModel.updateManualStock(fuel, newStock, reason)
              },
            )
          }

          composable(ROUTE_EXPENSES) {
            val expenses by viewModel.expenses.collectAsStateWithLifecycle()
            ExpensesScreen(
              expenses = expenses,
              currencySymbol = settings.currencySymbol,
              onSaveExpense = { id, cat, amt, pay, date, desc ->
                viewModel.saveExpense(id, cat, amt, pay, date, desc)
              },
              onDeleteExpense = { viewModel.deleteExpense(it) },
            )
          }

          composable(ROUTE_MORE) {
            val employees by viewModel.employees.collectAsStateWithLifecycle()
            val closingsHistory by viewModel.dailyClosingsHistory.collectAsStateWithLifecycle()
            val creditSummary by viewModel.creditDashboardSummary.collectAsStateWithLifecycle()
            val activeEmployeeCount =
              remember(employees) { employees.count { it.status == EmployeeStatus.ACTIVE } }
            val pendingAccessRequestsCount =
              remember(pumpUiState.ownerAccessRequests) {
                pumpUiState.ownerAccessRequests.count {
                  it.resolvedStatus() == AccessRequestStatus.PENDING
                }
              }
            MoreScreen(
              settings = settings,
              activeEmployeeCount = activeEmployeeCount,
              totalEmployeeCount = employees.size,
              savedClosingsCount = closingsHistory.size,
              onOpenDailyClosing = {
                navigateIfAllowed(effectivePermissions.canViewReports, ROUTE_DAILY_CLOSING)
              },
              onOpenReports = {
                navigateIfAllowed(effectivePermissions.canViewReports, ROUTE_REPORTS)
              },
              onOpenProfitCalculator = {
                navigateIfAllowed(effectivePermissions.canViewProfit, ROUTE_PROFIT_CALCULATOR)
              },
              onOpenEmployees = {
                navigateIfAllowed(effectivePermissions.canManageEmployees, ROUTE_EMPLOYEES)
              },
              onOpenTankConfig = {
                navigateIfAllowed(effectivePermissions.canManageSettings, ROUTE_TANK_CONFIG)
              },
              onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
              pendingCreditCount = creditSummary.pendingCount + creditSummary.partiallyPaidCount,
              pendingCreditAmount = creditSummary.totalRemainingPending,
              onOpenCreditManagement = {
                navigateIfAllowed(effectivePermissions.canManageCredit, ROUTE_CREDIT_MANAGEMENT)
              },
              effectivePermissions = effectivePermissions,
              memberRole = if (isWorkspaceLinked) pumpUiState.memberRole else null,
              isWorkspaceLinked = isWorkspaceLinked,
              memberCount = pumpUiState.members.size.coerceAtLeast(if (isWorkspaceLinked) 1 else 0),
              pendingAccessRequestsCount = pendingAccessRequestsCount,
              onOpenAccountManagement =
                if (isWorkspaceLinked && pumpWorkspaceViewModel != null) {
                  { navController.navigate(ROUTE_ACCOUNT_MANAGEMENT) }
                } else {
                  null
                },
            )
          }

          composable(ROUTE_CREDIT_MANAGEMENT) {
            val creditSummary by viewModel.creditDashboardSummary.collectAsStateWithLifecycle()
            CreditManagementScreen(
              summary = creditSummary,
              settings = settings,
              onSaveCredit = { existing, name, phone, amount, dateMillis, desc ->
                viewModel.saveCreditRecord(
                  existingRecord = existing,
                  personName = name,
                  phoneNumber = phone,
                  creditAmount = amount,
                  creditDateMillis = dateMillis,
                  description = desc,
                )
              },
              onSaveCreditDetails = {
                existing,
                name,
                phone,
                amount,
                dateMillis,
                desc,
                customerKey,
                fuelType,
                quantityLitres,
                vehicleNumber,
                notes,
                ->
                viewModel.saveCreditRecord(
                  existingRecord = existing,
                  personName = name,
                  phoneNumber = phone,
                  creditAmount = amount,
                  creditDateMillis = dateMillis,
                  description = desc,
                  customerKey = customerKey,
                  fuelType = fuelType,
                  quantityLitres = quantityLitres,
                  vehicleNumber = vehicleNumber,
                  notes = notes,
                )
              },
              onDeleteCredit = { viewModel.deleteCreditRecord(it) },
              onRecordPayment = { creditId, amount, dateMillis, note ->
                viewModel.recordCreditPayment(
                  creditRecordId = creditId,
                  amountPaid = amount,
                  paymentDateMillis = dateMillis,
                  note = note,
                )
              },
              onDeletePayment = { viewModel.deleteCreditPayment(it) },
              onNotify = { viewModel.showMessage(it) },
              onNavigateBack = { navController.popBackStack() },
            )
          }

          composable(ROUTE_PROFIT_CALCULATOR) {
            val profitFilter by viewModel.profitFilter.collectAsStateWithLifecycle()
            val profitSummary by viewModel.profitSummary.collectAsStateWithLifecycle()
            ProfitCalculatorScreen(
              profitFilter = profitFilter,
              profitSummary = profitSummary,
              settings = settings,
              onSelectFilter = { viewModel.selectProfitFilter(it) },
              onSetCustomRange = { s, e -> viewModel.setCustomProfitRange(s, e) },
              onSaveMarginConfig = { dateMillis, pMargin, dMargin, note ->
                viewModel.saveMarginConfig(dateMillis, pMargin, dMargin, note)
              },
              onDeleteMarginConfig = { viewModel.deleteMarginConfig(it) },
              onSaveOtherIncome = { id, source, amt, dateMillis, note ->
                viewModel.saveOtherIncome(id, source, amt, dateMillis, note)
              },
              onDeleteOtherIncome = { viewModel.deleteOtherIncome(it) },
              onNotify = { viewModel.showMessage(it) },
              onNavigateBack = { navController.popBackStack() },
            )
          }

          composable(ROUTE_REPORTS) {
            val reportFilter by viewModel.reportFilter.collectAsStateWithLifecycle()
            val reportData by viewModel.reportData.collectAsStateWithLifecycle()
            ReportsScreen(
              reportFilter = reportFilter,
              reportData = reportData,
              settings = settings,
              onSelectPeriod = { viewModel.selectReportPeriod(it) },
              onSetDailyDate = { viewModel.setDailyReportDate(it) },
              onSetCustomRange = { s, e -> viewModel.setCustomReportRange(s, e) },
              onBuildCsv = { viewModel.buildReportCsv(it) },
              onBuildShareText = { viewModel.buildReportShareText(it) },
              onNotify = { viewModel.showMessage(it) },
              onNavigateBack = { navController.popBackStack() },
            )
          }

          composable(ROUTE_DAILY_CLOSING) {
            val dailyClosingSummary by viewModel.dailyClosingSummary.collectAsStateWithLifecycle()
            val closingsHistory by viewModel.dailyClosingsHistory.collectAsStateWithLifecycle()
            DailyClosingScreen(
              summary = dailyClosingSummary,
              history = closingsHistory,
              settings = settings,
              onShiftDate = { viewModel.shiftClosingDate(it) },
              onSelectDate = { viewModel.selectClosingDate(it) },
              onSaveClosing = { summary, note -> viewModel.saveDailyClosing(summary, note) },
              onBuildShareText = { viewModel.buildDailyClosingShareText(it) },
              onNotify = { viewModel.showMessage(it) },
              onNavigateBack = { navController.popBackStack() },
            )
          }

          composable(ROUTE_EMPLOYEES) {
            val employees by viewModel.employees.collectAsStateWithLifecycle()
            EmployeesScreen(
              employees = employees,
              currencySymbol = settings.currencySymbol,
              onSaveEmployee = { id, name, phone, role, salary, cycle, status, photoPath, joined ->
                viewModel.saveEmployee(
                  existingId = id,
                  name = name,
                  phone = phone,
                  role = role,
                  salaryAmount = salary,
                  salaryCycle = cycle,
                  status = status,
                  photoPath = photoPath,
                  joinedDateMillis = joined,
                )
              },
              onDeleteEmployee = { viewModel.deleteEmployee(it) },
              onNotify = { viewModel.showMessage(it) },
              onNavigateBack = { navController.popBackStack() },
            )
          }

          composable(ROUTE_TANK_CONFIG) {
            val tankSummaries by viewModel.tankSummaries.collectAsStateWithLifecycle()
            TankConfigScreen(
              tankSummaries = tankSummaries,
              currencySymbol = settings.currencySymbol,
              onSaveTankConfig = { pOpen, dOpen, pCap, dCap, pLow, dLow, pRate, dRate ->
                viewModel.saveTankConfiguration(
                  petrolOpeningStock = pOpen,
                  dieselOpeningStock = dOpen,
                  petrolCapacity = pCap,
                  dieselCapacity = dCap,
                  petrolLowLimit = pLow,
                  dieselLowLimit = dLow,
                  petrolPricePerLitre = pRate,
                  dieselPricePerLitre = dRate,
                )
              },
              onNotify = { viewModel.showMessage(it) },
              onNavigateBack = { navController.popBackStack() },
            )
          }

          composable(ROUTE_SETTINGS) {
            LaunchedEffect(Unit) {
              trialManager.refresh()
              viewModel.refreshDiagnostics()
            }
            val accountUiState =
              if (accountViewModel != null) {
                accountViewModel.uiState.collectAsStateWithLifecycle().value
              } else {
                com.example.ui.viewmodel.AccountUiState(isFirebaseAvailable = false)
              }
            val usageSummary by viewModel.usageSummary.collectAsStateWithLifecycle()
            val cleanupPreview by viewModel.cleanupPreview.collectAsStateWithLifecycle()
            val isRunningCleanup by viewModel.isRunningCleanup.collectAsStateWithLifecycle()
            val credentialManager = remember(context) {
              runCatching { CredentialManager.create(context) }.getOrNull()
            }
            SettingsScreen(
              settings = settings,
              onThemeSelected = { viewModel.updateThemeMode(it) },
              onSaveSettings = { name, theme ->
                viewModel.saveStationSettings(
                  stationName = name,
                  currencySymbol = "₹",
                  themeMode = theme,
                )
              },
              onGenerateBackupJson = { viewModel.generateBackupJson() },
              onRestoreBackupJson = { viewModel.restoreBackupJson(it) },
              onResetAllData = {
                scope.launch {
                  withContext(Dispatchers.IO) { WorkerPhotoUtils.clearAllWorkerPhotos(context) }
                  viewModel.resetAllData()
                }
              },
              onNotify = { viewModel.showMessage(it) },
              onNavigateBack = { navController.popBackStack() },
              accountUiState = accountUiState,
              onGoogleSignIn = {
                triggerGoogleSignIn(
                  context = context,
                  isOnline = accountUiState.isOnline,
                  credentialManager = credentialManager,
                  firebaseAuth = firebaseAuth,
                  accountViewModel = accountViewModel,
                  scope = scope,
                  onSuccessMessage = { msg -> viewModel.showMessage(msg) },
                )
              },
              onGoogleSignOut = onSignOut,
              onRetryProfileSync = { accountViewModel?.retryProfileSync() },
              onDismissAccountError = { accountViewModel?.dismissError() },
              pumpUiState = pumpUiState,
              onCopyPumpId = onCopyPumpId,
              onUpdatePumpDetails = { pumpName, address, contactNumber ->
                pumpWorkspaceViewModel?.updatePumpDetails(pumpName, address, contactNumber)
              },
              onOpenWorkspaceSetup =
                if (pumpWorkspaceViewModel != null) {
                  {
                    if (pumpUiState.isSignedIn) {
                      pumpWorkspaceViewModel.refreshWorkspaceCheck()
                    } else {
                      pumpWorkspaceViewModel.exitOfflineModeToSignIn()
                    }
                  }
                } else {
                  null
                },
              onOpenAccountManagement =
                if (isWorkspaceLinked && pumpWorkspaceViewModel != null) {
                  { navController.navigate(ROUTE_ACCOUNT_MANAGEMENT) }
                } else {
                  null
                },
              canManageSettings = effectivePermissions.canManageSettings,
              trialInfoContent = { TrialInformationSettingsCard(snapshot = trialSnapshot) },
              syncStatus = syncStatus,
              onRetrySync = { viewModel.retrySyncNow() },
              onImportLocalData = { viewModel.importLocalRecordsToPump() },
              onKeepLocalSeparate = { viewModel.keepLocalRecordsSeparate() },
              usageSummary = usageSummary,
              cleanupPreview = cleanupPreview,
              isRunningCleanup = isRunningCleanup,
              onRefreshDiagnostics = { viewModel.refreshDiagnostics() },
              onResetUsageCounters = { viewModel.resetUsageCounters() },
              onRequestCleanupPreview = { isOwner, isOnline ->
                viewModel.loadCleanupPreview(isOwner = isOwner, isOnline = isOnline)
              },
              onConfirmCleanup = { ownerUid, isOwner, isOnline, includeCloud ->
                viewModel.executeConfirmedCleanup(
                  ownerUid = ownerUid,
                  isOwner = isOwner,
                  isOnline = isOnline,
                  includeCloudPurge = includeCloud,
                )
              },
              onDismissCleanupPreview = { viewModel.dismissCleanupPreview() },
              onGenerateQrCode = { role, perms, expiry ->
                pumpWorkspaceViewModel?.generateQrCode(role, perms, expiry)
              },
              onRegenerateQrCode = { role, perms, expiry ->
                pumpWorkspaceViewModel?.regenerateQrCode(role, perms, expiry)
              },
              onRevokeQrCode = { qrId -> pumpWorkspaceViewModel?.revokeQrCode(qrId) },
              onCopyJoinLink = onCopyJoinLink,
              onLookupJoinInput = { pumpWorkspaceViewModel?.previewJoinInput(it) },
              onClearJoinPreview = { pumpWorkspaceViewModel?.clearJoinPreview() },
              onSubmitJoinRequest = { note, onSubmitted ->
                pumpWorkspaceViewModel?.submitJoinRequest(note = note, onSubmitted = onSubmitted)
              },
              onSwitchActivePump = { targetPumpId, onSwitched ->
                pumpWorkspaceViewModel?.switchActivePump(targetPumpId, onSwitched)
              },
            )
          }

          composable(ROUTE_ACCOUNT_MANAGEMENT) {
            AccountManagementScreen(
              uiState = pumpUiState,
              onUpdateMemberAccess = { targetUid, role, perms, status ->
                pumpWorkspaceViewModel?.updateMemberAccess(targetUid, role, perms, status)
              },
              onRemoveMember = { targetUid -> pumpWorkspaceViewModel?.removeMember(targetUid) },
              onUpdatePumpDetails = { name, addr, contact ->
                pumpWorkspaceViewModel?.updatePumpDetails(name, addr, contact)
              },
              onCopyPumpId = onCopyPumpId,
              onDismissError = { pumpWorkspaceViewModel?.dismissError() },
              onNavigateBack = { navController.popBackStack() },
              syncStatus = syncStatus,
              onRetrySync = { viewModel.retrySyncNow() },
              onGenerateQrCode = { role, perms, expiry ->
                pumpWorkspaceViewModel?.generateQrCode(role, perms, expiry)
              },
              onRegenerateQrCode = { role, perms, expiry ->
                pumpWorkspaceViewModel?.regenerateQrCode(role, perms, expiry)
              },
              onRevokeQrCode = { qrId -> pumpWorkspaceViewModel?.revokeQrCode(qrId) },
              onApproveAccessRequest = { req, role, perms ->
                pumpWorkspaceViewModel?.approveAccessRequest(req, role, perms)
              },
              onRejectAccessRequest = { reqId ->
                pumpWorkspaceViewModel?.rejectAccessRequest(reqId)
              },
              onLookupJoinInput = { pumpWorkspaceViewModel?.previewJoinInput(it) },
              onClearJoinPreview = { pumpWorkspaceViewModel?.clearJoinPreview() },
              onSubmitJoinRequest = { note, onSubmitted ->
                pumpWorkspaceViewModel?.submitJoinRequest(note = note, onSubmitted = onSubmitted)
              },
              onSwitchActivePump = { targetPumpId, onSwitched ->
                pumpWorkspaceViewModel?.switchActivePump(targetPumpId, onSwitched)
              },
              onCopyJoinLink = onCopyJoinLink,
              onNotify = { viewModel.showMessage(it) },
            )
          }
        }
        }
      }
    }

    if (showQuickSaleSheet && effectivePermissions.canRecordSales) {
      val tankSummaries by viewModel.tankSummaries.collectAsStateWithLifecycle()
      AddEditSaleSheet(
        existingSale = null,
        tankSummaries = tankSummaries,
        currencySymbol = settings.currencySymbol,
        onSave = { fuel, litres, amount, payment, ts, note ->
          viewModel.saveSale(null, fuel, litres, amount, payment, ts, note)
        },
        onDismiss = { onShowQuickSaleSheetChange(false) },
      )
    }

    if (showQuickDeliverySheet && effectivePermissions.canManageStock) {
      AddEditDeliverySheet(
        existingDelivery = null,
        currencySymbol = settings.currencySymbol,
        onSave = { fuel, litres, purchase, ts, note ->
          viewModel.saveDelivery(null, fuel, litres, purchase, ts, note)
        },
        onDismiss = { onShowQuickDeliverySheetChange(false) },
      )
    }

    if (trialSnapshot.shouldShowWarningPopup) {
      TrialOneDayWarningDialog(
        onExportMyData = {
          trialManager.dismissWarningForSession()
          showTrialExportDialog = true
        },
        onRemindMeLater = { trialManager.dismissWarningForSession() },
      )
    }

    if (showTrialExportDialog) {
      TrialExportDialog(
        activationTimestampMs = trialSnapshot.activationTimestampMs,
        repository = repository,
        isPostExpiry = false,
        onOpenReportsScreen = { navController.navigate(ROUTE_REPORTS) },
        onPostExpiryExportSucceeded = {},
        onNotify = { viewModel.showMessage(it) },
        onDismiss = { showTrialExportDialog = false },
      )
    }
  }
}

private fun triggerGoogleSignIn(
  context: Context,
  isOnline: Boolean,
  credentialManager: CredentialManager?,
  firebaseAuth: FirebaseAuth?,
  accountViewModel: AccountViewModel?,
  scope: CoroutineScope,
  onSuccessMessage: (String) -> Unit,
) {
  if (!isOnline) {
    accountViewModel?.onSignInError(
      "Internet connection required for Google Sign-In. Local offline mode remains active."
    )
  } else if (credentialManager == null) {
    accountViewModel?.onSignInError(
      "Google Credential Manager is unavailable on this device."
    )
  } else {
    accountViewModel?.onSignInStarted()
    GoogleAuthHelper.onGoogleSignInClicked(
      context = context,
      credentialManager = credentialManager,
      auth = firebaseAuth,
      onAuthSuccess = {
        accountViewModel?.onSignInSucceeded()
        onSuccessMessage("Signed in with Google")
      },
      onAuthError = { msg -> accountViewModel?.onSignInError(msg) },
      scope = scope,
      onAuthCancelled = { accountViewModel?.onSignInCancelled() },
    )
  }
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
  runCatching {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
  }
}
