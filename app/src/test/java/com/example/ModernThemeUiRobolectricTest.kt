package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FuelDeskDatabase
import com.example.data.model.AppSettingsEntity
import com.example.data.model.DashboardSummary
import com.example.data.model.FuelDeliveryEntity
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelType
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentSummary
import com.example.data.model.TankSummary
import com.example.data.model.ThemeMode
import com.example.data.repository.FuelDeskRepository
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FirstTimeSetupScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StockScreen
import com.example.ui.screens.TankConfigScreen
import com.example.ui.theme.DarkCanvasTop
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.theme.LightCanvasTop
import com.example.ui.theme.LightSurface
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ModernThemeUiRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private fun samplePetrolTank() =
    TankSummary(
      fuelType = FuelType.PETROL,
      capacityLitres = 20000.0,
      baseOpeningStockLitres = 8000.0,
      currentStockLitres = 11995.0,
      totalReceivedLitres = 5000.0,
      totalSoldLitres = 1005.0,
      openingStockToday = 12000.0,
      receivedToday = 0.0,
      soldToday = 5.0,
      adjustmentsToday = 0.0,
      lowStockLimitLitres = 2000.0,
      defaultPricePerLitre = 100.0,
    )

  private fun sampleDieselTank() =
    TankSummary(
      fuelType = FuelType.DIESEL,
      capacityLitres = 30000.0,
      baseOpeningStockLitres = 12000.0,
      currentStockLitres = 12500.0,
      totalReceivedLitres = 3000.0,
      totalSoldLitres = 2500.0,
      openingStockToday = 12510.0,
      receivedToday = 0.0,
      soldToday = 10.0,
      adjustmentsToday = 0.0,
      lowStockLimitLitres = 3000.0,
      defaultPricePerLitre = 90.0,
    )

  private fun sampleDashboardSummary(themeMode: ThemeMode) =
    DashboardSummary(
      settings =
        AppSettingsEntity(
          stationName = "Sarvagya Petrol Pump",
          currencySymbol = "₹",
          themeMode = themeMode,
        ),
      petrolTank = samplePetrolTank(),
      dieselTank = sampleDieselTank(),
      todayPetrolSalesAmount = 799.0,
      todayPetrolLitresSold = 8.0,
      todayDieselSalesAmount = 1000.0,
      todayDieselLitresSold = 10.0,
      todayTotalSalesAmount = 1799.0,
      todayTotalLitresSold = 18.0,
      todayExpensesAmount = 0.0,
      todayCashSalesAmount = 1799.0,
      todayCashExpensesAmount = 0.0,
      todayCashBalance = 1799.0,
      todayPaymentSummary = PaymentSummary(cashAmount = 1799.0),
      lowStockAlerts = emptyList(),
      recentSales = emptyList(),
    )

  @Test
  fun `FuelDeskTheme switches extended light and dark palettes cleanly`() {
    var mode by mutableStateOf(ThemeMode.LIGHT)
    var observedDark = true
    var observedCanvas = DarkCanvasTop
    var observedCard = DarkSurface

    composeTestRule.setContent {
      FuelDeskTheme(themeMode = mode) {
        observedDark = FuelDeskTheme.colors.isDark
        observedCanvas = FuelDeskTheme.colors.canvasTop
        observedCard = FuelDeskTheme.colors.cardContainer
      }
    }
    composeTestRule.waitForIdle()
    assertFalse(observedDark)
    assertEquals(LightCanvasTop, observedCanvas)
    assertEquals(LightSurface, observedCard)

    composeTestRule.runOnUiThread { mode = ThemeMode.DARK }
    composeTestRule.waitForIdle()
    assertTrue(observedDark)
    assertEquals(DarkCanvasTop, observedCanvas)
    assertEquals(DarkSurface, observedCard)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `DashboardScreen and StockScreen render cleanly in both Light and Dark themes`() {
    var mode by mutableStateOf(ThemeMode.DARK)
    var showStock by mutableStateOf(false)
    val petrol = samplePetrolTank()
    val diesel = sampleDieselTank()

    composeTestRule.setContent {
      FuelDeskTheme(themeMode = mode) {
        if (!showStock) {
          DashboardScreen(
            summary = sampleDashboardSummary(mode),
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
        } else {
          StockScreen(
            tankSummaries = mapOf(FuelType.PETROL to petrol, FuelType.DIESEL to diesel),
            deliveries = emptyList(),
            adjustments = emptyList(),
            currencySymbol = "₹",
            onSaveDelivery = { _, _, _, _, _, _ -> },
            onDeleteDelivery = {},
            onUpdateManualStock = { _, _, _ -> },
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Today's Total Sales").assertIsDisplayed()
    composeTestRule.onNodeWithTag("hero_record_sale_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("hero_refill_button").assertIsDisplayed()
    composeTestRule.onNodeWithText("Quick Access").assertIsDisplayed()
    composeTestRule.onNodeWithText("Today's Overview").assertIsDisplayed()

    // Switch Dashboard to Light theme
    composeTestRule.runOnUiThread { mode = ThemeMode.LIGHT }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Today's Total Sales").assertIsDisplayed()
    composeTestRule.onNodeWithTag("hero_record_sale_button").assertIsDisplayed()

    // Switch to StockScreen in Light & Dark theme
    composeTestRule.runOnUiThread { showStock = true }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Fuel Tank").assertIsDisplayed()
    composeTestRule.onNodeWithText("Management").assertIsDisplayed()
    composeTestRule.onNodeWithText("Refill Stock").assertIsDisplayed()
    composeTestRule.onNodeWithTag("add_delivery_fab").assertIsDisplayed()

    composeTestRule.runOnUiThread { mode = ThemeMode.DARK }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Petrol").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tank_current_stock_petrol").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tank_current_stock_petrol").assertTextContains("Current Stock")
    composeTestRule.onNodeWithTag("tank_current_stock_petrol").assertTextContains("11,995 L")
    composeTestRule.onNodeWithTag("tank_received_petrol").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tank_sold_petrol").assertIsDisplayed()
    composeTestRule.onNodeWithText("Initial").assertDoesNotExist()
    composeTestRule.onNodeWithText("Opening").assertDoesNotExist()
    composeTestRule.onNodeWithText("Diesel").performScrollTo().assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `SettingsScreen live theme options work and tank config sections are removed`() {
    var selectedTheme by mutableStateOf(ThemeMode.SYSTEM)
    var savedName = ""
    var savedTheme = ThemeMode.SYSTEM

    composeTestRule.setContent {
      FuelDeskTheme(themeMode = selectedTheme) {
        SettingsScreen(
          settings = AppSettingsEntity(stationName = "Test Pump", themeMode = selectedTheme),
          onThemeSelected = { selectedTheme = it },
          onSaveSettings = { name, theme ->
            savedName = name
            savedTheme = theme
          },
          onGenerateBackupJson = { "{}" },
          onRestoreBackupJson = {},
          onResetAllData = {},
          onNotify = {},
          onNavigateBack = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("theme_light").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals(ThemeMode.LIGHT, selectedTheme)

    composeTestRule.onNodeWithTag("theme_dark").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals(ThemeMode.DARK, selectedTheme)

    composeTestRule.onNodeWithTag("theme_system").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertEquals(ThemeMode.SYSTEM, selectedTheme)

    // Verify tank configuration sections were completely removed from SettingsScreen
    composeTestRule.onNodeWithText("Initial Tank Stock").assertDoesNotExist()
    composeTestRule.onNodeWithText("Opening Stock").assertDoesNotExist()
    composeTestRule.onNodeWithText("Tank Capacities & Low-Stock Alerts").assertDoesNotExist()
    composeTestRule.onNodeWithTag("settings_petrol_opening_stock").assertDoesNotExist()
    composeTestRule.onNodeWithTag("settings_petrol_cap").assertDoesNotExist()

    composeTestRule.onNodeWithTag("settings_station_name").performTextReplacement("Highway Pump")
    composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("save_settings_button"))
    composeTestRule.onNodeWithTag("save_settings_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Highway Pump", savedName)
    assertEquals(ThemeMode.SYSTEM, savedTheme)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `MoreScreen displays Tank & Stock Configuration and triggers navigation callback`() {
    var openedTankConfig = false
    var openedSettings = false

    composeTestRule.setContent {
      FuelDeskTheme(themeMode = ThemeMode.DARK) {
        MoreScreen(
          settings = AppSettingsEntity(stationName = "Test Pump", themeMode = ThemeMode.DARK),
          activeEmployeeCount = 2,
          totalEmployeeCount = 3,
          savedClosingsCount = 5,
          onOpenDailyClosing = {},
          onOpenReports = {},
          onOpenProfitCalculator = {},
          onOpenEmployees = {},
          onOpenTankConfig = { openedTankConfig = true },
          onOpenSettings = { openedSettings = true },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("more_tank_config").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Tank & Stock Configuration").assertIsDisplayed()
    composeTestRule.onNodeWithTag("more_tank_config").performClick()
    composeTestRule.waitForIdle()
    assertTrue(openedTankConfig)

    composeTestRule.onNodeWithTag("more_settings").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertTrue(openedSettings)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `TankConfigScreen prevents negative input and saves Petrol Diesel capacities alerts and rates`() {
    var savedPetrolOpening = -1.0
    var savedDieselOpening = -1.0
    var savedPetrolCap = -1.0
    var savedDieselCap = -1.0
    var savedPetrolRate = -1.0
    var savedDieselRate = -1.0
    var mode by mutableStateOf(ThemeMode.DARK)
    val tanks = mapOf(FuelType.PETROL to samplePetrolTank(), FuelType.DIESEL to sampleDieselTank())

    composeTestRule.setContent {
      FuelDeskTheme(themeMode = mode) {
        TankConfigScreen(
          tankSummaries = tanks,
          currencySymbol = "₹",
          onSaveTankConfig = { pOpen, dOpen, pCap, dCap, _, _, pRate, dRate ->
            savedPetrolOpening = pOpen
            savedDieselOpening = dOpen
            savedPetrolCap = pCap
            savedDieselCap = dCap
            savedPetrolRate = pRate
            savedDieselRate = dRate
          },
          onNotify = {},
          onNavigateBack = {},
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Tank & Stock Configuration").assertIsDisplayed()
    composeTestRule.onNodeWithText("Opening Stock").assertIsDisplayed()
    composeTestRule.onNodeWithText("Initial Tank Stock").assertDoesNotExist()
    composeTestRule.onNodeWithText("Petrol Opening Stock (Litres)").assertIsDisplayed()
    composeTestRule.onNodeWithText("Diesel Opening Stock (Litres)").assertIsDisplayed()

    // Negative character should be rejected with inline error
    composeTestRule.onNodeWithTag("settings_petrol_opening_stock").performTextInput("-")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Opening stock cannot be negative").assertIsDisplayed()

    // Set valid Petrol & Diesel opening stock, capacities, and rates in Light theme too
    composeTestRule.runOnUiThread { mode = ThemeMode.LIGHT }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_petrol_opening_stock").performTextReplacement("8500")
    composeTestRule.onNodeWithTag("settings_diesel_opening_stock").performScrollTo().performTextReplacement("12500")
    composeTestRule.onNodeWithTag("tank_config_list").performScrollToNode(hasTestTag("settings_petrol_cap"))
    composeTestRule.onNodeWithTag("settings_petrol_cap").performTextReplacement("25000")
    composeTestRule.onNodeWithTag("settings_diesel_cap").performTextReplacement("35000")
    composeTestRule.onNodeWithTag("tank_config_list").performScrollToNode(hasTestTag("settings_petrol_rate"))
    composeTestRule.onNodeWithTag("settings_petrol_rate").performTextReplacement("104.5")
    composeTestRule.onNodeWithTag("settings_diesel_rate").performTextReplacement("92.25")
    composeTestRule.onNodeWithTag("tank_config_list").performScrollToNode(hasTestTag("save_tank_config_button"))
    composeTestRule.onNodeWithTag("save_tank_config_button").performClick()
    composeTestRule.waitForIdle()

    assertEquals(8500.0, savedPetrolOpening, 0.001)
    assertEquals(12500.0, savedDieselOpening, 0.001)
    assertEquals(25000.0, savedPetrolCap, 0.001)
    assertEquals(35000.0, savedDieselCap, 0.001)
    assertEquals(104.5, savedPetrolRate, 0.001)
    assertEquals(92.25, savedDieselRate, 0.001)
  }

  @Test
  fun `repository updateThemeMode persists theme preference across Light Dark System`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db =
      Room.inMemoryDatabaseBuilder(context, FuelDeskDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    try {
      val repo = FuelDeskRepository(db.fuelDeskDao())
      repo.initializeDefaults()
      assertEquals(ThemeMode.SYSTEM, repo.settingsFlow.first().themeMode)

      repo.updateThemeMode(ThemeMode.DARK)
      assertEquals(ThemeMode.DARK, repo.settingsFlow.first().themeMode)

      repo.updateThemeMode(ThemeMode.LIGHT)
      assertEquals(ThemeMode.LIGHT, repo.settingsFlow.first().themeMode)
    } finally {
      db.close()
    }
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `StockScreen displays live Current Stock and Opening Stock without Initial Stock for Petrol and Diesel`() =
    runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db =
        Room.inMemoryDatabaseBuilder(context, FuelDeskDatabase::class.java)
          .allowMainThreadQueries()
          .build()
      try {
        val repo = FuelDeskRepository(db.fuelDeskDao())
        repo.initializeDefaults()
        val now = System.currentTimeMillis()

        // Configure Opening Stock: Petrol 5,000 L, Diesel 8,000 L
        repo.updateOpeningStock(FuelType.PETROL, 5000.0)
        repo.updateOpeningStock(FuelType.DIESEL, 8000.0)

        // Petrol: +10,000 L received, -14,500 L sold => Current Stock = 500 L
        repo.recordDelivery(
          FuelDeliveryEntity(
            fuelType = FuelType.PETROL,
            litresReceived = 10000.0,
            purchaseAmount = 940000.0,
            timestampMillis = now,
          )
        )
        repo.recordSale(
          FuelSaleEntity(
            fuelType = FuelType.PETROL,
            litresSold = 14500.0,
            totalAmount = 1450000.0,
            paymentMethod = PaymentMethod.CASH,
            timestampMillis = now,
          )
        )

        // Diesel: +3,000 L received, -2,500 L sold => Current Stock = 8,500 L
        repo.recordDelivery(
          FuelDeliveryEntity(
            fuelType = FuelType.DIESEL,
            litresReceived = 3000.0,
            purchaseAmount = 255000.0,
            timestampMillis = now,
          )
        )
        repo.recordSale(
          FuelSaleEntity(
            fuelType = FuelType.DIESEL,
            litresSold = 2500.0,
            totalAmount = 225000.0,
            paymentMethod = PaymentMethod.UPI,
            timestampMillis = now,
          )
        )

        composeTestRule.setContent {
          val tanks by repo.tankSummariesFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
          val deliveries by repo.deliveriesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
          val adjustments by repo.adjustmentsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
          FuelDeskTheme(themeMode = ThemeMode.DARK) {
            StockScreen(
              tankSummaries = tanks,
              deliveries = deliveries,
              adjustments = adjustments,
              currencySymbol = "₹",
              onSaveDelivery = { _, _, _, _, _, _ -> },
              onDeleteDelivery = {},
              onUpdateManualStock = { _, _, _ -> },
            )
          }
        }

        composeTestRule.waitForIdle()
        // Petrol card shows Current Stock: 500 L, Received: +10,000 L, Sold: -14,500 L (never Initial: 5,000 L)
        composeTestRule.onNodeWithTag("tank_current_stock_petrol").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tank_current_stock_petrol").assertTextContains("Current Stock")
        composeTestRule.onNodeWithTag("tank_current_stock_petrol").assertTextContains("500 L")
        composeTestRule.onNodeWithTag("tank_received_petrol").assertTextContains("+10,000 L")
        composeTestRule.onNodeWithTag("tank_sold_petrol").assertTextContains("-14,500 L")
        composeTestRule.onNodeWithText("Initial").assertDoesNotExist()

        // Diesel card shows Current Stock: 8,500 L, Received: +3,000 L, Sold: -2,500 L
        composeTestRule.onNodeWithTag("tank_current_stock_diesel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("tank_current_stock_diesel").assertTextContains("Current Stock")
        composeTestRule.onNodeWithTag("tank_current_stock_diesel").assertTextContains("8,500 L")
        composeTestRule.onNodeWithTag("tank_received_diesel").assertTextContains("+3,000 L")
        composeTestRule.onNodeWithTag("tank_sold_diesel").assertTextContains("-2,500 L")

        // Record another Petrol sale (-100 L) and verify live UI updates immediately to 400 L while base Opening Stock remains 5,000 L
        repo.recordSale(
          FuelSaleEntity(
            fuelType = FuelType.PETROL,
            litresSold = 100.0,
            totalAmount = 10000.0,
            paymentMethod = PaymentMethod.CASH,
            timestampMillis = now,
          )
        )
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
          Shadows.shadowOf(Looper.getMainLooper()).idle()
          composeTestRule.onAllNodes(hasText("400 L")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("tank_current_stock_petrol").performScrollTo().assertTextContains("400 L")
        composeTestRule.onNodeWithTag("tank_sold_petrol").assertTextContains("-14,600 L")

        val storedTanks = repo.tankSummariesFlow.first()
        assertEquals(5000.0, storedTanks[FuelType.PETROL]!!.baseOpeningStockLitres, 0.01)
        assertEquals(400.0, storedTanks[FuelType.PETROL]!!.currentStockLitres, 0.01)
        assertEquals(8000.0, storedTanks[FuelType.DIESEL]!!.baseOpeningStockLitres, 0.01)
        assertEquals(8500.0, storedTanks[FuelType.DIESEL]!!.currentStockLitres, 0.01)
      } finally {
        db.close()
      }
    }

  @Test
  @Config(sdk = [36], qualifiers = "w320dp-h540dp")
  fun `FirstTimeSetupScreen validates fields prevents capacity overflow and renders in Light and Dark themes`() {
    var mode by mutableStateOf(ThemeMode.DARK)
    var completedStation = ""
    var completedPetrolOpening = -1.0
    var completedDieselOpening = -1.0
    var completedPetrolCap = -1.0
    var completedDieselCap = -1.0
    var completedPetrolLow = -1.0
    var completedDieselLow = -1.0

    composeTestRule.setContent {
      FuelDeskTheme(themeMode = mode) {
        FirstTimeSetupScreen(
          onCompleteSetup = { name, pOpen, dOpen, pCap, dCap, pLow, dLow ->
            completedStation = name
            completedPetrolOpening = pOpen
            completedDieselOpening = dOpen
            completedPetrolCap = pCap
            completedDieselCap = dCap
            completedPetrolLow = pLow
            completedDieselLow = dLow
          }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("setup_screen_root").assertIsDisplayed()
    composeTestRule.onNodeWithText("Station Details").assertIsDisplayed()
    composeTestRule.onNodeWithText("Opening Stock").assertIsDisplayed()
    composeTestRule.onNodeWithText("Initial Tank Stock").assertDoesNotExist()

    // Submitting with empty required fields displays inline validation errors and does not complete
    composeTestRule.onNodeWithTag("setup_list").performScrollToNode(hasTestTag("complete_setup_button"))
    composeTestRule.onNodeWithTag("complete_setup_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals("", completedStation)
    composeTestRule.onNodeWithTag("setup_list").performScrollToNode(hasTestTag("setup_station_name"))
    composeTestRule.onNodeWithText("Please enter your petrol pump name").assertIsDisplayed()

    // Negative opening stock shows error
    composeTestRule.onNodeWithTag("setup_list").performScrollToNode(hasTestTag("setup_petrol_opening_stock"))
    composeTestRule.onNodeWithTag("setup_petrol_opening_stock").performTextInput("-")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Opening stock cannot be negative").assertIsDisplayed()

    // Opening stock exceeding tank capacity shows error
    composeTestRule.onNodeWithTag("setup_station_name").performTextReplacement("Shree Fuel Point")
    composeTestRule.onNodeWithTag("setup_petrol_opening_stock").performTextReplacement("25000")
    composeTestRule.onNodeWithTag("setup_diesel_opening_stock").performTextReplacement("5000")
    composeTestRule.onNodeWithTag("setup_list").performScrollToNode(hasTestTag("complete_setup_button"))
    composeTestRule.onNodeWithTag("complete_setup_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals("", completedStation)
    composeTestRule.onNodeWithTag("setup_list").performScrollToNode(hasTestTag("setup_petrol_opening_stock"))
    composeTestRule.onNodeWithText("Opening stock cannot exceed tank capacity (20,000 L)").assertIsDisplayed()

    // Switch to Light theme and verify zero capacity validation + valid submission
    composeTestRule.runOnUiThread { mode = ThemeMode.LIGHT }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("setup_petrol_opening_stock").performTextReplacement("5000")
    composeTestRule.onNodeWithTag("setup_diesel_opening_stock").performTextReplacement("12000")
    composeTestRule.onNodeWithTag("setup_list").performScrollToNode(hasTestTag("setup_petrol_capacity"))
    composeTestRule.onNodeWithTag("setup_petrol_capacity").performTextReplacement("0")
    composeTestRule.onNodeWithTag("setup_list").performScrollToNode(hasTestTag("complete_setup_button"))
    composeTestRule.onNodeWithTag("complete_setup_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals("", completedStation)
    composeTestRule.onNodeWithTag("setup_list").performScrollToNode(hasTestTag("setup_petrol_capacity"))
    composeTestRule.onNodeWithText("Enter a valid Petrol capacity greater than 0").assertIsDisplayed()

    // Fix capacity and complete setup successfully
    composeTestRule.onNodeWithTag("setup_petrol_capacity").performTextReplacement("22000")
    composeTestRule.onNodeWithTag("setup_list").performScrollToNode(hasTestTag("complete_setup_button"))
    composeTestRule.onNodeWithTag("complete_setup_button").performClick()
    composeTestRule.waitForIdle()

    assertEquals("Shree Fuel Point", completedStation)
    assertEquals(5000.0, completedPetrolOpening, 0.001)
    assertEquals(12000.0, completedDieselOpening, 0.001)
    assertEquals(22000.0, completedPetrolCap, 0.001)
    assertEquals(30000.0, completedDieselCap, 0.001)
    assertEquals(2000.0, completedPetrolLow, 0.001)
    assertEquals(3000.0, completedDieselLow, 0.001)
  }
}
