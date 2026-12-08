package com.example

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FuelDeskDatabase
import com.example.data.model.AppSettingsEntity
import com.example.data.model.CreditRecordEntity
import com.example.data.model.CreditStatus
import com.example.data.model.DashboardSummary
import com.example.data.model.FuelType
import com.example.data.model.PaymentSummary
import com.example.data.model.TankSummary
import com.example.data.model.ThemeMode
import com.example.data.repository.FuelDeskRepository
import com.example.ui.screens.CreditManagementScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.theme.FuelDeskTheme
import com.example.util.BackupJsonSerializer
import com.example.util.CreditReportExporter
import com.example.util.CreditWhatsAppHelper
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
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
class CreditManagementRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var db: FuelDeskDatabase
  private lateinit var repository: FuelDeskRepository

  @Before
  fun setup() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db =
      Room.inMemoryDatabaseBuilder(context, FuelDeskDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    repository = FuelDeskRepository(db.fuelDeskDao())
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `credit records and partial to full payments automatically calculate totals remaining balance and status`() =
    runTest {
      repository.initializeDefaults()
      val now = System.currentTimeMillis()

      val rajeshId =
        repository.addCreditRecord(
          CreditRecordEntity(
            personName = "Rajesh Sharma",
            phoneNumber = "9876543210",
            creditAmount = 5000.0,
            creditDateMillis = now,
            description = "Diesel Tractor",
          )
        )
      val vikramId =
        repository.addCreditRecord(
          CreditRecordEntity(
            personName = "Vikram Transport",
            phoneNumber = "9123456789",
            creditAmount = 12000.0,
            creditDateMillis = now,
            description = "Fleet Credit",
          )
        )

      var summary = repository.creditDashboardSummaryFlow.first()
      assertEquals(17000.0, summary.totalCreditGiven, 0.01)
      assertEquals(0.0, summary.totalPaymentsReceived, 0.01)
      assertEquals(17000.0, summary.totalRemainingPending, 0.01)
      assertEquals(2, summary.pendingCount)
      assertEquals(0, summary.partiallyPaidCount)
      assertEquals(0, summary.paidCount)

      // Partial payment of 2,000 on Rajesh
      repository.recordCreditPayment(
        creditRecordId = rajeshId,
        amountPaid = 2000.0,
        paymentDateMillis = now,
        note = "Cash part 1",
      )
      summary = repository.creditDashboardSummaryFlow.first()
      val rajeshPartial = summary.records.first { it.record.id == rajeshId }
      assertEquals(2000.0, rajeshPartial.amountPaid, 0.01)
      assertEquals(3000.0, rajeshPartial.remainingAmount, 0.01)
      assertEquals(CreditStatus.PARTIALLY_PAID, rajeshPartial.status)
      assertEquals(17000.0, summary.totalCreditGiven, 0.01)
      assertEquals(2000.0, summary.totalPaymentsReceived, 0.01)
      assertEquals(15000.0, summary.totalRemainingPending, 0.01)
      assertEquals(1, summary.pendingCount)
      assertEquals(1, summary.partiallyPaidCount)

      // Second payment clears Rajesh fully
      repository.recordCreditPayment(
        creditRecordId = rajeshId,
        amountPaid = 3000.0,
        paymentDateMillis = now + 1000L,
        note = "UPI final",
      )
      summary = repository.creditDashboardSummaryFlow.first()
      val rajeshPaid = summary.records.first { it.record.id == rajeshId }
      assertEquals(5000.0, rajeshPaid.amountPaid, 0.01)
      assertEquals(0.0, rajeshPaid.remainingAmount, 0.01)
      assertEquals(CreditStatus.PAID, rajeshPaid.status)
      assertEquals(5000.0, summary.totalPaymentsReceived, 0.01)
      assertEquals(12000.0, summary.totalRemainingPending, 0.01)
      assertEquals(1, summary.paidCount)

      // Overpayment above remaining balance is rejected
      var overpaymentError: Throwable? = null
      try {
        repository.recordCreditPayment(
          creditRecordId = vikramId,
          amountPaid = 15000.0,
          paymentDateMillis = now,
          note = "Too much",
        )
      } catch (t: Throwable) {
        overpaymentError = t
      }
      assertTrue(overpaymentError is IllegalArgumentException)

      // Deleting the final payment restores Partially Paid status and remaining balance
      val finalPayment = rajeshPaid.payments.first { it.note == "UPI final" }
      repository.deleteCreditPayment(finalPayment)
      summary = repository.creditDashboardSummaryFlow.first()
      val rajeshRestored = summary.records.first { it.record.id == rajeshId }
      assertEquals(CreditStatus.PARTIALLY_PAID, rajeshRestored.status)
      assertEquals(3000.0, rajeshRestored.remainingAmount, 0.01)
      assertEquals(15000.0, summary.totalRemainingPending, 0.01)
    }

  @Test
  fun `Room MIGRATION_6_7 creates credit_records and credit_payments tables preserving existing v6 data`() =
    runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbFile = File(context.cacheDir, "migration_v6_v7_test_${System.nanoTime()}.db")
      if (dbFile.exists()) dbFile.delete()

      val now = System.currentTimeMillis()
      val helperConfig =
        SupportSQLiteOpenHelper.Configuration.builder(context)
          .name(dbFile.absolutePath)
          .callback(
            object : SupportSQLiteOpenHelper.Callback(6) {
              override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `app_settings` (`id` INTEGER NOT NULL, `stationName` TEXT NOT NULL, `currencySymbol` TEXT NOT NULL, `themeMode` TEXT NOT NULL, `setupCompleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `fuel_tanks` (`fuelType` TEXT NOT NULL, `capacityLitres` REAL NOT NULL, `openingStockLitres` REAL NOT NULL, `currentStockLitres` REAL NOT NULL, `lowStockLimitLitres` REAL NOT NULL, `defaultPricePerLitre` REAL NOT NULL, `lastUpdatedMillis` INTEGER NOT NULL, PRIMARY KEY(`fuelType`))"
                )
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `fuel_sales` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fuelType` TEXT NOT NULL, `litresSold` REAL NOT NULL, `totalAmount` REAL NOT NULL, `paymentMethod` TEXT NOT NULL, `timestampMillis` INTEGER NOT NULL, `note` TEXT NOT NULL)"
                )
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `fuel_deliveries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fuelType` TEXT NOT NULL, `litresReceived` REAL NOT NULL, `purchaseAmount` REAL NOT NULL, `timestampMillis` INTEGER NOT NULL, `note` TEXT NOT NULL)"
                )
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `stock_adjustments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fuelType` TEXT NOT NULL, `previousStockLitres` REAL NOT NULL, `newStockLitres` REAL NOT NULL, `deltaLitres` REAL NOT NULL, `timestampMillis` INTEGER NOT NULL, `reason` TEXT NOT NULL)"
                )
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `category` TEXT NOT NULL, `amount` REAL NOT NULL, `paymentMethod` TEXT NOT NULL, `dateMillis` INTEGER NOT NULL, `description` TEXT NOT NULL)"
                )
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `employees` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL, `role` TEXT NOT NULL, `salaryAmount` REAL NOT NULL, `salaryCycle` TEXT NOT NULL, `status` TEXT NOT NULL, `photoPath` TEXT NOT NULL, `joinedDateMillis` INTEGER NOT NULL)"
                )
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `daily_closings` (`dateKey` TEXT NOT NULL, `dateMillis` INTEGER NOT NULL, `petrolOpening` REAL NOT NULL, `petrolReceived` REAL NOT NULL, `petrolSold` REAL NOT NULL, `petrolClosing` REAL NOT NULL, `dieselOpening` REAL NOT NULL, `dieselReceived` REAL NOT NULL, `dieselSold` REAL NOT NULL, `dieselClosing` REAL NOT NULL, `totalSalesAmount` REAL NOT NULL, `cashSales` REAL NOT NULL, `upiSales` REAL NOT NULL, `cardSales` REAL NOT NULL, `creditSales` REAL NOT NULL, `totalExpenses` REAL NOT NULL, `closedAtMillis` INTEGER NOT NULL, `note` TEXT NOT NULL, PRIMARY KEY(`dateKey`))"
                )
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `fuel_margin_configs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `effectiveDateKey` TEXT NOT NULL, `effectiveFromMillis` INTEGER NOT NULL, `petrolMarginPerLitre` REAL NOT NULL, `dieselMarginPerLitre` REAL NOT NULL, `updatedAtMillis` INTEGER NOT NULL, `note` TEXT NOT NULL)"
                )
                db.execSQL(
                  "CREATE UNIQUE INDEX IF NOT EXISTS `index_fuel_margin_configs_effectiveDateKey` ON `fuel_margin_configs` (`effectiveDateKey`)"
                )
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `other_incomes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `source` TEXT NOT NULL, `amount` REAL NOT NULL, `dateMillis` INTEGER NOT NULL, `note` TEXT NOT NULL)"
                )
              }

              override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            }
          )
          .build()

      val v6Helper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
      val writable = v6Helper.writableDatabase
      writable.execSQL("INSERT INTO `app_settings` VALUES (1, 'V6 Highway Pump', '₹', 'DARK', 1)")
      writable.execSQL(
        "INSERT INTO `fuel_tanks` VALUES ('PETROL', 20000.0, 5000.0, 5000.0, 2000.0, 100.0, $now)"
      )
      writable.execSQL(
        "INSERT INTO `fuel_tanks` VALUES ('DIESEL', 30000.0, 8000.0, 8000.0, 3000.0, 90.0, $now)"
      )
      v6Helper.close()

      val migratedDb =
        Room.databaseBuilder(context, FuelDeskDatabase::class.java, dbFile.absolutePath)
          .addMigrations(
            FuelDeskDatabase.MIGRATION_6_7,
            FuelDeskDatabase.MIGRATION_7_8,
            FuelDeskDatabase.MIGRATION_8_9,
          )
          .allowMainThreadQueries()
          .build()
      try {
        val migratedRepo = FuelDeskRepository(migratedDb.fuelDeskDao())
        assertEquals("V6 Highway Pump", migratedRepo.settingsFlow.first().stationName)

        val creditId =
          migratedRepo.addCreditRecord(
            CreditRecordEntity(
              personName = "Migrated Customer",
              phoneNumber = "9988776655",
              creditAmount = 3500.0,
              creditDateMillis = now,
              description = "Tractor Fuel",
            )
          )
        migratedRepo.recordCreditPayment(creditId, 1500.0, now, "Cash")
        val creditSummary = migratedRepo.creditDashboardSummaryFlow.first()
        assertEquals(3500.0, creditSummary.totalCreditGiven, 0.01)
        assertEquals(1500.0, creditSummary.totalPaymentsReceived, 0.01)
        assertEquals(2000.0, creditSummary.totalRemainingPending, 0.01)
      } finally {
        migratedDb.close()
        dbFile.delete()
      }
    }

  @Test
  fun `BackupJsonSerializer v5 preserves credit records and payments and accepts v4 backups`() =
    runTest {
      repository.initializeDefaults()
      val now = System.currentTimeMillis()
      val creditId =
        repository.addCreditRecord(
          CreditRecordEntity(
            personName = "Anita Logistics",
            phoneNumber = "9811122233",
            creditAmount = 9000.0,
            creditDateMillis = now,
            description = "Truck diesel",
          )
        )
      repository.recordCreditPayment(creditId, 4000.0, now, "UPI transfer")

      val jsonV5 = repository.exportBackupJson()
      val parsedV5 = BackupJsonSerializer.deserialize(jsonV5)
      assertEquals(1, parsedV5.creditRecords.size)
      assertEquals(1, parsedV5.creditPayments.size)

      repository.resetAllData()
      assertEquals(0, repository.creditDashboardSummaryFlow.first().totalRecordsCount)

      repository.restoreBackupJson(jsonV5)
      val restored = repository.creditDashboardSummaryFlow.first()
      assertEquals(9000.0, restored.totalCreditGiven, 0.01)
      assertEquals(4000.0, restored.totalPaymentsReceived, 0.01)
      assertEquals(5000.0, restored.totalRemainingPending, 0.01)
      assertEquals("Anita Logistics", restored.records.first().record.personName)

      // V4 backup without creditRecords/creditPayments restores cleanly
      val v4Json =
        """
        {
          "schemaVersion": 4,
          "exportedAtMillis": $now,
          "settings": { "stationName": "Old V4 Station", "currencySymbol": "₹", "themeMode": "LIGHT", "setupCompleted": true },
          "tanks": [
            { "fuelType": "PETROL", "capacityLitres": 20000.0, "openingStockLitres": 5000.0, "currentStockLitres": 5000.0, "lowStockLimitLitres": 2000.0, "defaultPricePerLitre": 100.0, "lastUpdatedMillis": $now },
            { "fuelType": "DIESEL", "capacityLitres": 30000.0, "openingStockLitres": 8000.0, "currentStockLitres": 8000.0, "lowStockLimitLitres": 3000.0, "defaultPricePerLitre": 90.0, "lastUpdatedMillis": $now }
          ],
          "sales": [],
          "deliveries": [],
          "adjustments": [],
          "expenses": [],
          "employees": [],
          "closings": []
        }
        """.trimIndent()
      repository.restoreBackupJson(v4Json)
      assertEquals("Old V4 Station", repository.settingsFlow.first().stationName)
      assertEquals(0, repository.creditDashboardSummaryFlow.first().totalRecordsCount)
    }

  @Test
  fun `CreditWhatsAppHelper formats phone numbers builds Hinglish reminder and launches WhatsApp URI`() {
    assertEquals("919876543210", CreditWhatsAppHelper.formatWhatsAppPhoneNumber("9876543210"))
    assertEquals("919876543210", CreditWhatsAppHelper.formatWhatsAppPhoneNumber("09876543210"))
    assertEquals("919876543210", CreditWhatsAppHelper.formatWhatsAppPhoneNumber("+91 98765-43210"))
    assertNull(CreditWhatsAppHelper.formatWhatsAppPhoneNumber(""))
    assertNull(CreditWhatsAppHelper.formatWhatsAppPhoneNumber("123"))

    val msg =
      CreditWhatsAppHelper.buildHinglishReminderMessage(
        personName = "Ramesh",
        remainingAmount = 2500.0,
        stationName = "Highway Pump",
      )
    assertTrue(msg.contains("Namaste Ramesh ji"))
    assertTrue(msg.contains("Highway Pump"))
    assertTrue(msg.contains("₹2,500"))
    assertTrue(msg.contains("baki hai"))

    val uriWithPhone = CreditWhatsAppHelper.buildWhatsAppUri("9876543210", msg)
    assertEquals("https", uriWithPhone.scheme)
    assertEquals("wa.me", uriWithPhone.host)
    assertEquals("/919876543210", uriWithPhone.path)
    assertNotNull(uriWithPhone.getQueryParameter("text"))

    val uriWithoutPhone = CreditWhatsAppHelper.buildWhatsAppUri("", msg)
    assertEquals("/", uriWithoutPhone.path)
  }

  @Test
  @Config(sdk = [36], shadows = [ExampleRobolectricTest.TestShadowPdfDocument::class])
  fun `CreditReportExporter generates multi-sheet xlsx and valid pdf report`() =
    runTest {
      repository.initializeDefaults()
      val now = System.currentTimeMillis()
      val id1 =
        repository.addCreditRecord(
          CreditRecordEntity(
            personName = "Suresh Patel",
            phoneNumber = "9876500001",
            creditAmount = 7500.0,
            creditDateMillis = now,
            description = "Tractor refill",
          )
        )
      repository.recordCreditPayment(id1, 2500.0, now, "UPI GPay")

      val summary = repository.creditDashboardSummaryFlow.first()
      val settings = AppSettingsEntity(stationName = "Shree Ganesh Pump", currencySymbol = "₹")

      val xlsxOut = ByteArrayOutputStream()
      CreditReportExporter.writeCreditExcel(summary, settings, xlsxOut)
      val xlsxBytes = xlsxOut.toByteArray()
      assertTrue(xlsxBytes.isNotEmpty())

      val entries = mutableMapOf<String, String>()
      ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }
      val sheet1 = entries["xl/worksheets/sheet1.xml"] ?: ""
      val sheet2 = entries["xl/worksheets/sheet2.xml"] ?: ""
      assertTrue(sheet1.contains("Shree Ganesh Pump"))
      assertTrue(sheet1.contains("CREDIT DASHBOARD SUMMARY"))
      assertTrue(sheet1.contains("Suresh Patel"))
      assertTrue(sheet1.contains("Partially Paid"))
      assertTrue(sheet2.contains("Suresh Patel"))
      assertTrue(sheet2.contains("UPI GPay"))

      ExampleRobolectricTest.TestShadowPdfDocument.drawnTexts.clear()
      val pdfOut = ByteArrayOutputStream()
      CreditReportExporter.writeCreditPdf(summary, settings, pdfOut)
      val pdfBytes = pdfOut.toByteArray()
      assertTrue(pdfBytes.toString(Charsets.US_ASCII).startsWith("%PDF-"))
      val drawn = ExampleRobolectricTest.TestShadowPdfDocument.drawnTexts
      assertTrue(drawn.any { it.contains("Credit Management Report") })
      assertTrue(drawn.any { it.contains("Suresh Patel") })
    }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `CreditManagementScreen displays totals adds credit receives partial payment and shows WhatsApp action`() =
    runTest {
      repository.initializeDefaults()
      val settings = AppSettingsEntity(stationName = "Sunrise Fuel", currencySymbol = "₹")

      composeTestRule.setContent {
        val summary by
          repository.creditDashboardSummaryFlow.collectAsStateWithLifecycle(
            initialValue =
              com.example.data.model.CreditDashboardSummary(
                totalCreditGiven = 0.0,
                totalPaymentsReceived = 0.0,
                totalRemainingPending = 0.0,
                pendingCount = 0,
                partiallyPaidCount = 0,
                paidCount = 0,
                records = emptyList(),
                allPaymentHistory = emptyList(),
              )
          )
        var triggerSave by mutableStateOf<CreditRecordEntity?>(null)
        FuelDeskTheme(themeMode = ThemeMode.LIGHT) {
          CreditManagementScreen(
            summary = summary,
            settings = settings,
            onSaveCredit = { existing, name, phone, amount, dateMillis, desc ->
              kotlinx.coroutines.MainScope().let {
                kotlinx.coroutines.runBlocking {
                  if (existing == null) {
                    repository.addCreditRecord(
                      CreditRecordEntity(
                        personName = name.trim(),
                        phoneNumber = phone.trim(),
                        creditAmount = amount,
                        creditDateMillis = dateMillis,
                        description = desc.trim(),
                      )
                    )
                  }
                }
              }
            },
            onDeleteCredit = {
              kotlinx.coroutines.runBlocking { repository.deleteCreditRecord(it) }
            },
            onRecordPayment = { id, amount, dateMillis, note ->
              kotlinx.coroutines.runBlocking {
                repository.recordCreditPayment(id, amount, dateMillis, note)
              }
            },
            onDeletePayment = {
              kotlinx.coroutines.runBlocking { repository.deleteCreditPayment(it) }
            },
            onNotify = {},
            onNavigateBack = {},
          )
        }
      }

      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithText("Credit Management").assertIsDisplayed()
      composeTestRule.onNodeWithTag("credit_total_pending_text").assertTextContains("₹0")

      // Open Add New Credit sheet
      composeTestRule.onNodeWithTag("credit_add_button").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("credit_person_name_input").performTextInput("Mahesh Yadav")
      composeTestRule.onNodeWithTag("credit_phone_input").performTextInput("9876543210")
      composeTestRule.onNodeWithTag("credit_amount_input").performTextInput("5000")
      composeTestRule.onNodeWithTag("credit_description_input").performTextInput("Truck Diesel")
      composeTestRule.onNodeWithTag("save_credit_button").performScrollTo().performClick()
      composeTestRule.waitForIdle()

      val inserted = repository.creditDashboardSummaryFlow.first().records.first()
      assertEquals("Mahesh Yadav", inserted.record.personName)
      composeTestRule.onNodeWithTag("credit_total_pending_text").assertTextContains("₹5,000")
      composeTestRule.onNodeWithTag("credit_total_given_text").assertTextContains("₹5,000")

      composeTestRule
        .onNodeWithTag("credit_list")
        .performScrollToNode(hasTestTag("credit_card_${inserted.record.id}"))
      composeTestRule.onNodeWithTag("credit_status_badge_${inserted.record.id}").assertTextContains("Pending")
      composeTestRule.onNodeWithTag("credit_whatsapp_btn_${inserted.record.id}").assertIsDisplayed()

      // Receive partial payment of 2,000
      composeTestRule.onNodeWithTag("credit_receive_btn_${inserted.record.id}").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("credit_payment_amount_input").performTextInput("2000")
      composeTestRule.onNodeWithTag("credit_payment_note_input").performTextInput("Cash part")
      composeTestRule.onNodeWithTag("save_credit_payment_button").performScrollTo().performClick()
      composeTestRule.waitForIdle()

      composeTestRule
        .onNodeWithTag("credit_list")
        .performScrollToNode(hasTestTag("credit_total_pending_text"))
      composeTestRule.onNodeWithTag("credit_total_pending_text").assertTextContains("₹3,000")
      composeTestRule.onNodeWithTag("credit_total_received_text").assertTextContains("₹2,000")

      composeTestRule
        .onNodeWithTag("credit_list")
        .performScrollToNode(hasTestTag("credit_card_${inserted.record.id}"))
      composeTestRule
        .onNodeWithTag("credit_status_badge_${inserted.record.id}")
        .assertTextContains("Partially Paid")

      // Receive remaining 3,000 -> Paid, Receive & WhatsApp buttons disappear
      composeTestRule.onNodeWithTag("credit_receive_btn_${inserted.record.id}").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("credit_payment_full_chip").performClick()
      composeTestRule.onNodeWithTag("save_credit_payment_button").performScrollTo().performClick()
      composeTestRule.waitForIdle()

      composeTestRule
        .onNodeWithTag("credit_list")
        .performScrollToNode(hasTestTag("credit_total_pending_text"))
      composeTestRule.onNodeWithTag("credit_total_pending_text").assertTextContains("₹0")
      composeTestRule.onNodeWithTag("credit_total_received_text").assertTextContains("₹5,000")

      composeTestRule
        .onNodeWithTag("credit_list")
        .performScrollToNode(hasTestTag("credit_card_${inserted.record.id}"))
      composeTestRule.onNodeWithTag("credit_status_badge_${inserted.record.id}").assertTextContains("Paid")
      composeTestRule.onNodeWithTag("credit_whatsapp_btn_${inserted.record.id}").assertDoesNotExist()
      composeTestRule.onNodeWithTag("credit_receive_btn_${inserted.record.id}").assertDoesNotExist()
    }

  @Test
  @Config(sdk = [36], qualifiers = "w320dp-h640dp")
  fun `Dashboard Credit entry points and More Credit Management card trigger navigation on compact width`() {
    var creditClicks = 0
    val dummyPetrol =
      TankSummary(
        fuelType = FuelType.PETROL,
        capacityLitres = 20000.0,
        baseOpeningStockLitres = 5000.0,
        currentStockLitres = 5000.0,
        totalReceivedLitres = 0.0,
        totalSoldLitres = 0.0,
        openingStockToday = 5000.0,
        receivedToday = 0.0,
        soldToday = 0.0,
        adjustmentsToday = 0.0,
        lowStockLimitLitres = 1000.0,
        defaultPricePerLitre = 100.0,
      )
    val dummyDiesel = dummyPetrol.copy(fuelType = FuelType.DIESEL)
    val dashboardSummary =
      DashboardSummary(
        settings = AppSettingsEntity(stationName = "Compact Station"),
        petrolTank = dummyPetrol,
        dieselTank = dummyDiesel,
        todayPetrolSalesAmount = 1000.0,
        todayPetrolLitresSold = 10.0,
        todayDieselSalesAmount = 0.0,
        todayDieselLitresSold = 0.0,
        todayTotalSalesAmount = 1000.0,
        todayTotalLitresSold = 10.0,
        todayExpensesAmount = 0.0,
        todayCashSalesAmount = 500.0,
        todayCashExpensesAmount = 0.0,
        todayCashBalance = 500.0,
        todayPaymentSummary = PaymentSummary(cashAmount = 500.0, creditAmount = 500.0),
        lowStockAlerts = emptyList(),
        recentSales = emptyList(),
      )

    var showMore by mutableStateOf(false)
    composeTestRule.setContent {
      FuelDeskTheme(themeMode = ThemeMode.LIGHT) {
        if (!showMore) {
          DashboardScreen(
            summary = dashboardSummary,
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
            onOpenCreditManagement = { creditClicks++ },
          )
        } else {
          MoreScreen(
            settings = dashboardSummary.settings,
            activeEmployeeCount = 2,
            totalEmployeeCount = 2,
            savedClosingsCount = 1,
            onOpenDailyClosing = {},
            onOpenReports = {},
            onOpenProfitCalculator = {},
            onOpenEmployees = {},
            onOpenTankConfig = {},
            onOpenSettings = {},
            pendingCreditCount = 2,
            pendingCreditAmount = 4500.0,
            onOpenCreditManagement = { creditClicks++ },
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("dashboard_list")
      .performScrollToNode(hasTestTag("qa_credit"))
    composeTestRule.onNodeWithTag("qa_credit").assertIsDisplayed().performClick()
    assertEquals(1, creditClicks)

    composeTestRule
      .onNodeWithTag("dashboard_list")
      .performScrollToNode(hasTestTag("payment_mix_credit_button"))
    composeTestRule.onNodeWithTag("payment_mix_credit_button").assertIsDisplayed().performClick()
    assertEquals(2, creditClicks)

    composeTestRule.runOnUiThread { showMore = true }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("more_credit_management").assertIsDisplayed().performClick()
    assertEquals(3, creditClicks)
  }
}
