package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FuelDeskDatabase
import com.example.data.model.AppSettingsEntity
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelType
import com.example.data.model.PaymentMethod
import com.example.data.repository.FuelDeskRepository
import com.example.trial.TrialConfig
import com.example.trial.TrialDataExportHelper
import com.example.trial.TrialExpirationScreen
import com.example.trial.TrialInformationSettingsCard
import com.example.trial.TrialManager
import com.example.trial.TrialOneDayWarningDialog
import com.example.trial.TrialSnapshot
import com.example.trial.TrialStatus
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.FuelDeskTheme
import com.example.util.ProfitReportExporter
import com.example.util.ReportPdfGenerator
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TrialSystemRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context

  private class FakeTrialTimeSource(
    var wallMs: Long,
    var elapsedMs: Long = 10_000L,
  ) : TrialManager.TrialTimeSource {
    override fun currentTimeMillis(): Long = wallMs

    override fun elapsedRealtimeMillis(): Long = elapsedMs

    fun advanceBy(deltaMs: Long) {
      wallMs += deltaMs
      elapsedMs += deltaMs
    }
  }

  @Before
  fun clearTrialAnchors() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences("fueldesk_trial_anchor_v1", Context.MODE_PRIVATE).edit().clear().commit()
    File(context.noBackupFilesDir, ".fd_trial_seal").delete()
    File(context.filesDir, ".fd_trial_guard").delete()
  }

  @After
  fun restoreCleanTrialAnchorsAfterTest() {
    context.getSharedPreferences("fueldesk_trial_anchor_v1", Context.MODE_PRIVATE).edit().clear().commit()
    File(context.noBackupFilesDir, ".fd_trial_seal").delete()
    File(context.filesDir, ".fd_trial_guard").delete()
    TrialManager.getInstance(context).onFreshAppLaunch()
  }

  @Test
  fun `production trial configuration defaults to 7 days and testing mode disabled`() {
    assertFalse(TrialConfig.IS_TESTING_MODE)
    assertEquals(7L * 24L * 60L * 60L * 1000L, TrialConfig.PRODUCTION_TRIAL_DURATION_MS)
    assertEquals(10L * 60L * 1000L, TrialConfig.TESTING_TRIAL_DURATION_MS)
    assertEquals(TrialConfig.PRODUCTION_TRIAL_DURATION_MS, TrialConfig.trialDurationMs)
    assertEquals("7 Days", TrialConfig.totalDurationLabel)
  }

  @Test
  fun `trial activates once persists across restarts and survives clock rollback and local data reset`() =
    runTest {
      val startWall = 1_764_000_000_000L // fixed baseline
      val clock = FakeTrialTimeSource(wallMs = startWall, elapsedMs = 5_000L)

      // 1. First launch activates 7-day trial
      val manager1 = TrialManager(context, clock)
      val snap1 = manager1.trialState.value
      assertEquals(TrialStatus.ACTIVE, snap1.status)
      assertEquals(startWall, snap1.activationTimestampMs)
      assertEquals(TrialConfig.PRODUCTION_TRIAL_DURATION_MS, snap1.remainingMs)
      assertFalse(snap1.isOneDayWarningWindow)

      // 2. Reopening app 2 days later preserves original activation timestamp
      clock.advanceBy(2L * 24L * 60L * 60L * 1000L)
      val manager2 = TrialManager(context, clock)
      val snap2 = manager2.refresh()
      assertEquals(startWall, snap2.activationTimestampMs)
      assertEquals(5L * 24L * 60L * 60L * 1000L, snap2.remainingMs)

      // 3. Clearing app Room data ("Reset All Local Data") does NOT reset trial timer
      val db =
        Room.inMemoryDatabaseBuilder(context, FuelDeskDatabase::class.java)
          .allowMainThreadQueries()
          .build()
      try {
        val repo = FuelDeskRepository(db.fuelDeskDao())
        repo.initializeDefaults()
        repo.resetAllData()
        val snapAfterAppReset = manager2.refresh()
        assertEquals(startWall, snapAfterAppReset.activationTimestampMs)
        assertEquals(5L * 24L * 60L * 60L * 1000L, snapAfterAppReset.remainingMs)
      } finally {
        db.close()
      }

      // 4. Rolling device wall clock backward cannot grant extra days
      clock.wallMs -= 2L * 24L * 60L * 60L * 1000L
      clock.elapsedMs += 60_000L
      val snapRollback = manager2.refresh()
      assertTrue(snapRollback.clockTamperDetected)
      assertTrue(snapRollback.remainingMs < 5L * 24L * 60L * 60L * 1000L)

      // 5. After 7 days, trial expires permanently and rollback cannot unlock it
      clock.wallMs = startWall + TrialConfig.PRODUCTION_TRIAL_DURATION_MS + 1_000L
      val snapExpired = manager2.refresh()
      assertEquals(TrialStatus.EXPIRED, snapExpired.status)
      assertEquals(0L, snapExpired.remainingMs)

      clock.wallMs = startWall + 1_000L
      val managerAfterRollback = TrialManager(context, clock)
      assertEquals(TrialStatus.EXPIRED, managerAfterRollback.trialState.value.status)
    }

  @Test
  fun `one-day warning popup shows at 1 day remaining dismisses per session and reminds on relaunch`() {
    val startWall = 1_764_000_000_000L
    val clock = FakeTrialTimeSource(wallMs = startWall)
    val manager = TrialManager(context, clock)
    assertFalse(manager.trialState.value.shouldShowWarningPopup)

    // Advance to 6 days + 2 hours (22 hours remaining -> within 1-day warning window)
    clock.advanceBy(6L * 24L * 60L * 60L * 1000L + 2L * 60L * 60L * 1000L)
    val warningSnap = manager.refresh()
    assertTrue(warningSnap.isOneDayWarningWindow)
    assertTrue(warningSnap.shouldShowWarningPopup)

    // Clicking Remind Me Later hides popup across in-app refreshes / screen changes
    val dismissedSnap = manager.dismissWarningForSession()
    assertFalse(dismissedSnap.shouldShowWarningPopup)
    clock.advanceBy(30_000L)
    assertFalse(manager.refresh().shouldShowWarningPopup)

    // Reopening the app reminds the user again
    val relaunchedSnap = manager.onFreshAppLaunch()
    assertTrue(relaunchedSnap.shouldShowWarningPopup)
  }

  @Test
  fun `temporary 10-minute testing mode transitions cleanly from active to warning to expired`() {
    val startWall = 1_764_000_000_000L
    val clock = FakeTrialTimeSource(wallMs = startWall)
    val manager =
      TrialManager(
        context = context,
        timeSource = clock,
        trialDurationMsProvider = { TrialConfig.TESTING_TRIAL_DURATION_MS },
        warningThresholdMsProvider = { TrialConfig.TESTING_WARNING_THRESHOLD_MS },
        reminderCooldownMsProvider = { TrialConfig.TESTING_WARNING_REMINDER_COOLDOWN_MS },
      )

    assertEquals(TrialStatus.ACTIVE, manager.trialState.value.status)
    assertEquals(10L * 60L * 1000L, manager.trialState.value.remainingMs)
    assertFalse(manager.trialState.value.shouldShowWarningPopup)

    // Advance 8m 30s -> 1m 30s remaining (warning window)
    clock.advanceBy(8L * 60L * 1000L + 30_000L)
    val warningSnap = manager.refresh()
    assertEquals(TrialStatus.ACTIVE, warningSnap.status)
    assertTrue(warningSnap.isOneDayWarningWindow)
    assertTrue(warningSnap.shouldShowWarningPopup)

    // Advance another 1m 30s -> 10m elapsed -> expired
    clock.advanceBy(90_000L)
    val expiredSnap = manager.refresh()
    assertEquals(TrialStatus.EXPIRED, expiredSnap.status)
    assertEquals(0L, expiredSnap.remainingMs)
  }

  @Test
  fun `SettingsScreen displays Trial Information card accurately`() {
    val now = 1_764_086_400_000L
    val remaining = 5L * 24L * 3600_000L + 14L * 3600_000L + 20L * 60_000L
    val duration = TrialConfig.PRODUCTION_TRIAL_DURATION_MS
    val activation = now - (duration - remaining)
    val snapshot =
      TrialSnapshot(
        status = TrialStatus.ACTIVE,
        activationTimestampMs = activation,
        expiresAtTimestampMs = activation + duration,
        effectiveNowMs = now,
        totalDurationMs = duration,
        remainingMs = remaining,
        elapsedMs = duration - remaining,
        progressFraction = ((duration - remaining).toDouble() / duration.toDouble()).toFloat(),
        isOneDayWarningWindow = false,
        shouldShowWarningPopup = false,
        dataDeletedAfterExpiry = false,
        clockTamperDetected = false,
        isTestingMode = false,
      )

    composeTestRule.setContent {
      FuelDeskTheme {
        SettingsScreen(
          settings = AppSettingsEntity(stationName = "Trial Pump"),
          onSaveSettings = { _, _ -> },
          onGenerateBackupJson = { "{}" },
          onRestoreBackupJson = {},
          onResetAllData = {},
          onNotify = {},
          onNavigateBack = {},
          trialInfoContent = { TrialInformationSettingsCard(snapshot = snapshot) },
        )
      }
    }

    composeTestRule
      .onNodeWithTag("settings_list")
      .performScrollToNode(hasTestTag("trial_info_card"))
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Trial Information").assertIsDisplayed()
    composeTestRule.onNodeWithTag("trial_status_value").assertIsDisplayed()
    composeTestRule.onNodeWithText("Active").assertIsDisplayed()
    composeTestRule.onNodeWithText("7 Days").assertIsDisplayed()
    composeTestRule.onNodeWithText("5 Days, 14 Hours, 20 Minutes Remaining").assertIsDisplayed()
    composeTestRule.onNodeWithTag("trial_progress_bar").assertIsDisplayed()
  }

  @Test
  fun `TrialOneDayWarningDialog renders exact messaging and handles buttons`() {
    var exportedClicked = false
    var remindClicked = false

    composeTestRule.setContent {
      FuelDeskTheme {
        TrialOneDayWarningDialog(
          onExportMyData = { exportedClicked = true },
          onRemindMeLater = { remindClicked = true },
        )
      }
    }

    composeTestRule.onNodeWithText("Your Trial Ends Tomorrow!").assertIsDisplayed()
    composeTestRule.onNodeWithTag("trial_warning_export_button").assertIsDisplayed().performClick()
    assertTrue(exportedClicked)
    composeTestRule.onNodeWithTag("trial_warning_remind_later_button").assertIsDisplayed().performClick()
    assertTrue(remindClicked)
  }

  @Test
  @Config(sdk = [36], shadows = [ExampleRobolectricTest.TestShadowPdfDocument::class])
  fun `post-expiry export generates valid Excel and PDF and purge deletes trial data while keeping trial locked`() =
    runTest {
      val db =
        Room.inMemoryDatabaseBuilder(context, FuelDeskDatabase::class.java)
          .allowMainThreadQueries()
          .build()
      try {
        val repo = FuelDeskRepository(db.fuelDeskDao())
        repo.initializeDefaults()
        repo.completeFirstTimeSetup(
          stationName = "Highway Trial Pump",
          petrolOpeningStock = 5000.0,
          dieselOpeningStock = 8000.0,
          petrolCapacity = 20000.0,
          dieselCapacity = 30000.0,
          petrolLowLimit = 1000.0,
          dieselLowLimit = 1500.0,
        )
        val activationTime = System.currentTimeMillis() - TrialConfig.PRODUCTION_TRIAL_DURATION_MS - 60_000L
        repo.recordSale(
          FuelSaleEntity(
            fuelType = FuelType.PETROL,
            litresSold = 120.0,
            totalAmount = 12000.0,
            paymentMethod = PaymentMethod.CASH,
            timestampMillis = System.currentTimeMillis() - 3_600_000L,
          )
        )

        val clock = FakeTrialTimeSource(wallMs = activationTime)
        val trialManager = TrialManager(context, clock)
        clock.advanceBy(TrialConfig.PRODUCTION_TRIAL_DURATION_MS + 60_000L)
        val expiredSnap = trialManager.refresh()
        assertEquals(TrialStatus.EXPIRED, expiredSnap.status)
        assertFalse(expiredSnap.dataDeletedAfterExpiry)

        // Export bundle produces valid Excel & PDF without deleting data before export finishes
        val bundle = TrialDataExportHelper.loadFullExportBundle(repo, expiredSnap.activationTimestampMs)
        val xlsxOut = ByteArrayOutputStream()
        ProfitReportExporter.writeProfitExcel(bundle.profitSummary, bundle.settings, xlsxOut)
        assertTrue("Excel output should be valid non-empty zip/xlsx", xlsxOut.toByteArray().size > 200)

        ExampleRobolectricTest.TestShadowPdfDocument.lastPageCount = 0
        val pdfOut = ByteArrayOutputStream()
        ReportPdfGenerator.writeReportPdf(bundle.report, bundle.settings, pdfOut)
        val pdfBytes = pdfOut.toByteArray()
        assertTrue(ExampleRobolectricTest.TestShadowPdfDocument.lastPageCount >= 1)
        assertTrue(pdfBytes.size > 10)
        assertTrue(String(pdfBytes.copyOfRange(0, 5)) == "%PDF-")

        // Data is still intact prior to explicit post-export purge
        assertEquals(1, repo.salesFlow.first().size)

        // Purge after successful export wipes app data while keeping trial permanently expired
        val postPurgeSnap = trialManager.purgeAllTrialAppData(repo)
        assertEquals(TrialStatus.EXPIRED, postPurgeSnap.status)
        assertTrue(postPurgeSnap.dataDeletedAfterExpiry)
        assertEquals(0, repo.salesFlow.first().size)
        assertFalse(repo.settingsFlow.first().setupCompleted)
      } finally {
        db.close()
      }
    }

  @Test
  fun `TrialExpirationScreen shows expected copy without green info box and hides export after purge`() {
    val db =
      Room.inMemoryDatabaseBuilder(context, FuelDeskDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    try {
      val repo = FuelDeskRepository(db.fuelDeskDao())
      var closeClicked = false
      val expiredBeforePurge =
        TrialSnapshot(
          status = TrialStatus.EXPIRED,
          activationTimestampMs = 1_764_000_000_000L,
          expiresAtTimestampMs = 1_764_604_800_000L,
          effectiveNowMs = 1_764_605_000_000L,
          totalDurationMs = TrialConfig.PRODUCTION_TRIAL_DURATION_MS,
          remainingMs = 0L,
          elapsedMs = TrialConfig.PRODUCTION_TRIAL_DURATION_MS,
          progressFraction = 1f,
          isOneDayWarningWindow = false,
          shouldShowWarningPopup = false,
          dataDeletedAfterExpiry = false,
          clockTamperDetected = false,
        )

      composeTestRule.setContent {
        FuelDeskTheme {
          TrialExpirationScreen(
            snapshot = expiredBeforePurge,
            repository = repo,
            onDataPurged = {},
            onCloseApp = { closeClicked = true },
            onNotify = {},
          )
        }
      }

      composeTestRule.onNodeWithText("Your Free Trial Has Ended").assertIsDisplayed()
      composeTestRule.onNodeWithText("Thank you for trying Petrol Pump App.").assertIsDisplayed()
      composeTestRule.onNodeWithText("Contact the app owner to get the full version.").assertIsDisplayed()
      composeTestRule.onNodeWithTag("trial_expired_export_button").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("trial_expired_delete_button").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("trial_close_app_button").performScrollTo().assertIsDisplayed().performClick()
      assertTrue(closeClicked)
    } finally {
      db.close()
    }
  }

  @Test
  fun `TrialExpirationScreen hides export and delete actions after data has been purged`() {
    val db =
      Room.inMemoryDatabaseBuilder(context, FuelDeskDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    try {
      val repo = FuelDeskRepository(db.fuelDeskDao())
      val expiredAfterPurge =
        TrialSnapshot(
          status = TrialStatus.EXPIRED,
          activationTimestampMs = 1_764_000_000_000L,
          expiresAtTimestampMs = 1_764_604_800_000L,
          effectiveNowMs = 1_764_605_000_000L,
          totalDurationMs = TrialConfig.PRODUCTION_TRIAL_DURATION_MS,
          remainingMs = 0L,
          elapsedMs = TrialConfig.PRODUCTION_TRIAL_DURATION_MS,
          progressFraction = 1f,
          isOneDayWarningWindow = false,
          shouldShowWarningPopup = false,
          dataDeletedAfterExpiry = true,
          clockTamperDetected = false,
        )

      composeTestRule.setContent {
        FuelDeskTheme {
          TrialExpirationScreen(
            snapshot = expiredAfterPurge,
            repository = repo,
            onDataPurged = {},
            onCloseApp = {},
            onNotify = {},
          )
        }
      }

      composeTestRule.onNodeWithText("Your Free Trial Has Ended").assertIsDisplayed()
      composeTestRule.onNodeWithTag("trial_close_app_button").assertIsDisplayed()
      composeTestRule.onNodeWithTag("trial_expired_export_button").assertDoesNotExist()
      composeTestRule.onNodeWithTag("trial_expired_delete_button").assertDoesNotExist()
    } finally {
      db.close()
    }
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `MainActivity locks app on TrialExpirationScreen when trial is expired`() {
    runBlocking {
      val repo = (context as FuelDeskApplication).repository
      repo.initializeDefaults()
      repo.completeFirstTimeSetup(
        stationName = "Expired Station",
        petrolOpeningStock = 5000.0,
        dieselOpeningStock = 5000.0,
        petrolCapacity = 20000.0,
        dieselCapacity = 30000.0,
        petrolLowLimit = 1000.0,
        dieselLowLimit = 1000.0,
      )
    }
    // Seed an expired trial 8 days ago directly using FakeTrialTimeSource
    val eightDaysAgo = System.currentTimeMillis() - (8L * 24L * 60L * 60L * 1000L)
    val clock = FakeTrialTimeSource(wallMs = eightDaysAgo)
    TrialManager(context, clock)
    clock.advanceBy(8L * 24L * 60L * 60L * 1000L)
    TrialManager(context, clock).refresh()

    val scenario = ActivityScenario.launch(MainActivity::class.java)
    try {
      composeTestRule.waitUntil(timeoutMillis = 10_000L) {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeTestRule
          .onAllNodes(hasTestTag("trial_expiration_screen"))
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeTestRule.onNodeWithText("Your Free Trial Has Ended").assertIsDisplayed()
      composeTestRule.onNodeWithText("Today's Overview").assertDoesNotExist()
      composeTestRule.onNodeWithTag("setup_screen_root").assertDoesNotExist()
    } finally {
      scenario.close()
    }
  }
}
