package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FuelDeskDatabase
import com.example.data.model.AppSettingsEntity
import com.example.data.model.CreditDashboardSummary
import com.example.data.model.CreditRecordEntity
import com.example.data.model.CreditStatus
import com.example.data.model.ThemeMode
import com.example.data.model.resolveCreditCustomerKey
import com.example.data.repository.FuelDeskRepository
import com.example.ui.screens.CreditManagementScreen
import com.example.ui.theme.FuelDeskTheme
import com.example.util.BackupJsonSerializer
import com.example.util.CreditWhatsAppHelper
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RepeatCreditRobolectricTest {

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
  @Config(sdk = [36], qualifiers = "w412dp-h915dp")
  fun `Give Credit Again creates separate bills for same person isolates payments shows all bills in History and supports bill or combined WhatsApp`() =
    runTest {
      repository.initializeDefaults()
      val settings = AppSettingsEntity(stationName = "Highway Fuel", currencySymbol = "₹")

      composeTestRule.setContent {
        val summary by
          repository.creditDashboardSummaryFlow.collectAsStateWithLifecycle(
            initialValue = CreditDashboardSummary()
          )
        FuelDeskTheme(themeMode = ThemeMode.LIGHT) {
          CreditManagementScreen(
            summary = summary,
            settings = settings,
            onSaveCredit = { existing, name, phone, amount, dateMillis, desc ->
              runBlocking {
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
            },
            onSaveCreditDetails = {
              existing,
              name,
              phone,
              amount,
              dateMillis,
              desc,
              custKey,
              fuelType,
              qty,
              vehicle,
              notes,
              ->
              runBlocking {
                if (existing == null) {
                  repository.addCreditRecord(
                    CreditRecordEntity(
                      personName = name.trim(),
                      phoneNumber = phone.trim(),
                      creditAmount = amount,
                      creditDateMillis = dateMillis,
                      description = desc.trim(),
                      customerKey = custKey.trim(),
                      fuelType = fuelType.trim().uppercase(),
                      quantityLitres = qty,
                      vehicleNumber = vehicle.trim(),
                      notes = notes.trim(),
                    )
                  )
                } else {
                  repository.updateCreditRecord(
                    existing.copy(
                      personName = name.trim(),
                      phoneNumber = phone.trim(),
                      creditAmount = amount,
                      creditDateMillis = dateMillis,
                      description = desc.trim(),
                      customerKey = custKey.trim().ifBlank { existing.customerKey },
                      fuelType = fuelType.trim().uppercase(),
                      quantityLitres = qty,
                      vehicleNumber = vehicle.trim(),
                      notes = notes.trim(),
                    )
                  )
                }
              }
            },
            onDeleteCredit = { runBlocking { repository.deleteCreditRecord(it) } },
            onRecordPayment = { creditId, amount, dateMillis, note ->
              runBlocking { repository.recordCreditPayment(creditId, amount, dateMillis, note) }
            },
            onDeletePayment = { runBlocking { repository.deleteCreditPayment(it) } },
            onNotify = {},
            onNavigateBack = {},
          )
        }
      }

      composeTestRule.waitForIdle()

      // 1. Add Arif's 1st credit: ₹2,000
      composeTestRule.onNodeWithTag("credit_add_button").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("credit_person_name_input").performTextInput("Arif")
      composeTestRule.onNodeWithTag("credit_phone_input").performTextInput("9876543210")
      composeTestRule.onNodeWithTag("credit_amount_input").performTextInput("2000")
      composeTestRule.onNodeWithTag("credit_description_input").performTextInput("KL-07-AB-1111")
      composeTestRule.onNodeWithTag("save_credit_button").performScrollTo().performClick()
      composeTestRule.waitForIdle()

      val bill1 = repository.creditDashboardSummaryFlow.first().records.single()
      assertEquals("CR-0001", bill1.record.displayBillId())

      // Pay Bill 1 completely (₹2,000) -> Paid
      composeTestRule
        .onNodeWithTag("credit_list")
        .performScrollToNode(hasTestTag("credit_receive_btn_${bill1.record.id}"))
      composeTestRule.onNodeWithTag("credit_receive_btn_${bill1.record.id}").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("credit_payment_full_chip").performClick()
      composeTestRule.onNodeWithTag("save_credit_payment_button").performScrollTo().performClick()
      composeTestRule.waitForIdle()

      // 2. Click "Give Credit Again" on Bill 1 card -> auto-retrieves Arif & phone, enter ₹3,000 Petrol
      composeTestRule
        .onNodeWithTag("credit_list")
        .performScrollToNode(hasTestTag("credit_give_again_btn_${bill1.record.id}"))
      composeTestRule
        .onNodeWithTag("credit_give_again_btn_${bill1.record.id}")
        .assertIsDisplayed()
        .performClick()
      composeTestRule.waitForIdle()

      composeTestRule
        .onNodeWithTag("repeat_customer_summary_card")
        .assertIsDisplayed()
      composeTestRule
        .onNode(
          hasText("Arif", substring = true) and
            hasAnyAncestor(hasTestTag("repeat_customer_summary_card"))
        )
        .assertIsDisplayed()
      composeTestRule
        .onNode(
          hasText("Mobile: 9876543210", substring = true) and
            hasAnyAncestor(hasTestTag("repeat_customer_summary_card"))
        )
        .assertIsDisplayed()

      composeTestRule.onNodeWithTag("credit_amount_input").performTextInput("3000")
      composeTestRule.onNodeWithTag("credit_fuel_petrol").performScrollTo().performClick()
      composeTestRule.onNodeWithTag("credit_quantity_input").performScrollTo().performTextInput("28.5")
      composeTestRule.onNodeWithTag("credit_description_input").performScrollTo().performTextClearance()
      composeTestRule.onNodeWithTag("credit_description_input").performTextInput("KL-07-AB-2222")
      composeTestRule.onNodeWithTag("credit_notes_input").performScrollTo().performTextInput("Night refill")
      composeTestRule.onNodeWithTag("save_credit_button").performScrollTo().performClick()
      composeTestRule.waitForIdle()

      // 3. Click "Give Credit Again" a 2nd time -> enter ₹1,500 Diesel
      composeTestRule
        .onNodeWithTag("credit_list")
        .performScrollToNode(hasTestTag("credit_give_again_btn_${bill1.record.id}"))
      composeTestRule.onNodeWithTag("credit_give_again_btn_${bill1.record.id}").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("credit_amount_input").performTextInput("1500")
      composeTestRule.onNodeWithTag("credit_fuel_diesel").performScrollTo().performClick()
      composeTestRule.onNodeWithTag("save_credit_button").performScrollTo().performClick()
      composeTestRule.waitForIdle()

      val after3Bills = repository.creditDashboardSummaryFlow.first()
      assertEquals(3, after3Bills.records.size)
      assertEquals(1, after3Bills.personSummaries.size)
      assertEquals(6500.0, after3Bills.totalCreditGiven, 0.01)
      assertEquals(2000.0, after3Bills.totalPaymentsReceived, 0.01)
      assertEquals(4500.0, after3Bills.totalRemainingPending, 0.01)

      val bill2 = after3Bills.records.first { it.record.creditAmount == 3000.0 }
      val bill3 = after3Bills.records.first { it.record.creditAmount == 1500.0 }
      assertEquals(
        resolveCreditCustomerKey(bill1.record),
        resolveCreditCustomerKey(bill2.record),
      )
      assertEquals(
        resolveCreditCustomerKey(bill1.record),
        resolveCreditCustomerKey(bill3.record),
      )
      assertEquals("PETROL", bill2.record.fuelType)
      assertEquals(28.5, bill2.record.quantityLitres, 0.01)
      assertEquals("KL-07-AB-2222", bill2.record.vehicleNumber)
      assertEquals("Night refill", bill2.record.notes)

      // 4. Receive partial ₹1,000 ONLY on Bill #2 -> Bill #1 & Bill #3 remain untouched
      composeTestRule
        .onNodeWithTag("credit_list")
        .performScrollToNode(hasTestTag("credit_receive_btn_${bill2.record.id}"))
      composeTestRule.onNodeWithTag("credit_receive_btn_${bill2.record.id}").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("credit_payment_amount_input").performTextInput("1000")
      composeTestRule.onNodeWithTag("credit_payment_note_input").performTextInput("UPI partial")
      composeTestRule.onNodeWithTag("save_credit_payment_button").performScrollTo().performClick()
      composeTestRule.waitForIdle()

      val afterPartial = repository.creditDashboardSummaryFlow.first()
      assertEquals(6500.0, afterPartial.totalCreditGiven, 0.01)
      assertEquals(3000.0, afterPartial.totalPaymentsReceived, 0.01)
      assertEquals(3500.0, afterPartial.totalRemainingPending, 0.01)

      val b1After = afterPartial.records.first { it.record.id == bill1.record.id }
      val b2After = afterPartial.records.first { it.record.id == bill2.record.id }
      val b3After = afterPartial.records.first { it.record.id == bill3.record.id }
      assertEquals(CreditStatus.PAID, b1After.status)
      assertEquals(0.0, b1After.remainingAmount, 0.01)
      assertEquals(CreditStatus.PARTIALLY_PAID, b2After.status)
      assertEquals(2000.0, b2After.remainingAmount, 0.01)
      assertEquals(CreditStatus.PENDING, b3After.status)
      assertEquals(1500.0, b3After.remainingAmount, 0.01)

      // 5. Open History -> shows person totals & all 3 bills; clicking a bill switches payment history
      composeTestRule
        .onNodeWithTag("credit_list")
        .performScrollToNode(hasTestTag("credit_history_btn_${bill2.record.id}"))
      composeTestRule.onNodeWithTag("credit_history_btn_${bill2.record.id}").performClick()
      composeTestRule.waitForIdle()

      composeTestRule.onNodeWithTag("history_person_total_credit").assertTextContains("₹6,500")
      composeTestRule.onNodeWithTag("history_person_total_paid").assertTextContains("₹3,000")
      composeTestRule.onNodeWithTag("history_person_total_pending").assertTextContains("₹3,500")

      composeTestRule
        .onNodeWithTag("history_bill_item_${bill1.record.id}")
        .performScrollTo()
        .assertIsDisplayed()
      composeTestRule
        .onNodeWithTag("history_bill_item_${bill2.record.id}")
        .performScrollTo()
        .assertIsDisplayed()
      composeTestRule
        .onNodeWithTag("history_bill_item_${bill3.record.id}")
        .performScrollTo()
        .assertIsDisplayed()

      // Switch to Bill #1 -> shows CR-0001 payment history
      composeTestRule.onNodeWithTag("history_bill_item_${bill1.record.id}").performClick()
      composeTestRule.waitForIdle()
      composeTestRule
        .onNodeWithTag("history_selected_bill_header")
        .performScrollTo()
        .assertTextContains("CR-0001", substring = true)

      // Close sheet by pressing back and then verify WhatsApp choice dialog.
      composeTestRule.onNodeWithTag("history_bill_item_${bill2.record.id}").performScrollTo().performClick()
      composeTestRule.waitForIdle()
      composeTestRule
        .onNodeWithTag("history_selected_bill_header")
        .performScrollTo()
        .assertTextContains("CR-0002", substring = true)

      // Dismiss the History ModalBottomSheet via ComponentDialog back press (no Espresso dependency)
      composeTestRule.runOnUiThread {
        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.onBackPressed()
      }
      composeTestRule.waitForIdle()

      composeTestRule
        .onNodeWithTag("credit_list")
        .performScrollToNode(hasTestTag("credit_whatsapp_btn_${bill2.record.id}"))
      composeTestRule.onNodeWithTag("credit_whatsapp_btn_${bill2.record.id}").performClick()
      composeTestRule.waitForIdle()

      composeTestRule.onNodeWithTag("whatsapp_choice_dialog").assertIsDisplayed()
      composeTestRule.onNodeWithTag("whatsapp_choice_bill_btn").assertTextContains("₹2,000", substring = true)
      composeTestRule.onNodeWithTag("whatsapp_choice_combined_btn").assertTextContains("₹3,500", substring = true)
    }

  @Test
  fun `WhatsApp helper formats bill specific and combined Hinglish reminders accurately`() {
    val billMsg =
      CreditWhatsAppHelper.buildHinglishReminderMessage(
        personName = "Arif",
        remainingAmount = 2000.0,
        stationName = "Highway Fuel",
        billId = "CR-0002",
      )
    assertTrue(billMsg.contains("Namaste Arif ji"))
    assertTrue(billMsg.contains("₹2,000"))
    assertTrue(billMsg.contains("Bill CR-0002"))

    val combinedMsg =
      CreditWhatsAppHelper.buildHinglishReminderMessage(
        personName = "Arif",
        remainingAmount = 3500.0,
        stationName = "Highway Fuel",
        unpaidBillsCount = 2,
      )
    assertTrue(combinedMsg.contains("₹3,500"))
    assertTrue(combinedMsg.contains("2 pending bills total"))
  }

  @Test
  fun `JSON backup and restore preserves repeat credit bills metadata and person links`() =
    runTest {
      repository.initializeDefaults()
      val now = System.currentTimeMillis()
      val id1 =
        repository.addCreditRecord(
          CreditRecordEntity(
            personName = "Arif",
            phoneNumber = "9876543210",
            creditAmount = 2000.0,
            creditDateMillis = now,
            description = "Old vehicle",
            fuelType = "PETROL",
            quantityLitres = 19.5,
            vehicleNumber = "MH-12-AA-1111",
            notes = "First bill",
          )
        )
      repository.recordCreditPayment(id1, 2000.0, now + 1000L, "Cash")
      val id2 =
        repository.addCreditRecord(
          CreditRecordEntity(
            personName = "Arif",
            phoneNumber = "9876543210",
            creditAmount = 3000.0,
            creditDateMillis = now + 2000L,
            description = "Repeat bill",
            customerKey = resolveCreditCustomerKey(repository.creditDashboardSummaryFlow.first().records.first().record),
            fuelType = "DIESEL",
            quantityLitres = 32.0,
            vehicleNumber = "MH-12-AA-2222",
            notes = "Second bill",
          )
        )
      repository.recordCreditPayment(id2, 500.0, now + 3000L, "UPI")

      val backupJson = repository.exportBackupJson()
      val parsed = BackupJsonSerializer.deserialize(backupJson)
      assertEquals(2, parsed.creditRecords.size)

      repository.resetAllData()
      assertEquals(0, repository.creditDashboardSummaryFlow.first().totalRecordsCount)

      repository.restoreBackupJson(backupJson)
      val restored = repository.creditDashboardSummaryFlow.first()
      assertEquals(2, restored.totalRecordsCount)
      assertEquals(1, restored.personSummaries.size)
      assertEquals(5000.0, restored.totalCreditGiven, 0.01)
      assertEquals(2500.0, restored.totalPaymentsReceived, 0.01)
      assertEquals(2500.0, restored.totalRemainingPending, 0.01)

      val restoredSecond = restored.records.first { it.record.creditAmount == 3000.0 }.record
      assertEquals("DIESEL", restoredSecond.fuelType)
      assertEquals(32.0, restoredSecond.quantityLitres, 0.01)
      assertEquals("MH-12-AA-2222", restoredSecond.vehicleNumber)
      assertEquals("Second bill", restoredSecond.notes)
      assertTrue(restoredSecond.billNumber.startsWith("CR-"))
    }

  @Test
  fun `Room MIGRATION_8_9 adds repeat credit columns and backfills billNumber without losing existing records`() =
    runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbFile = File(context.cacheDir, "migration_v8_v9_test_${System.nanoTime()}.db")
      if (dbFile.exists()) dbFile.delete()

      val openHelper =
        FrameworkSQLiteOpenHelperFactory()
          .create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
              .name(dbFile.absolutePath)
              .callback(
                object : SupportSQLiteOpenHelper.Callback(7) {
                  override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS app_settings (id INTEGER NOT NULL PRIMARY KEY, stationName TEXT NOT NULL, currencySymbol TEXT NOT NULL, themeMode TEXT NOT NULL, setupCompleted INTEGER NOT NULL)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS fuel_tanks (fuelType TEXT NOT NULL PRIMARY KEY, capacityLitres REAL NOT NULL, openingStockLitres REAL NOT NULL, currentStockLitres REAL NOT NULL, lowStockLimitLitres REAL NOT NULL, defaultPricePerLitre REAL NOT NULL, lastUpdatedMillis INTEGER NOT NULL)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS fuel_sales (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, fuelType TEXT NOT NULL, litresSold REAL NOT NULL, totalAmount REAL NOT NULL, paymentMethod TEXT NOT NULL, timestampMillis INTEGER NOT NULL, note TEXT NOT NULL)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS fuel_deliveries (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, fuelType TEXT NOT NULL, litresReceived REAL NOT NULL, purchaseAmount REAL NOT NULL, timestampMillis INTEGER NOT NULL, note TEXT NOT NULL)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS stock_adjustments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, fuelType TEXT NOT NULL, previousStockLitres REAL NOT NULL, newStockLitres REAL NOT NULL, deltaLitres REAL NOT NULL, timestampMillis INTEGER NOT NULL, reason TEXT NOT NULL)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, category TEXT NOT NULL, amount REAL NOT NULL, paymentMethod TEXT NOT NULL, dateMillis INTEGER NOT NULL, description TEXT NOT NULL)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS employees (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, phone TEXT NOT NULL, role TEXT NOT NULL, salaryAmount REAL NOT NULL, salaryCycle TEXT NOT NULL, status TEXT NOT NULL, joinedDateMillis INTEGER NOT NULL, photoPath TEXT NOT NULL)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS daily_closings (dateKey TEXT NOT NULL PRIMARY KEY, dateMillis INTEGER NOT NULL, petrolOpening REAL NOT NULL, petrolReceived REAL NOT NULL, petrolSold REAL NOT NULL, petrolClosing REAL NOT NULL, dieselOpening REAL NOT NULL, dieselReceived REAL NOT NULL, dieselSold REAL NOT NULL, dieselClosing REAL NOT NULL, totalSalesAmount REAL NOT NULL, cashSales REAL NOT NULL, upiSales REAL NOT NULL, cardSales REAL NOT NULL, creditSales REAL NOT NULL, totalExpenses REAL NOT NULL, closedAtMillis INTEGER NOT NULL, note TEXT NOT NULL)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS fuel_margin_configs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, effectiveDateKey TEXT NOT NULL, effectiveFromMillis INTEGER NOT NULL, petrolMarginPerLitre REAL NOT NULL, dieselMarginPerLitre REAL NOT NULL, updatedAtMillis INTEGER NOT NULL, note TEXT NOT NULL)"
                    )
                    db.execSQL(
                      "CREATE UNIQUE INDEX IF NOT EXISTS index_fuel_margin_configs_effectiveDateKey ON fuel_margin_configs (effectiveDateKey)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS other_incomes (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, source TEXT NOT NULL, amount REAL NOT NULL, dateMillis INTEGER NOT NULL, note TEXT NOT NULL)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS credit_records (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, personName TEXT NOT NULL, phoneNumber TEXT NOT NULL, creditAmount REAL NOT NULL, creditDateMillis INTEGER NOT NULL, description TEXT NOT NULL, createdAtMillis INTEGER NOT NULL)"
                    )
                    db.execSQL(
                      "CREATE TABLE IF NOT EXISTS credit_payments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, creditRecordId INTEGER NOT NULL, amountPaid REAL NOT NULL, paymentDateMillis INTEGER NOT NULL, note TEXT NOT NULL, FOREIGN KEY(creditRecordId) REFERENCES credit_records(id) ON DELETE CASCADE)"
                    )
                    db.execSQL(
                      "CREATE INDEX IF NOT EXISTS index_credit_payments_creditRecordId ON credit_payments (creditRecordId)"
                    )
                  }

                  override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                }
              )
              .build()
          )

      val v7 = openHelper.writableDatabase
      v7.execSQL("INSERT INTO `app_settings` VALUES (1, 'V8 Station', '₹', 'LIGHT', 1)")
      v7.execSQL("INSERT INTO `fuel_tanks` VALUES ('PETROL', 20000, 5000, 5000, 2000, 100, 1000)")
      v7.execSQL("INSERT INTO `fuel_tanks` VALUES ('DIESEL', 30000, 8000, 8000, 3000, 90, 1000)")
      v7.execSQL(
        "INSERT INTO `credit_records` (`id`, `personName`, `phoneNumber`, `creditAmount`, `creditDateMillis`, `description`, `createdAtMillis`) VALUES (7, 'Legacy Arif', '9876543210', 4200.0, 1700000000000, 'Tractor fill', 1700000000000)"
      )
      v7.close()
      openHelper.close()

      val migratedDb =
        Room.databaseBuilder(context, FuelDeskDatabase::class.java, dbFile.absolutePath)
          .addMigrations(FuelDeskDatabase.MIGRATION_7_8, FuelDeskDatabase.MIGRATION_8_9)
          .allowMainThreadQueries()
          .build()
      try {
        val migratedRepo = FuelDeskRepository(migratedDb.fuelDeskDao())
        val summary = migratedRepo.creditDashboardSummaryFlow.first()
        assertEquals(1, summary.records.size)
        val migratedRecord = summary.records.single().record
        assertEquals("Legacy Arif", migratedRecord.personName)
        assertEquals("CR-0007", migratedRecord.billNumber)
        assertEquals(4200.0, summary.totalCreditGiven, 0.01)
      } finally {
        migratedDb.close()
        dbFile.delete()
      }
    }
}
