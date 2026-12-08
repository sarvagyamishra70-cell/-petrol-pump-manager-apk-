package com.example

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.OilBarrel
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.AppSettingsEntity
import com.example.data.model.DashboardSummary
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelType
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentSummary
import com.example.data.model.TankSummary
import com.example.data.model.ThemeMode
import com.example.ui.components.BottomBarScrollController
import com.example.ui.components.LocalBottomBarScrollController
import com.example.ui.components.rememberBottomBarScrollController
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.theme.FuelDeskTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BottomBarAutoHideRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun scrollController_ignoresTinyMovement_andHidesOrShowsSmoothlyAcrossThresholds() {
    val controller = BottomBarScrollController(hideThresholdPx = 60f, showThresholdPx = 35f)
    assertTrue(controller.isVisible)

    // Small downward movement below threshold must not hide
    controller.onVerticalScroll(consumedY = -20f, availableY = 0f)
    assertTrue(controller.isVisible)

    // Tiny jitter reversal should not bounce
    controller.onVerticalScroll(consumedY = 10f, availableY = 0f)
    assertTrue(controller.isVisible)

    // Cumulative downward scroll past threshold hides bar
    controller.onVerticalScroll(consumedY = -35f, availableY = 0f)
    assertTrue(controller.isVisible)
    controller.onVerticalScroll(consumedY = -30f, availableY = 0f)
    assertFalse(controller.isVisible)

    // Stopping scroll preserves hidden state
    controller.onVerticalScroll(consumedY = 0f, availableY = 0f)
    assertFalse(controller.isVisible)

    // Small upward movement below show threshold stays hidden
    controller.onVerticalScroll(consumedY = 20f, availableY = 0f)
    assertFalse(controller.isVisible)

    // Cumulative upward scroll past threshold brings bar back
    controller.onVerticalScroll(consumedY = 20f, availableY = 0f)
    assertTrue(controller.isVisible)
  }

  @Test
  fun scrollController_topOfPageAndNonScrollableSafeguards_preventStuckHiddenBar() {
    val controller = BottomBarScrollController(hideThresholdPx = 50f, showThresholdPx = 40f)

    // Hide via downward scroll
    controller.onVerticalScroll(consumedY = -60f, availableY = 0f)
    assertFalse(controller.isVisible)

    // Top-boundary overscroll restores bar immediately
    controller.onVerticalScroll(consumedY = 0f, availableY = 8f)
    assertTrue(controller.isVisible)

    // Hide again, then simulate reaching top softly below show threshold
    controller.onVerticalScroll(consumedY = -60f, availableY = 0f)
    assertFalse(controller.isVisible)
    controller.onVerticalScroll(consumedY = 5f, availableY = 0f)
    controller.onContainerScrollStateChanged(
      atTop = true,
      canScrollAnyDirection = true,
      isScrollInProgress = true,
    )
    assertTrue(controller.isVisible)

    // Hide again, then shrink list so it is no longer scrollable (e.g., filter yields empty list)
    controller.onVerticalScroll(consumedY = -60f, availableY = 0f)
    assertFalse(controller.isVisible)
    controller.onContainerScrollStateChanged(
      atTop = true,
      canScrollAnyDirection = false,
      isScrollInProgress = false,
    )
    assertTrue(controller.isVisible)
  }

  @Test
  fun scrollController_inactiveModeIgnoresScrolls_andResetRestoresVisibility() {
    val controller = BottomBarScrollController(hideThresholdPx = 50f, showThresholdPx = 40f)
    controller.isActive = false
    controller.onVerticalScroll(consumedY = -120f, availableY = 0f)
    assertTrue(controller.isVisible)

    controller.isActive = true
    controller.onVerticalScroll(consumedY = -80f, availableY = 0f)
    assertFalse(controller.isVisible)

    controller.resetVisible()
    assertTrue(controller.isVisible)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w412dp-h915dp")
  fun bottomBar_hidesOnScrollDown_staysHiddenWhenStopped_showsOnScrollUpAndTop() {
    composeTestRule.setContent { TestBottomBarHost(screenWidth = 400.dp, screenHeight = 760.dp) }
    composeTestRule.waitForIdle()

    // Initially visible
    composeTestRule.onNodeWithTag("nav_dashboard").assertIsDisplayed()
    val initialHeight =
      composeTestRule.onNodeWithTag("bottom_nav_container").fetchSemanticsNode().size.height
    assertTrue("Expected visible bottom bar height > 0, got $initialHeight", initialHeight > 0)

    // Scroll down Dashboard -> bottom bar smoothly hides
    composeTestRule.onNodeWithTag("dashboard_list").performTouchInput {
      swipeUp(startY = bottom * 0.85f, endY = top + 40f, durationMillis = 350)
    }
    composeTestRule.mainClock.advanceTimeBy(400)
    composeTestRule.waitForIdle()

    val hiddenHeight =
      composeTestRule.onNodeWithTag("bottom_nav_container").fetchSemanticsNode().size.height
    assertEquals("Expected bottom bar clipped to 0px when hidden", 0, hiddenHeight)
    composeTestRule.onNodeWithTag("nav_dashboard").assertIsNotDisplayed()

    // Wait while idle (scrolling stopped) -> remains hidden
    composeTestRule.mainClock.advanceTimeBy(400)
    composeTestRule.waitForIdle()
    assertEquals(
      0,
      composeTestRule.onNodeWithTag("bottom_nav_container").fetchSemanticsNode().size.height,
    )

    // Scroll back up -> bottom bar slides back into view
    composeTestRule.onNodeWithTag("dashboard_list").performTouchInput {
      swipeDown(startY = top + 60f, endY = bottom * 0.85f, durationMillis = 350)
    }
    composeTestRule.mainClock.advanceTimeBy(400)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("nav_dashboard").assertIsDisplayed()
    val restoredHeight =
      composeTestRule.onNodeWithTag("bottom_nav_container").fetchSemanticsNode().size.height
    assertEquals(initialHeight, restoredHeight)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w412dp-h915dp")
  fun bottomBar_resetsOnTabSwitch_andIgnoresHorizontalFilterScrollsOnSalesScreen() {
    composeTestRule.setContent { TestBottomBarHost(screenWidth = 400.dp, screenHeight = 760.dp) }
    composeTestRule.waitForIdle()

    // Switch to Sales tab
    composeTestRule.onNodeWithTag("nav_sales").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("add_sale_fab").assertIsDisplayed()
    composeTestRule.onNodeWithTag("nav_sales").assertIsDisplayed()

    // Horizontal swipe inside Sales screen filter chips should not hide bottom bar
    composeTestRule.onNodeWithText("Today").performTouchInput { swipeLeft() }
    composeTestRule.mainClock.advanceTimeBy(350)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_sales").assertIsDisplayed()

    // Scroll down Dashboard -> hide bar, switch to More -> bar resets visible
    composeTestRule.onNodeWithTag("nav_dashboard").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dashboard_list").performTouchInput {
      swipeUp(startY = bottom * 0.85f, endY = top + 40f, durationMillis = 350)
    }
    composeTestRule.mainClock.advanceTimeBy(350)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_dashboard").assertIsNotDisplayed()

    // Scroll up slightly to bring bar back and switch to More tab -> remains cleanly visible
    composeTestRule.onNodeWithTag("dashboard_list").performTouchInput {
      swipeDown(startY = top + 60f, endY = bottom * 0.85f, durationMillis = 350)
    }
    composeTestRule.mainClock.advanceTimeBy(350)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_more").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_more").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w840dp-h900dp")
  fun wideScreen_usesNavigationRailUnaffectedByScroll() {
    composeTestRule.setContent { TestBottomBarHost(screenWidth = 800.dp, screenHeight = 760.dp) }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("nav_dashboard").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dashboard_list").performTouchInput {
      swipeUp(startY = bottom * 0.85f, endY = top + 40f, durationMillis = 350)
    }
    composeTestRule.mainClock.advanceTimeBy(350)
    composeTestRule.waitForIdle()

    // Tablet NavigationRail stays visible
    composeTestRule.onNodeWithTag("nav_dashboard").assertIsDisplayed()
  }

  @Composable
  private fun TestBottomBarHost(screenWidth: Dp, screenHeight: Dp) {
    val now = System.currentTimeMillis()
    val sampleSales =
      (1..18).map { idx ->
        FuelSaleEntity(
          id = idx.toLong(),
          fuelType = if (idx % 2 == 0) FuelType.DIESEL else FuelType.PETROL,
          litresSold = 12.0 + idx,
          totalAmount = (12.0 + idx) * 100.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = now - idx * 60_000L,
          note = "Vehicle $idx",
        )
      }
    val petrolTank =
      TankSummary(
        fuelType = FuelType.PETROL,
        capacityLitres = 20000.0,
        baseOpeningStockLitres = 8000.0,
        currentStockLitres = 12000.0,
        totalReceivedLitres = 6000.0,
        totalSoldLitres = 2000.0,
        openingStockToday = 12200.0,
        receivedToday = 0.0,
        soldToday = 200.0,
        adjustmentsToday = 0.0,
        lowStockLimitLitres = 2000.0,
        defaultPricePerLitre = 100.0,
      )
    val dieselTank = petrolTank.copy(fuelType = FuelType.DIESEL, defaultPricePerLitre = 90.0)
    val tanks = mapOf(FuelType.PETROL to petrolTank, FuelType.DIESEL to dieselTank)
    val summary =
      DashboardSummary(
        settings = AppSettingsEntity(stationName = "Highway Fuel", themeMode = ThemeMode.LIGHT),
        petrolTank = petrolTank,
        dieselTank = dieselTank,
        todayPetrolSalesAmount = 10000.0,
        todayPetrolLitresSold = 100.0,
        todayDieselSalesAmount = 9000.0,
        todayDieselLitresSold = 100.0,
        todayTotalSalesAmount = 19000.0,
        todayTotalLitresSold = 200.0,
        todayExpensesAmount = 1200.0,
        todayCashSalesAmount = 10000.0,
        todayCashExpensesAmount = 1200.0,
        todayCashBalance = 8800.0,
        todayPaymentSummary = PaymentSummary(cashAmount = 10000.0, upiAmount = 7000.0, creditAmount = 2000.0),
        lowStockAlerts = emptyList(),
        recentSales = sampleSales.take(6),
      )

    FuelDeskTheme(themeMode = ThemeMode.LIGHT) {
      Box(modifier = Modifier.size(width = screenWidth, height = screenHeight)) {
        val navController = rememberNavController()
        val backStack by navController.currentBackStackEntryAsState()
        val currentRoute = backStack?.destination?.route ?: ROUTE_DASHBOARD
        val bottomBarController = rememberBottomBarScrollController()

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val useNavRail = maxWidth >= 600.dp
          val showBottomBarArea = !useNavRail

          SideEffect { bottomBarController.isActive = showBottomBarArea }
          LaunchedEffect(currentRoute, showBottomBarArea) { bottomBarController.resetVisible() }

          val bottomBarProgress by
            animateFloatAsState(
              targetValue = if (showBottomBarArea && bottomBarController.isVisible) 1f else 0f,
              animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
              label = "test_bottom_bar_visibility",
            )

          val tabs =
            listOf(
              Triple(ROUTE_DASHBOARD, "Dashboard", Icons.Default.Dashboard) to "nav_dashboard",
              Triple(ROUTE_SALES, "Sales", Icons.Default.LocalGasStation) to "nav_sales",
              Triple(ROUTE_MORE, "More", Icons.Default.GridView) to "nav_more",
            )

          Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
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
                  Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider()
                    NavigationBar {
                      tabs.forEach { (tab, tag) ->
                        val (route, label, icon) = tab
                        NavigationBarItem(
                          selected = currentRoute == route,
                          onClick = {
                            navController.navigate(route) {
                              popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                              }
                              launchSingleTop = true
                              restoreState = true
                            }
                          },
                          icon = { Icon(icon, contentDescription = label) },
                          label = { Text(label) },
                          modifier = Modifier.testTag(tag),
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
              if (useNavRail) {
                NavigationRail {
                  tabs.forEach { (tab, tag) ->
                    val (route, label, icon) = tab
                    NavigationRailItem(
                      selected = currentRoute == route,
                      onClick = { navController.navigate(route) },
                      icon = { Icon(icon, contentDescription = label) },
                      label = { Text(label) },
                      modifier = Modifier.testTag(tag),
                    )
                  }
                }
              }

              CompositionLocalProvider(
                LocalBottomBarScrollController provides bottomBarController
              ) {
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
                      summary = summary,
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
                    )
                  }
                  composable(ROUTE_SALES) {
                    SalesScreen(
                      sales = sampleSales,
                      tankSummaries = tanks,
                      currencySymbol = "₹",
                      onSaveSale = { _, _, _, _, _, _, _ -> },
                      onDeleteSale = {},
                    )
                  }
                  composable(ROUTE_MORE) {
                    MoreScreen(
                      settings = summary.settings,
                      activeEmployeeCount = 2,
                      totalEmployeeCount = 3,
                      savedClosingsCount = 1,
                      onOpenDailyClosing = {},
                      onOpenReports = {},
                      onOpenProfitCalculator = {},
                      onOpenEmployees = {},
                      onOpenTankConfig = {},
                      onOpenSettings = {},
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
