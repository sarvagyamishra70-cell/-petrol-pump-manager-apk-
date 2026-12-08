package com.example

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FuelDeskDatabase
import com.example.data.model.EmployeeEntity
import com.example.data.model.EmployeeStatus
import com.example.data.model.ExpenseEntity
import com.example.data.model.FuelDeliveryEntity
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelType
import com.example.data.model.OtherIncomeEntity
import com.example.data.model.PaymentMethod
import com.example.data.model.ProfitPeriodFilter
import com.example.data.model.ReportPeriod
import com.example.data.model.ThemeMode
import com.example.data.repository.FuelDeskRepository
import com.example.util.BackupJsonSerializer
import com.example.util.DateTimeUtils
import com.example.util.FormatUtils
import com.example.util.WorkerPhotoUtils
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipInputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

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
  fun `app name is Petrol Pump Manager`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Petrol Pump Manager", appName)
  }

  @Test
  fun `delivery and sales accurately update tank stock and dashboard summary`() = runTest {
    repository.initializeDefaults()
    val now = System.currentTimeMillis()

    // Initial manual reading: 10000 L Petrol, 15000 L Diesel
    repository.updateManualStock(FuelType.PETROL, 10000.0, "Opening dip")
    repository.updateManualStock(FuelType.DIESEL, 15000.0, "Opening dip")

    // Delivery: +5000 L Petrol
    repository.recordDelivery(
      FuelDeliveryEntity(
        fuelType = FuelType.PETROL,
        litresReceived = 5000.0,
        purchaseAmount = 480000.0,
        timestampMillis = now,
      )
    )

    // Sales: 250 L Petrol (Cash), 400 L Diesel (UPI)
    repository.recordSale(
      FuelSaleEntity(
        fuelType = FuelType.PETROL,
        litresSold = 250.0,
        totalAmount = 26000.0,
        paymentMethod = PaymentMethod.CASH,
        timestampMillis = now,
      )
    )
    repository.recordSale(
      FuelSaleEntity(
        fuelType = FuelType.DIESEL,
        litresSold = 400.0,
        totalAmount = 36800.0,
        paymentMethod = PaymentMethod.UPI,
        timestampMillis = now,
      )
    )

    // Cash expense: 1500
    repository.addExpense(
      ExpenseEntity(
        category = "Electricity",
        amount = 1500.0,
        paymentMethod = PaymentMethod.CASH,
        dateMillis = now,
      )
    )

    val dashboard = repository.dashboardSummaryFlow.first()
    assertEquals(14750.0, dashboard.petrolTank.currentStockLitres, 0.01)
    assertEquals(14600.0, dashboard.dieselTank.currentStockLitres, 0.01)
    assertEquals(26000.0, dashboard.todayPetrolSalesAmount, 0.01)
    assertEquals(36800.0, dashboard.todayDieselSalesAmount, 0.01)
    assertEquals(62800.0, dashboard.todayTotalSalesAmount, 0.01)
    assertEquals(650.0, dashboard.todayTotalLitresSold, 0.01)
    assertEquals(1500.0, dashboard.todayExpensesAmount, 0.01)
    assertEquals(24500.0, dashboard.todayCashBalance, 0.01)

    // Daily closing reconciliation
    val closing = repository.observeDailyClosing(now).first()
    assertEquals(5000.0, closing.petrolReceived, 0.01)
    assertEquals(250.0, closing.petrolSold, 0.01)
    assertEquals(14750.0, closing.petrolClosing, 0.01)
    assertEquals(26000.0, closing.paymentSummary.cashAmount, 0.01)
    assertEquals(36800.0, closing.paymentSummary.upiAmount, 0.01)

    // Backup & Restore round-trip
    repository.addEmployee(
      EmployeeEntity(
        name = "Ramesh Kumar",
        phone = "9876543210",
        role = "Pump Attendant",
        salaryAmount = 14000.0,
        status = EmployeeStatus.ACTIVE,
      )
    )
    val backupJson = repository.exportBackupJson()
    repository.resetAllData()
    assertEquals(0.0, repository.dashboardSummaryFlow.first().todayTotalSalesAmount, 0.01)

    repository.restoreBackupJson(backupJson)
    val restoredDashboard = repository.dashboardSummaryFlow.first()
    assertEquals(62800.0, restoredDashboard.todayTotalSalesAmount, 0.01)
    assertEquals(14750.0, restoredDashboard.petrolTank.currentStockLitres, 0.01)
    assertEquals(1, repository.employeesFlow.first().size)

    // Report CSV generation check
    val report =
      repository.observeReport(ReportPeriod.DAILY, now, now).first()
    val csv = repository.buildReportCsv(report, restoredDashboard.settings)
    assertTrue(csv.contains("Petrol Sold (L),250"))
  }

  @Test
  fun `indian number formatting uses INR symbol and lakh crore grouping`() {
    assertEquals("₹0", com.example.util.FormatUtils.formatCurrency(0.0))
    assertEquals("₹999", com.example.util.FormatUtils.formatCurrency(999.0))
    assertEquals("₹1,250", com.example.util.FormatUtils.formatCurrency(1250.0))
    assertEquals("₹1,00,000", com.example.util.FormatUtils.formatCurrency(100000.0))
    assertEquals("₹12,34,567.50", com.example.util.FormatUtils.formatCurrency(1234567.5, "$"))
    assertEquals("-₹1,00,000", com.example.util.FormatUtils.formatCurrency(-100000.0))
    assertEquals("1,00,000 L", com.example.util.FormatUtils.formatLitres(100000.0))
  }

  @Test
  fun `worker photo crops persists and round-trips through database and backup`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    repository.initializeDefaults()

    val sourceBitmap = android.graphics.Bitmap.createBitmap(400, 300, android.graphics.Bitmap.Config.ARGB_8888)
    val cachedPath =
      com.example.util.WorkerPhotoUtils.saveCroppedSquareBitmapToCache(
        context = context,
        source = sourceBitmap,
        cropRect = android.graphics.RectF(50f, 25f, 300f, 275f),
      )
    sourceBitmap.recycle()
    assertTrue(!cachedPath.isNullOrBlank())

    val savedPath =
      com.example.util.WorkerPhotoUtils.persistWorkerPhoto(
        context = context,
        selectedPath = cachedPath!!,
        previousSavedPath = "",
      )
    assertTrue(com.example.util.WorkerPhotoUtils.existingPhotoFile(savedPath) != null)

    repository.addEmployee(
      EmployeeEntity(
        name = "Suresh Verma",
        phone = "9988776655",
        role = "Pump Attendant",
        salaryAmount = 15000.0,
        status = EmployeeStatus.ACTIVE,
        photoPath = savedPath,
      )
    )

    val employees = repository.employeesFlow.first()
    assertEquals(1, employees.size)
    assertEquals(savedPath, employees.first().photoPath)

    val backupJson = repository.exportBackupJson()
    repository.resetAllData()
    repository.restoreBackupJson(backupJson)

    val restoredEmployees = repository.employeesFlow.first()
    assertEquals(1, restoredEmployees.size)
    assertEquals(savedPath, restoredEmployees.first().photoPath)

    com.example.util.WorkerPhotoUtils.deleteWorkerPhotoFile(context, savedPath)
    assertEquals(null, com.example.util.WorkerPhotoUtils.existingPhotoFile(savedPath))
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun `loadOrientedSampledBitmap loads gallery content URI with single-open non-seekable stream and crops`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val jpegBytes = createSampleJpegBytes(width = 800, height = 600)
    val galleryUri = Uri.parse("content://com.example.test.picker/media/42")

    // Simulate a Photo Picker / cloud provider whose stream does not support mark/reset
    val openCount = AtomicInteger(0)
    val shadowResolver = Shadows.shadowOf(context.contentResolver)
    shadowResolver.registerInputStream(
      galleryUri,
      object : ByteArrayInputStream(jpegBytes) {
        init {
          openCount.incrementAndGet()
        }

        override fun markSupported(): Boolean = false

        override fun reset() {
          throw UnsupportedOperationException("Non-seekable stream")
        }
      },
    )

    val loaded = com.example.util.WorkerPhotoUtils.loadOrientedSampledBitmap(context, galleryUri)
    assertNotNull("Expected gallery content:// URI to decode reliably", loaded)
    assertEquals(800, loaded!!.width)
    assertEquals(600, loaded.height)
    assertTrue(loaded.config != Bitmap.Config.HARDWARE)
    assertTrue("Stream should only need a single open", openCount.get() <= 1)

    val croppedPath =
      com.example.util.WorkerPhotoUtils.saveCroppedSquareBitmapToCache(
        context = context,
        source = loaded,
        cropRect = RectF(100f, 50f, 700f, 550f),
      )
    loaded.recycle()
    assertNotNull(croppedPath)

    val persisted =
      com.example.util.WorkerPhotoUtils.persistWorkerPhoto(
        context = context,
        selectedPath = croppedPath!!,
        previousSavedPath = "",
      )
    assertNotNull(com.example.util.WorkerPhotoUtils.existingPhotoFile(persisted))
    com.example.util.WorkerPhotoUtils.deleteWorkerPhotoFile(context, persisted)
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun `loadOrientedSampledBitmap loads FileProvider camera URI and AssetFileDescriptor content URI`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // 1. Camera flow via FileProvider URI
    val (cameraUri, cameraFile) = com.example.util.WorkerPhotoUtils.createTempCameraPhotoUri(context)
    val jpegBytes = createSampleJpegBytes(width = 2000, height = 1000)
    FileOutputStream(cameraFile).use { it.write(jpegBytes) }

    val loadedCamera =
      com.example.util.WorkerPhotoUtils.loadOrientedSampledBitmap(
        context = context,
        uri = cameraUri,
        maxDimensionPx = 1000,
      )
    assertNotNull("Expected FileProvider camera URI to decode reliably", loadedCamera)
    assertTrue(loadedCamera!!.width <= 1000)
    assertTrue(loadedCamera.height <= 1000)
    loadedCamera.recycle()
    cameraFile.delete()

    // 2. ContentProvider returning ParcelFileDescriptor (no registerInputStream)
    val authority = "com.example.test.afdpicker"
    Robolectric.buildContentProvider(TestImageContentProvider::class.java).create(authority)
    TestImageContentProvider.payload = jpegBytes
    val providerUri = Uri.parse("content://$authority/image/1")

    val loadedFromProvider =
      com.example.util.WorkerPhotoUtils.loadOrientedSampledBitmap(context, providerUri)
    assertNotNull("Expected ContentProvider PFD/AFD URI to decode reliably", loadedFromProvider)
    loadedFromProvider!!.recycle()
  }

  @Test
  @Config(sdk = [36], shadows = [TestShadowPdfDocument::class])
  fun `ReportPdfGenerator creates valid multi-page offline PDF and FileProvider share URI`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    repository.initializeDefaults()
    val now = System.currentTimeMillis()

    repository.recordDelivery(
      FuelDeliveryEntity(
        fuelType = FuelType.PETROL,
        litresReceived = 5000.0,
        purchaseAmount = 475000.0,
        timestampMillis = now,
        note = "Morning tanker refill",
      )
    )
    repository.recordSale(
      FuelSaleEntity(
        fuelType = FuelType.PETROL,
        litresSold = 320.5,
        totalAmount = 33652.5,
        paymentMethod = PaymentMethod.CASH,
        timestampMillis = now,
      )
    )
    repository.recordSale(
      FuelSaleEntity(
        fuelType = FuelType.DIESEL,
        litresSold = 480.0,
        totalAmount = 43200.0,
        paymentMethod = PaymentMethod.UPI,
        timestampMillis = now,
      )
    )
    // Add enough expense categories to exercise multi-page PDF pagination
    repeat(28) { idx ->
      repository.addExpense(
        ExpenseEntity(
          category = "Station Expense #${idx + 1}",
          amount = 250.0 + idx * 10.0,
          paymentMethod = PaymentMethod.CASH,
          dateMillis = now,
          description = "Operational item ${idx + 1}",
        )
      )
    }

    val settings = repository.settingsFlow.first().copy(stationName = "Shree Ganesh Highway Fuel")
    val report = repository.observeReport(ReportPeriod.CUSTOM, now - 86_400_000L, now).first()

    TestShadowPdfDocument.lastPageCount = 0
    val out = ByteArrayOutputStream()
    com.example.util.ReportPdfGenerator.writeReportPdf(report, settings, out)
    val pdfBytes = out.toByteArray()
    assertTrue("Expected multi-page pagination for 28 expense rows", TestShadowPdfDocument.lastPageCount >= 2)
    assertTrue("PDF output should be non-empty", pdfBytes.isNotEmpty())
    val pdfText = pdfBytes.decodeToString()
    assertTrue("PDF should start with %PDF- header", pdfText.startsWith("%PDF-"))
    assertTrue("PDF should end with %%EOF", pdfText.trimEnd().endsWith("%%EOF"))

    val dailyReport = repository.observeReport(ReportPeriod.DAILY, now, now).first()
    val dailyFileName = com.example.util.ReportPdfGenerator.buildPdfFileName(dailyReport)
    assertTrue(dailyFileName.startsWith("FuelDesk_daily_") && dailyFileName.endsWith(".pdf"))

    val shareFile = com.example.util.ReportPdfGenerator.createShareablePdfFile(context, report, settings)
    assertTrue(shareFile.exists() && shareFile.length() > 0L)
    assertTrue(shareFile.name.startsWith("FuelDesk_custom_") && shareFile.name.endsWith(".pdf"))
    val shareUri =
      androidx.core.content.FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        shareFile,
      )
    assertEquals("content", shareUri.scheme)
    shareFile.delete()
  }

  @Test
  fun `profit calculator preserves historical margins avoids duplicates and computes net earnings`() =
    runTest {
      repository.initializeDefaults()
      val now = System.currentTimeMillis()
      val threeDaysAgo = com.example.util.DateTimeUtils.addDays(now, -3)
      val yesterday = com.example.util.DateTimeUtils.addDays(now, -1)

      // No hardcoded rates before configuration
      val unconfigured =
        repository.observeProfitSummary(ProfitPeriodFilter.TODAY, now, now).first()
      assertEquals(0.0, unconfigured.activePetrolMarginPerLitre, 0.001)
      assertEquals(0.0, unconfigured.activeDieselMarginPerLitre, 0.001)
      assertTrue(!unconfigured.hasAnyConfiguredMargin)

      // Sales 3 days ago: 100 L Petrol, 200 L Diesel
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 100.0,
          totalAmount = 10500.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = threeDaysAgo,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.DIESEL,
          litresSold = 200.0,
          totalAmount = 18000.0,
          paymentMethod = PaymentMethod.UPI,
          timestampMillis = threeDaysAgo,
        )
      )

      // Margin effective 3 days ago: Petrol 3.00/L, Diesel 2.00/L
      repository.saveMarginConfig(
        effectiveDateMillis = threeDaysAgo,
        petrolMarginPerLitre = 3.0,
        dieselMarginPerLitre = 2.0,
        note = "Initial margin",
      )

      // Yesterday: 50 L Petrol, 100 L Diesel, plus 500 Other Income, 200 Expense
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 50.0,
          totalAmount = 5250.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = yesterday,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.DIESEL,
          litresSold = 100.0,
          totalAmount = 9000.0,
          paymentMethod = PaymentMethod.CARD,
          timestampMillis = yesterday,
        )
      )
      repository.addOtherIncome(
        OtherIncomeEntity(
          source = "Lubricants",
          amount = 500.0,
          dateMillis = yesterday,
        )
      )
      repository.addExpense(
        ExpenseEntity(
          category = "Cleaning",
          amount = 200.0,
          paymentMethod = PaymentMethod.CASH,
          dateMillis = yesterday,
        )
      )

      // Today: 120 L Petrol, 80 L Diesel, 300 Expense
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 120.0,
          totalAmount = 12600.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = now,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.DIESEL,
          litresSold = 80.0,
          totalAmount = 7200.0,
          paymentMethod = PaymentMethod.UPI,
          timestampMillis = now,
        )
      )
      repository.addExpense(
        ExpenseEntity(
          category = "Electricity",
          amount = 300.0,
          paymentMethod = PaymentMethod.CASH,
          dateMillis = now,
        )
      )

      // Update margin effective Today (first save then update same effective day -> no duplicate row)
      repository.saveMarginConfig(
        effectiveDateMillis = now,
        petrolMarginPerLitre = 3.5,
        dieselMarginPerLitre = 2.2,
        note = "Draft update",
      )
      repository.saveMarginConfig(
        effectiveDateMillis = now,
        petrolMarginPerLitre = 4.0,
        dieselMarginPerLitre = 2.5,
        note = "Revised today",
      )
      assertEquals(2, repository.marginConfigsFlow.first().size)

      // Yesterday must STILL use historical 3.0 & 2.0 margins:
      // Petrol = 50 * 3.0 = 150; Diesel = 100 * 2.0 = 200; Fuel = 350; + Other 500 - Exp 200 = 650
      val yesterdaySummary =
        repository.observeProfitSummary(ProfitPeriodFilter.YESTERDAY, yesterday, yesterday).first()
      assertEquals(150.0, yesterdaySummary.petrolEarnings, 0.01)
      assertEquals(200.0, yesterdaySummary.dieselEarnings, 0.01)
      assertEquals(350.0, yesterdaySummary.totalFuelEarnings, 0.01)
      assertEquals(500.0, yesterdaySummary.otherIncome, 0.01)
      assertEquals(200.0, yesterdaySummary.totalExpenses, 0.01)
      assertEquals(650.0, yesterdaySummary.estimatedNetEarnings, 0.01)

      // Today uses 4.0 & 2.5:
      // Petrol = 120 * 4.0 = 480; Diesel = 80 * 2.5 = 200; Fuel = 680; - Exp 300 = 380
      val todaySummary =
        repository.observeProfitSummary(ProfitPeriodFilter.TODAY, now, now).first()
      assertEquals(480.0, todaySummary.petrolEarnings, 0.01)
      assertEquals(200.0, todaySummary.dieselEarnings, 0.01)
      assertEquals(680.0, todaySummary.totalFuelEarnings, 0.01)
      assertEquals(380.0, todaySummary.estimatedNetEarnings, 0.01)
      assertEquals(4.0, todaySummary.activePetrolMarginPerLitre, 0.001)
      assertEquals(2.5, todaySummary.activeDieselMarginPerLitre, 0.001)

      // Week / Custom combining 3 days ago (100*3 + 200*2 = 700), yesterday (fuel 350, other 500, exp 200), today (fuel 680, exp 300)
      val weekSummary =
        repository
          .observeProfitSummary(
            ProfitPeriodFilter.THIS_WEEK,
            com.example.util.DateTimeUtils.startOfWeekMillis(now),
            now,
          )
          .first()
      assertEquals(270.0, weekSummary.petrolLitresSold, 0.01)
      assertEquals(380.0, weekSummary.dieselLitresSold, 0.01)
      assertEquals(930.0, weekSummary.petrolEarnings, 0.01) // 300 + 150 + 480
      assertEquals(800.0, weekSummary.dieselEarnings, 0.01) // 400 + 200 + 200
      assertEquals(1730.0, weekSummary.totalFuelEarnings, 0.01)
      assertEquals(500.0, weekSummary.otherIncome, 0.01)
      assertEquals(500.0, weekSummary.totalExpenses, 0.01)
      assertEquals(1730.0, weekSummary.estimatedNetEarnings, 0.01)
      assertTrue(weekSummary.hasMultipleMarginRatesInPeriod)
      assertEquals(3, weekSummary.dailyRows.size)

      // Backup & Restore round-trip preserves marginConfigs and otherIncomes
      val backupJson = repository.exportBackupJson()
      repository.resetAllData()
      assertEquals(0, repository.marginConfigsFlow.first().size)
      assertEquals(0, repository.otherIncomesFlow.first().size)

      repository.restoreBackupJson(backupJson)
      assertEquals(2, repository.marginConfigsFlow.first().size)
      assertEquals(1, repository.otherIncomesFlow.first().size)
      val restoredYesterday =
        repository.observeProfitSummary(ProfitPeriodFilter.YESTERDAY, yesterday, yesterday).first()
      assertEquals(650.0, restoredYesterday.estimatedNetEarnings, 0.01)
    }

  @Test
  @Config(sdk = [36], shadows = [TestShadowPdfDocument::class])
  fun `ProfitReportExporter exports valid Excel xlsx and offline PDF profit report`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    repository.initializeDefaults()
    val now = System.currentTimeMillis()
    val yesterday = com.example.util.DateTimeUtils.addDays(now, -1)

    repository.saveMarginConfig(
      effectiveDateMillis = yesterday,
      petrolMarginPerLitre = 3.25,
      dieselMarginPerLitre = 2.15,
      note = "Dealer schedule",
    )
    repository.recordSale(
      FuelSaleEntity(
        fuelType = FuelType.PETROL,
        litresSold = 200.0,
        totalAmount = 21000.0,
        paymentMethod = PaymentMethod.CASH,
        timestampMillis = now,
      )
    )
    repository.recordSale(
      FuelSaleEntity(
        fuelType = FuelType.DIESEL,
        litresSold = 300.0,
        totalAmount = 27000.0,
        paymentMethod = PaymentMethod.UPI,
        timestampMillis = now,
      )
    )
    repository.addOtherIncome(
      OtherIncomeEntity(source = "Air & Nitrogen", amount = 400.0, dateMillis = now)
    )
    repository.addExpense(
      ExpenseEntity(
        category = "Generator Diesel",
        amount = 250.0,
        paymentMethod = PaymentMethod.CASH,
        dateMillis = now,
      )
    )

    val settings = repository.settingsFlow.first().copy(stationName = "Highway Star Fuel")
    val summary = repository.observeProfitSummary(ProfitPeriodFilter.THIS_WEEK, yesterday, now).first()

    // Verify Excel (.xlsx) OOXML ZIP structure and content
    val xlsxOut = ByteArrayOutputStream()
    com.example.util.ProfitReportExporter.writeProfitExcel(summary, settings, xlsxOut)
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
    assertTrue(entries.containsKey("[Content_Types].xml"))
    assertTrue(entries.containsKey("_rels/.rels"))
    assertTrue(entries.containsKey("xl/workbook.xml"))
    assertTrue(entries.containsKey("xl/_rels/workbook.xml.rels"))
    assertTrue(entries.containsKey("xl/styles.xml"))
    assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
    val sheetXml = entries["xl/worksheets/sheet1.xml"]!!
    assertTrue(sheetXml.contains("Highway Star Fuel"))
    assertTrue(sheetXml.contains("<v>650</v>")) // Petrol 200 * 3.25 = 650
    assertTrue(sheetXml.contains("<v>645</v>")) // Diesel 300 * 2.15 = 645
    assertTrue(sheetXml.contains("<v>1295</v>")) // Fuel earnings = 1295
    assertTrue(sheetXml.contains("<v>1445</v>")) // Net = 1295 + 400 - 250 = 1445

    // Verify PDF (.pdf) output
    TestShadowPdfDocument.lastPageCount = 0
    val pdfOut = ByteArrayOutputStream()
    com.example.util.ProfitReportExporter.writeProfitPdf(summary, settings, pdfOut)
    val pdfText = pdfOut.toByteArray().decodeToString()
    assertTrue(TestShadowPdfDocument.lastPageCount >= 1)
    assertTrue(pdfText.startsWith("%PDF-"))
    assertTrue(pdfText.trimEnd().endsWith("%%EOF"))

    val shareXlsx =
      com.example.util.ProfitReportExporter.createShareableExcelFile(context, summary, settings)
    assertTrue(shareXlsx.exists() && shareXlsx.name.endsWith(".xlsx"))
    shareXlsx.delete()

    val sharePdf =
      com.example.util.ProfitReportExporter.createShareablePdfFile(context, summary, settings)
    assertTrue(sharePdf.exists() && sharePdf.name.endsWith(".pdf"))
    sharePdf.delete()
    assertTrue(sheetXml.contains("OTHER INCOME BREAKDOWN"))
    assertTrue(sheetXml.contains("Air &amp; Nitrogen"))
  }

  @Test
  @Config(sdk = [36], shadows = [TestShadowPdfDocument::class])
  fun `report exports include Estimated Profit Summary even when margins unconfigured or profit is zero`() =
    runTest {
      repository.initializeDefaults()
      val now = System.currentTimeMillis()
      val settings = repository.settingsFlow.first().copy(stationName = "Zero Profit Fuel Station")

      val report = repository.observeReport(ReportPeriod.DAILY, now, now).first()
      assertEquals(0.0, report.profitSummary.petrolEarnings, 0.001)
      assertEquals(0.0, report.profitSummary.dieselEarnings, 0.001)
      assertEquals(0.0, report.profitSummary.totalFuelEarnings, 0.001)
      assertEquals(0.0, report.profitSummary.otherIncome, 0.001)
      assertEquals(0.0, report.profitSummary.totalExpenses, 0.001)
      assertEquals(0.0, report.profitSummary.estimatedNetEarnings, 0.001)

      val csv = repository.buildReportCsv(report, settings)
      val requiredLabels =
        listOf(
          "Estimated Profit Summary,Petrol Earnings",
          "Estimated Profit Summary,Diesel Earnings",
          "Estimated Profit Summary,Total Fuel Earnings",
          "Estimated Profit Summary,Other Income",
          "Estimated Profit Summary,Total Expenses",
          "Estimated Profit Summary,Estimated Net Earnings",
        )
      requiredLabels.forEach { expected ->
        assertTrue("Expected zero-state CSV to contain $expected", csv.contains(expected))
      }

      TestShadowPdfDocument.lastPageCount = 0
      TestShadowPdfDocument.drawnTexts.clear()
      val pdfOut = ByteArrayOutputStream()
      com.example.util.ReportPdfGenerator.writeReportPdf(report, settings, pdfOut)
      val pdfBytes = pdfOut.toByteArray()
      assertTrue(TestShadowPdfDocument.lastPageCount >= 1)
      assertTrue(pdfBytes.decodeToString().startsWith("%PDF-"))
      assertTrue(TestShadowPdfDocument.drawnTexts.any { it.contains("Estimated Profit Summary") })
      assertTrue(TestShadowPdfDocument.drawnTexts.any { it.contains("Estimated Net Earnings") })
      assertTrue(TestShadowPdfDocument.drawnTexts.any { it.contains("Total Fuel Earnings") })
    }

  @Test
  @Config(sdk = [36], shadows = [TestShadowPdfDocument::class])
  fun `report exports match ProfitCalculatorSummary identically and preserve CSV columns and PDF breakdown`() =
    runTest {
      repository.initializeDefaults()
      val now = System.currentTimeMillis()
      val yesterday = DateTimeUtils.addDays(now, -1)

      // Seed historical margin changes: yesterday uses (3.00, 2.00), today uses (4.00, 2.50)
      repository.saveMarginConfig(
        effectiveDateMillis = yesterday,
        petrolMarginPerLitre = 3.0,
        dieselMarginPerLitre = 2.0,
        note = "Base dealer commission",
      )
      repository.saveMarginConfig(
        effectiveDateMillis = now,
        petrolMarginPerLitre = 4.0,
        dieselMarginPerLitre = 2.5,
        note = "Revised margin",
      )

      // Yesterday: 100 L Petrol, 200 L Diesel, 500 Other Income, 200 Expense
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 100.0,
          totalAmount = 10500.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = yesterday,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.DIESEL,
          litresSold = 200.0,
          totalAmount = 18000.0,
          paymentMethod = PaymentMethod.UPI,
          timestampMillis = yesterday,
        )
      )
      repository.addOtherIncome(
        OtherIncomeEntity(
          source = "Lubricants, Oils",
          amount = 500.0,
          dateMillis = yesterday,
          note = "Servo 4T & Grease",
        )
      )
      repository.addExpense(
        ExpenseEntity(
          category = "Cleaning",
          amount = 200.0,
          paymentMethod = PaymentMethod.CASH,
          dateMillis = yesterday,
        )
      )

      // Today: 150 L Petrol, 120 L Diesel, 300 Expense
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 150.0,
          totalAmount = 15750.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = now,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.DIESEL,
          litresSold = 120.0,
          totalAmount = 10800.0,
          paymentMethod = PaymentMethod.CARD,
          timestampMillis = now,
        )
      )
      repository.addExpense(
        ExpenseEntity(
          category = "Electricity",
          amount = 300.0,
          paymentMethod = PaymentMethod.CASH,
          dateMillis = now,
        )
      )

      val settings = repository.settingsFlow.first().copy(stationName = "Apex Highway Fuel")
      val report = repository.observeReport(ReportPeriod.CUSTOM, yesterday, now).first()
      val calculatorSummary =
        repository.observeProfitSummary(ProfitPeriodFilter.CUSTOM, yesterday, now).first()

      // 1. Exact parity between Reports summary and Profit Calculator summary
      assertEquals(calculatorSummary.petrolEarnings, report.profitSummary.petrolEarnings, 0.001)
      assertEquals(calculatorSummary.dieselEarnings, report.profitSummary.dieselEarnings, 0.001)
      assertEquals(calculatorSummary.totalFuelEarnings, report.profitSummary.totalFuelEarnings, 0.001)
      assertEquals(calculatorSummary.otherIncome, report.profitSummary.otherIncome, 0.001)
      assertEquals(calculatorSummary.totalExpenses, report.profitSummary.totalExpenses, 0.001)
      assertEquals(calculatorSummary.estimatedNetEarnings, report.profitSummary.estimatedNetEarnings, 0.001)
      // Sanity check numbers:
      // Petrol = 100*3 + 150*4 = 900; Diesel = 200*2 + 120*2.5 = 700; Total Fuel = 1600
      // Net = 1600 + 500 - 500 = 1600
      assertEquals(900.0, report.profitSummary.petrolEarnings, 0.01)
      assertEquals(700.0, report.profitSummary.dieselEarnings, 0.01)
      assertEquals(1600.0, report.profitSummary.totalFuelEarnings, 0.01)
      assertEquals(500.0, report.profitSummary.otherIncome, 0.01)
      assertEquals(500.0, report.profitSummary.totalExpenses, 0.01)
      assertEquals(1600.0, report.profitSummary.estimatedNetEarnings, 0.01)

      // 2. CSV structure, escaped currency/commas, and breakdowns
      val csv = repository.buildReportCsv(report, settings)
      val lines = csv.lines().filter { it.isNotBlank() }
      val summaryLines =
        lines.takeWhile { !it.startsWith("Daily Profit Breakdown,") }
      summaryLines.forEach { line ->
        assertEquals("Summary row must have 4 CSV columns: $line", 4, parseCsvColumns(line).size)
      }
      val dailyLines = lines.dropWhile { !it.startsWith("Daily Profit Breakdown,") }
      assertTrue("Expected Daily Profit Breakdown section in CSV", dailyLines.size >= 4)
      dailyLines.forEach { line ->
        assertEquals("Daily row must have 12 CSV columns: $line", 12, parseCsvColumns(line).size)
      }
      assertTrue(csv.contains("Estimated Profit Summary,Petrol Earnings (₹),900.0,₹900"))
      assertTrue(csv.contains("Estimated Profit Summary,Diesel Earnings (₹),700.0,₹700"))
      assertTrue(csv.contains("Estimated Profit Summary,Total Fuel Earnings (₹),1600.0,\"₹1,600 (Petrol + Diesel Earnings)\""))
      assertTrue(csv.contains("Estimated Profit Summary,Other Income (₹),500.0,₹500 (1 entries)"))
      assertTrue(csv.contains("Estimated Profit Summary,Total Expenses (₹),500.0,₹500"))
      assertTrue(csv.contains("Estimated Profit Summary,Estimated Net Earnings (₹),1600.0,\"₹1,600 (Fuel Earnings + Other Income - Expenses)\""))
      assertTrue(csv.contains("Other Income Breakdown"))
      assertTrue(csv.contains("\"${DateTimeUtils.formatDate(yesterday)} - Lubricants, Oils\""))
      assertTrue(csv.contains("Dealer Margin Schedule"))
      assertTrue(csv.contains("Daily Profit Total,TOTAL"))

      // 3. Share text includes profit summary
      val shareText = repository.buildReportShareText(report, settings)
      assertTrue(shareText.contains("Estimated Profit Summary:"))
      assertTrue(shareText.contains("Estimated Net Earnings: ₹1,600"))

      // 4. PDF export draws Estimated Profit Summary and breakdown tables
      TestShadowPdfDocument.lastPageCount = 0
      TestShadowPdfDocument.drawnTexts.clear()
      val pdfOut = ByteArrayOutputStream()
      com.example.util.ReportPdfGenerator.writeReportPdf(report, settings, pdfOut)
      val drawn = TestShadowPdfDocument.drawnTexts
      assertTrue(drawn.any { it.contains("Estimated Profit Summary") })
      assertTrue(drawn.any { it.contains("ESTIMATED NET EARNINGS") })
      assertTrue(drawn.any { it.contains("TOTAL FUEL EARNINGS") })
      assertTrue(drawn.any { it.contains("Petrol Earnings") })
      assertTrue(drawn.any { it.contains("Diesel Earnings") })
      assertTrue(drawn.any { it.contains("₹1,600") })
      assertTrue(drawn.any { it.contains("Other Income Breakdown") })
      assertTrue(drawn.any { it.contains("Daily Profit Breakdown") })
      assertTrue(drawn.any { it.contains("Dealer Margin Schedule") })
    }

  @Test
  @Config(sdk = [36], shadows = [TestShadowPdfDocument::class])
  fun `Excel PDF and CSV exports include FUEL STOCK SUMMARY without Initial Stock row`() =
    runTest {
      repository.initializeDefaults()
      repository.completeFirstTimeSetup(
        stationName = "Highway Pride Fuel",
        petrolOpeningStock = 5000.0,
        dieselOpeningStock = 5000.0,
        petrolCapacity = 25000.0,
        dieselCapacity = 30000.0,
        petrolLowLimit = 2000.0,
        dieselLowLimit = 2000.0,
      )
      val dayStart = DateTimeUtils.startOfDayMillis(System.currentTimeMillis()) + 3_600_000L

      // Petrol: Opening 5,000 + Received 10,000 - Sold 14,500 = Closing 500 L
      repository.recordDelivery(
        FuelDeliveryEntity(
          fuelType = FuelType.PETROL,
          litresReceived = 10000.0,
          purchaseAmount = 950000.0,
          timestampMillis = dayStart,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 14500.0,
          totalAmount = 1522500.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = dayStart + 1000L,
        )
      )

      // Diesel: Opening 5,000 + Received 3,000 - Sold 2,500 = Closing 5,500 L
      repository.recordDelivery(
        FuelDeliveryEntity(
          fuelType = FuelType.DIESEL,
          litresReceived = 3000.0,
          purchaseAmount = 255000.0,
          timestampMillis = dayStart,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.DIESEL,
          litresSold = 2500.0,
          totalAmount = 225000.0,
          paymentMethod = PaymentMethod.UPI,
          timestampMillis = dayStart + 1000L,
        )
      )

      val settings = repository.settingsFlow.first()
      val report = repository.observeReport(ReportPeriod.DAILY, dayStart, dayStart).first()
      val profitSummary =
        repository.observeProfitSummary(ProfitPeriodFilter.TODAY, dayStart, dayStart).first()

      // Identical FuelStockReportSummary across both report pipelines
      assertEquals(report.fuelStockSummary, profitSummary.fuelStockSummary)
      val p = report.fuelStockSummary.petrol
      val d = report.fuelStockSummary.diesel
      assertEquals(5000.0, p.openingStockLitres, 0.001)
      assertEquals(10000.0, p.totalReceivedLitres, 0.001)
      assertEquals(14500.0, p.totalSoldLitres, 0.001)
      assertEquals(500.0, p.closingStockLitres, 0.001)

      assertEquals(5000.0, d.openingStockLitres, 0.001)
      assertEquals(3000.0, d.totalReceivedLitres, 0.001)
      assertEquals(2500.0, d.totalSoldLitres, 0.001)
      assertEquals(5500.0, d.closingStockLitres, 0.001)

      // 1. Verify Excel (.xlsx) output contains FUEL STOCK SUMMARY with exact Petrol & Diesel values and NO Initial Stock
      val xlsxOut = ByteArrayOutputStream()
      com.example.util.ProfitReportExporter.writeProfitExcel(profitSummary, settings, xlsxOut)
      val entries = mutableMapOf<String, String>()
      ZipInputStream(ByteArrayInputStream(xlsxOut.toByteArray())).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }
      val sheetXml = entries["xl/worksheets/sheet1.xml"]!!
      assertTrue(sheetXml.contains("FUEL STOCK SUMMARY"))
      assertFalse("Excel must not contain Initial Stock", sheetXml.contains("Initial Stock"))
      assertTrue(sheetXml.contains("Opening Stock"))
      assertTrue(sheetXml.contains("Total Received"))
      assertTrue(sheetXml.contains("Total Sold"))
      assertTrue(sheetXml.contains("Closing Stock"))
      assertTrue(sheetXml.contains("Petrol (L)"))
      assertTrue(sheetXml.contains("Diesel (L)"))
      listOf("5000", "10000", "14500", "500", "3000", "2500", "5500").forEach { num ->
        assertTrue("Expected Excel sheet XML to contain numeric cell <v>$num</v>", sheetXml.contains("<v>$num</v>"))
      }

      // 2. Verify CSV output preserves 4-column summary rows and omits Initial Stock
      val csv = repository.buildReportCsv(report, settings)
      val summaryLines =
        csv.lines().filter { it.isNotBlank() }.takeWhile { !it.startsWith("Daily Profit Breakdown,") }
      summaryLines.forEach { line ->
        assertEquals("Summary CSV row must have 4 columns: $line", 4, parseCsvColumns(line).size)
      }
      assertFalse("CSV must not contain Initial Stock", csv.contains("Initial Stock"))
      assertTrue(csv.contains("Fuel Stock Summary,Petrol Opening Stock (L),5000,\"5,000 L\""))
      assertTrue(csv.contains("Fuel Stock Summary,Petrol Total Received (L),10000,\"10,000 L\""))
      assertTrue(csv.contains("Fuel Stock Summary,Petrol Total Sold (L),14500,\"14,500 L\""))
      assertTrue(csv.contains("Fuel Stock Summary,Petrol Closing Stock (L),500,500 L (Opening + Received - Sold)"))
      assertTrue(csv.contains("Fuel Stock Summary,Diesel Closing Stock (L),5500,\"5,500 L (Opening + Received - Sold)\""))

      // 3. Verify ReportPdfGenerator PDF draws FUEL STOCK SUMMARY table without Initial Stock
      TestShadowPdfDocument.drawnTexts.clear()
      val reportPdfOut = ByteArrayOutputStream()
      com.example.util.ReportPdfGenerator.writeReportPdf(report, settings, reportPdfOut)
      val reportDrawn = TestShadowPdfDocument.drawnTexts.toList()
      assertFalse("Report PDF must not contain Initial Stock", reportDrawn.any { it.contains("Initial Stock") })
      listOf(
          "FUEL STOCK SUMMARY",
          "Stock Details",
          "Petrol (L)",
          "Diesel (L)",
          "Opening Stock",
          "Total Received",
          "Total Sold",
          "Closing Stock",
          "5,000 L",
          "10,000 L",
          "14,500 L",
          "500 L",
          "3,000 L",
          "2,500 L",
          "5,500 L",
        )
        .forEach { expected ->
          assertTrue("Report PDF missing '$expected'", reportDrawn.any { it.contains(expected) })
        }

      // 4. Verify ProfitReportExporter PDF also draws identical FUEL STOCK SUMMARY table without Initial Stock
      TestShadowPdfDocument.drawnTexts.clear()
      val profitPdfOut = ByteArrayOutputStream()
      com.example.util.ProfitReportExporter.writeProfitPdf(profitSummary, settings, profitPdfOut)
      val profitDrawn = TestShadowPdfDocument.drawnTexts.toList()
      assertFalse("Profit PDF must not contain Initial Stock", profitDrawn.any { it.contains("Initial Stock") })
      listOf(
          "FUEL STOCK SUMMARY",
          "Petrol (L)",
          "Diesel (L)",
          "Opening Stock",
          "Total Received",
          "Total Sold",
          "Closing Stock",
          "5,000 L",
          "10,000 L",
          "14,500 L",
          "500 L",
          "3,000 L",
          "2,500 L",
          "5,500 L",
        )
        .forEach { expected ->
          assertTrue("Profit PDF missing '$expected'", profitDrawn.any { it.contains(expected) })
        }
    }

  @Test
  @Config(sdk = [36], shadows = [TestShadowPdfDocument::class])
  fun `subsequent reporting periods carry forward closing stock directly into next period opening stock`() =
    runTest {
      repository.initializeDefaults()
      repository.completeFirstTimeSetup(
        stationName = "Carry Forward Pump",
        petrolOpeningStock = 5000.0,
        dieselOpeningStock = 6000.0,
        petrolCapacity = 25000.0,
        dieselCapacity = 30000.0,
        petrolLowLimit = 1000.0,
        dieselLowLimit = 1000.0,
      )
      val today = System.currentTimeMillis()
      val day1 = DateTimeUtils.startOfDayMillis(DateTimeUtils.addDays(today, -2)) + 3_600_000L
      val day2 = DateTimeUtils.startOfDayMillis(DateTimeUtils.addDays(today, -1)) + 3_600_000L

      // Day 1: Sales BEFORE any delivery reduce Opening Stock directly (Petrol -1,000 L -> 4,000 L; Diesel -500 L -> 5,500 L)
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 1000.0,
          totalAmount = 105000.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = day1,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.DIESEL,
          litresSold = 500.0,
          totalAmount = 45000.0,
          paymentMethod = PaymentMethod.UPI,
          timestampMillis = day1,
        )
      )

      // Day 2: Receive +2,000 L Petrol, Sell -600 L Petrol; Receive +1,500 L Diesel, Sell -1,000 L Diesel
      repository.recordDelivery(
        FuelDeliveryEntity(
          fuelType = FuelType.PETROL,
          litresReceived = 2000.0,
          purchaseAmount = 190000.0,
          timestampMillis = day2,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 600.0,
          totalAmount = 63000.0,
          paymentMethod = PaymentMethod.CARD,
          timestampMillis = day2 + 1000L,
        )
      )
      repository.recordDelivery(
        FuelDeliveryEntity(
          fuelType = FuelType.DIESEL,
          litresReceived = 1500.0,
          purchaseAmount = 127500.0,
          timestampMillis = day2,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.DIESEL,
          litresSold = 1000.0,
          totalAmount = 90000.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = day2 + 1000L,
        )
      )

      val settings = repository.settingsFlow.first()

      // Check Day 1 report
      val day1Report = repository.observeReport(ReportPeriod.DAILY, day1, day1).first()
      assertEquals(5000.0, day1Report.fuelStockSummary.petrol.openingStockLitres, 0.001)
      assertEquals(0.0, day1Report.fuelStockSummary.petrol.totalReceivedLitres, 0.001)
      assertEquals(1000.0, day1Report.fuelStockSummary.petrol.totalSoldLitres, 0.001)
      assertEquals(4000.0, day1Report.fuelStockSummary.petrol.closingStockLitres, 0.001)

      assertEquals(6000.0, day1Report.fuelStockSummary.diesel.openingStockLitres, 0.001)
      assertEquals(5500.0, day1Report.fuelStockSummary.diesel.closingStockLitres, 0.001)

      // Check Day 2 report: Opening = Day 1 Closing
      val day2Report = repository.observeReport(ReportPeriod.DAILY, day2, day2).first()
      val day2Profit = repository.observeProfitSummary(ProfitPeriodFilter.CUSTOM, day2, day2).first()
      assertEquals(day2Report.fuelStockSummary, day2Profit.fuelStockSummary)

      assertEquals(4000.0, day2Report.fuelStockSummary.petrol.openingStockLitres, 0.001)
      assertEquals(2000.0, day2Report.fuelStockSummary.petrol.totalReceivedLitres, 0.001)
      assertEquals(600.0, day2Report.fuelStockSummary.petrol.totalSoldLitres, 0.001)
      assertEquals(5400.0, day2Report.fuelStockSummary.petrol.closingStockLitres, 0.001)

      assertEquals(5500.0, day2Report.fuelStockSummary.diesel.openingStockLitres, 0.001)
      assertEquals(1500.0, day2Report.fuelStockSummary.diesel.totalReceivedLitres, 0.001)
      assertEquals(1000.0, day2Report.fuelStockSummary.diesel.totalSoldLitres, 0.001)
      assertEquals(6000.0, day2Report.fuelStockSummary.diesel.closingStockLitres, 0.001)

      // Check combined multi-day period [day1..day2]: never double-counts Opening Stock in Received
      val combinedReport = repository.observeReport(ReportPeriod.CUSTOM, day1, day2).first()
      assertEquals(5000.0, combinedReport.fuelStockSummary.petrol.openingStockLitres, 0.001)
      assertEquals(2000.0, combinedReport.fuelStockSummary.petrol.totalReceivedLitres, 0.001)
      assertEquals(1600.0, combinedReport.fuelStockSummary.petrol.totalSoldLitres, 0.001)
      assertEquals(5400.0, combinedReport.fuelStockSummary.petrol.closingStockLitres, 0.001)

      // Verify Day 2 PDF renders carried-forward Opening (4,000 L) and Closing (5,400 L) without Initial Stock
      TestShadowPdfDocument.drawnTexts.clear()
      com.example.util.ReportPdfGenerator.writeReportPdf(day2Report, settings, ByteArrayOutputStream())
      val drawn = TestShadowPdfDocument.drawnTexts.toList()
      assertFalse(drawn.any { it.contains("Initial Stock") })
      assertTrue(drawn.any { it.contains("4,000 L") })
      assertTrue(drawn.any { it.contains("5,400 L") })
    }

  @Test
  fun `FormatUtils safely handles NaN and Infinity without throwing`() {
    assertEquals("₹0", FormatUtils.formatCurrency(Double.NaN))
    assertEquals("₹0", FormatUtils.formatCurrency(Double.POSITIVE_INFINITY))
    assertEquals("0 L", FormatUtils.formatLitres(Double.NaN))
    assertEquals("0 L", FormatUtils.formatLitres(Double.NEGATIVE_INFINITY))
    assertEquals("0", FormatUtils.formatLitresNumber(Double.NaN))
    assertEquals("0", FormatUtils.formatLitresNumber(Double.POSITIVE_INFINITY))
    assertEquals("₹0.00/L", FormatUtils.formatMarginRate(Double.NaN))
    assertEquals("₹0.00/L", FormatUtils.formatMarginRate(Double.POSITIVE_INFINITY))
  }

  @Test
  fun `DateTimeUtils converts local and UTC DatePicker millis without day shift across timezones`() {
    val originalTz = TimeZone.getDefault()
    try {
      for (tzId in listOf("America/Los_Angeles", "Asia/Kolkata", "UTC")) {
        TimeZone.setDefault(TimeZone.getTimeZone(tzId))
        val localCal =
          Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.OCTOBER, 15, 21, 45, 0)
          }
        val utcPickerMillis = DateTimeUtils.localMillisToUtcPickerMillis(localCal.timeInMillis)
        val roundTrippedLocalMillis = DateTimeUtils.utcPickerMillisToLocalDayMillis(utcPickerMillis)
        val resultCal = Calendar.getInstance().apply { timeInMillis = roundTrippedLocalMillis }

        assertEquals("Year mismatch for $tzId", 2026, resultCal.get(Calendar.YEAR))
        assertEquals("Month mismatch for $tzId", Calendar.OCTOBER, resultCal.get(Calendar.MONTH))
        assertEquals("Day mismatch for $tzId", 15, resultCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, resultCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, resultCal.get(Calendar.MINUTE))
      }
    } finally {
      TimeZone.setDefault(originalTz)
    }
  }

  @Test
  fun `BackupJsonSerializer rejects blank or non-finite payloads and preserves valid data`() =
    runTest {
      assertThrows(IllegalArgumentException::class.java) {
        BackupJsonSerializer.deserialize("   ")
      }

      repository.initializeDefaults()
      val validJson = repository.exportBackupJson()
      val parsed = BackupJsonSerializer.deserialize(validJson)
      assertEquals(2, parsed.tanks.size)

      val corruptedJson = validJson.replace("\"capacityLitres\": 20000", "\"capacityLitres\": \"NaN\"")
      assertThrows(Exception::class.java) {
        BackupJsonSerializer.deserialize(corruptedJson)
      }
    }

  @Test
  fun `WorkerPhotoUtils cleanupStaleCameraCache prunes expired files and keeps fresh ones`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val cacheDir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
    val staleFile = File(cacheDir, "cam_stale.jpg").apply {
      writeBytes(byteArrayOf(1, 2, 3))
      setLastModified(System.currentTimeMillis() - 4 * 60 * 60 * 1000L)
    }
    val freshFile = File(cacheDir, "cam_fresh.jpg").apply {
      writeBytes(byteArrayOf(4, 5, 6))
      setLastModified(System.currentTimeMillis())
    }

    WorkerPhotoUtils.cleanupStaleCameraCache(context)

    assertFalse("Expired cache file should be pruned", staleFile.exists())
    assertTrue("Recent cache file should be preserved", freshFile.exists())
    freshFile.delete()
  }

  @Test
  fun `opening tank stock calculates Closing Stock equals Opening plus Received minus Sold for Petrol and Diesel`() =
    runTest {
      repository.initializeDefaults()
      val now = System.currentTimeMillis()

      // Configure Opening Stock separately in Tank & Stock Configuration
      repository.saveSettings(
        stationName = "Highway Fuel",
        currencySymbol = "₹",
        themeMode = ThemeMode.DARK,
        petrolOpeningStock = 8000.0,
        dieselOpeningStock = 12000.0,
        petrolCapacity = 20000.0,
        dieselCapacity = 30000.0,
        petrolLowLimit = 2000.0,
        dieselLowLimit = 3000.0,
        petrolPricePerLitre = 100.0,
        dieselPricePerLitre = 90.0,
      )

      // Petrol: Received 5000 L, Sold 1005 L -> 8000 + 5000 - 1005 = 11995 L
      repository.recordDelivery(
        FuelDeliveryEntity(
          fuelType = FuelType.PETROL,
          litresReceived = 5000.0,
          purchaseAmount = 470000.0,
          timestampMillis = now,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 1005.0,
          totalAmount = 100500.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = now,
        )
      )

      // Diesel: Received 3000 L, Sold 2500 L -> 12000 + 3000 - 2500 = 12500 L
      repository.recordDelivery(
        FuelDeliveryEntity(
          fuelType = FuelType.DIESEL,
          litresReceived = 3000.0,
          purchaseAmount = 255000.0,
          timestampMillis = now,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.DIESEL,
          litresSold = 2500.0,
          totalAmount = 225000.0,
          paymentMethod = PaymentMethod.UPI,
          timestampMillis = now,
        )
      )

      val summaries = repository.tankSummariesFlow.first()
      val petrol = summaries[FuelType.PETROL]!!
      val diesel = summaries[FuelType.DIESEL]!!

      assertEquals(8000.0, petrol.baseOpeningStockLitres, 0.01)
      assertEquals(5000.0, petrol.totalReceivedLitres, 0.01)
      assertEquals(1005.0, petrol.totalSoldLitres, 0.01)
      assertEquals(11995.0, petrol.currentStockLitres, 0.01)

      assertEquals(12000.0, diesel.baseOpeningStockLitres, 0.01)
      assertEquals(3000.0, diesel.totalReceivedLitres, 0.01)
      assertEquals(2500.0, diesel.totalSoldLitres, 0.01)
      assertEquals(12500.0, diesel.currentStockLitres, 0.01)

      // Updating Petrol Opening Stock later recalculates without losing deliveries/sales or affecting Diesel
      repository.updateOpeningStock(FuelType.PETROL, 9000.0)
      val updated = repository.tankSummariesFlow.first()
      assertEquals(12995.0, updated[FuelType.PETROL]!!.currentStockLitres, 0.01)
      assertEquals(12500.0, updated[FuelType.DIESEL]!!.currentStockLitres, 0.01)
    }

  @Test
  fun `stock carries forward across days without midnight reset and Update Reading preserves history`() =
    runTest {
      repository.initializeDefaults()
      val today = System.currentTimeMillis()
      val yesterday = DateTimeUtils.addDays(today, -1)

      repository.updateOpeningStock(FuelType.PETROL, 8000.0)
      repository.recordDelivery(
        FuelDeliveryEntity(
          fuelType = FuelType.PETROL,
          litresReceived = 5000.0,
          purchaseAmount = 470000.0,
          timestampMillis = yesterday,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 1005.0,
          totalAmount = 100500.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = yesterday,
        )
      )

      // Next day (today): yesterday's remaining stock (11,995 L) carries forward automatically
      var petrol = repository.tankSummariesFlow.first()[FuelType.PETROL]!!
      assertEquals(11995.0, petrol.openingStockToday, 0.01)
      assertEquals(11995.0, petrol.currentStockLitres, 0.01)

      // Today's sale deducts from carried-forward stock: 11995 - 195 = 11800
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 195.0,
          totalAmount = 19500.0,
          paymentMethod = PaymentMethod.UPI,
          timestampMillis = today,
        )
      )
      petrol = repository.tankSummariesFlow.first()[FuelType.PETROL]!!
      assertEquals(11800.0, petrol.currentStockLitres, 0.01)

      // Update Reading dip check corrects physical reading to 11750 L (-50 L adjustment)
      repository.updateManualStock(FuelType.PETROL, 11750.0, "Morning dip calibration")
      petrol = repository.tankSummariesFlow.first()[FuelType.PETROL]!!
      assertEquals(11750.0, petrol.currentStockLitres, 0.01)
      assertEquals(-50.0, petrol.totalAdjustedLitres, 0.01)
      // Delivery and sales history remain untouched
      assertEquals(5000.0, petrol.totalReceivedLitres, 0.01)
      assertEquals(1200.0, petrol.totalSoldLitres, 0.01)

      // Future delivery and sale continue accurately from corrected reading: 11750 + 1000 - 250 = 12500
      repository.recordDelivery(
        FuelDeliveryEntity(
          fuelType = FuelType.PETROL,
          litresReceived = 1000.0,
          purchaseAmount = 94000.0,
          timestampMillis = today,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 250.0,
          totalAmount = 25000.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = today,
        )
      )
      petrol = repository.tankSummariesFlow.first()[FuelType.PETROL]!!
      assertEquals(12500.0, petrol.currentStockLitres, 0.01)

      // Backup & Restore preserves baseOpeningStockLitres and cumulative calculated stock
      val backupJson = repository.exportBackupJson()
      repository.resetAllData()
      repository.restoreBackupJson(backupJson)
      val restoredPetrol = repository.tankSummariesFlow.first()[FuelType.PETROL]!!
      assertEquals(8000.0, restoredPetrol.baseOpeningStockLitres, 0.01)
      assertEquals(12500.0, restoredPetrol.currentStockLitres, 0.01)
    }

  @Test
  fun `legacy v2 backup and v3 backup migrate cleanly to schema v4 openingStockLitres and setupCompleted`() =
    runTest {
      val now = System.currentTimeMillis()
      val legacyV2Json =
        """
        {
          "schemaVersion": 2,
          "exportedAtMillis": $now,
          "settings": { "stationName": "Legacy Pump", "currencySymbol": "₹", "themeMode": "DARK" },
          "tanks": [
            { "fuelType": "PETROL", "capacityLitres": 20000.0, "currentStockLitres": 11995.0, "lowStockLimitLitres": 2000.0, "defaultPricePerLitre": 100.0, "lastUpdatedMillis": $now },
            { "fuelType": "DIESEL", "capacityLitres": 30000.0, "currentStockLitres": 12500.0, "lowStockLimitLitres": 3000.0, "defaultPricePerLitre": 90.0, "lastUpdatedMillis": $now }
          ],
          "sales": [
            { "id": 1, "fuelType": "PETROL", "litresSold": 1005.0, "totalAmount": 100500.0, "paymentMethod": "CASH", "timestampMillis": $now, "note": "" },
            { "id": 2, "fuelType": "DIESEL", "litresSold": 2500.0, "totalAmount": 225000.0, "paymentMethod": "UPI", "timestampMillis": $now, "note": "" }
          ],
          "deliveries": [
            { "id": 1, "fuelType": "PETROL", "litresReceived": 5000.0, "purchaseAmount": 470000.0, "timestampMillis": $now, "note": "" },
            { "id": 2, "fuelType": "DIESEL", "litresReceived": 3000.0, "purchaseAmount": 255000.0, "timestampMillis": $now, "note": "" }
          ],
          "adjustments": [],
          "expenses": [],
          "employees": [],
          "closings": []
        }
        """.trimIndent()

      repository.restoreBackupJson(legacyV2Json)
      val tanksV2 = repository.tankSummariesFlow.first()
      assertEquals(8000.0, tanksV2[FuelType.PETROL]!!.baseOpeningStockLitres, 0.01)
      assertEquals(11995.0, tanksV2[FuelType.PETROL]!!.currentStockLitres, 0.01)
      assertEquals(12000.0, tanksV2[FuelType.DIESEL]!!.baseOpeningStockLitres, 0.01)
      assertEquals(12500.0, tanksV2[FuelType.DIESEL]!!.currentStockLitres, 0.01)

      // Also verify v3 backup using old keys ("initialSetupCompleted", "initialStockLitres")
      val legacyV3Json =
        """
        {
          "schemaVersion": 3,
          "exportedAtMillis": $now,
          "settings": { "stationName": "Legacy V3 Pump", "currencySymbol": "₹", "themeMode": "LIGHT", "initialSetupCompleted": true },
          "tanks": [
            { "fuelType": "PETROL", "capacityLitres": 20000.0, "initialStockLitres": 5000.0, "currentStockLitres": 500.0, "lowStockLimitLitres": 2000.0, "defaultPricePerLitre": 100.0, "lastUpdatedMillis": $now },
            { "fuelType": "DIESEL", "capacityLitres": 30000.0, "initialStockLitres": 8000.0, "currentStockLitres": 8500.0, "lowStockLimitLitres": 3000.0, "defaultPricePerLitre": 90.0, "lastUpdatedMillis": $now }
          ],
          "sales": [
            { "id": 1, "fuelType": "PETROL", "litresSold": 14500.0, "totalAmount": 1450000.0, "paymentMethod": "CASH", "timestampMillis": $now, "note": "" },
            { "id": 2, "fuelType": "DIESEL", "litresSold": 2500.0, "totalAmount": 225000.0, "paymentMethod": "UPI", "timestampMillis": $now, "note": "" }
          ],
          "deliveries": [
            { "id": 1, "fuelType": "PETROL", "litresReceived": 10000.0, "purchaseAmount": 940000.0, "timestampMillis": $now, "note": "" },
            { "id": 2, "fuelType": "DIESEL", "litresReceived": 3000.0, "purchaseAmount": 255000.0, "timestampMillis": $now, "note": "" }
          ],
          "adjustments": [],
          "expenses": [],
          "employees": [],
          "closings": []
        }
        """.trimIndent()

      repository.restoreBackupJson(legacyV3Json)
      assertTrue(repository.settingsFlow.first().setupCompleted)
      assertEquals("Legacy V3 Pump", repository.settingsFlow.first().stationName)
      val tanksV3 = repository.tankSummariesFlow.first()
      assertEquals(5000.0, tanksV3[FuelType.PETROL]!!.baseOpeningStockLitres, 0.01)
      assertEquals(500.0, tanksV3[FuelType.PETROL]!!.currentStockLitres, 0.01)
      assertEquals(8000.0, tanksV3[FuelType.DIESEL]!!.baseOpeningStockLitres, 0.01)
      assertEquals(8500.0, tanksV3[FuelType.DIESEL]!!.currentStockLitres, 0.01)
    }

  @Test
  fun `Room MIGRATION_3_4 through MIGRATION_5_6 preserves existing v3 tank stock without resetting to zero`() =
    runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbFile = File(context.cacheDir, "migration_v3_v6_test_${System.nanoTime()}.db")
      if (dbFile.exists()) dbFile.delete()

      val now = System.currentTimeMillis()
      // Seed a real SQLite DB at schema version 3 (no openingStockLitres column)
      val helperConfig =
        SupportSQLiteOpenHelper.Configuration.builder(context)
          .name(dbFile.absolutePath)
          .callback(
            object : SupportSQLiteOpenHelper.Callback(3) {
              override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `app_settings` (`id` INTEGER NOT NULL, `stationName` TEXT NOT NULL, `currencySymbol` TEXT NOT NULL, `themeMode` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `fuel_tanks` (`fuelType` TEXT NOT NULL, `capacityLitres` REAL NOT NULL, `currentStockLitres` REAL NOT NULL, `lowStockLimitLitres` REAL NOT NULL, `defaultPricePerLitre` REAL NOT NULL, `lastUpdatedMillis` INTEGER NOT NULL, PRIMARY KEY(`fuelType`))"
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
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_fuel_margin_configs_effectiveDateKey` ON `fuel_margin_configs` (`effectiveDateKey`)")
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `other_incomes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `source` TEXT NOT NULL, `amount` REAL NOT NULL, `dateMillis` INTEGER NOT NULL, `note` TEXT NOT NULL)"
                )
              }

              override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            }
          )
          .build()

      val v3Helper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
      val writable = v3Helper.writableDatabase
      writable.execSQL(
        "INSERT INTO `app_settings` VALUES (1, 'Migrated Station', '₹', 'DARK')"
      )
      writable.execSQL(
        "INSERT INTO `fuel_tanks` VALUES ('PETROL', 20000.0, 11995.0, 2000.0, 100.0, $now)"
      )
      writable.execSQL(
        "INSERT INTO `fuel_tanks` VALUES ('DIESEL', 30000.0, 12500.0, 3000.0, 90.0, $now)"
      )
      writable.execSQL(
        "INSERT INTO `fuel_deliveries` (`fuelType`, `litresReceived`, `purchaseAmount`, `timestampMillis`, `note`) VALUES ('PETROL', 5000.0, 470000.0, $now, '')"
      )
      writable.execSQL(
        "INSERT INTO `fuel_sales` (`fuelType`, `litresSold`, `totalAmount`, `paymentMethod`, `timestampMillis`, `note`) VALUES ('PETROL', 1005.0, 100500.0, 'CASH', $now, '')"
      )
      writable.execSQL(
        "INSERT INTO `fuel_deliveries` (`fuelType`, `litresReceived`, `purchaseAmount`, `timestampMillis`, `note`) VALUES ('DIESEL', 3000.0, 255000.0, $now, '')"
      )
      writable.execSQL(
        "INSERT INTO `fuel_sales` (`fuelType`, `litresSold`, `totalAmount`, `paymentMethod`, `timestampMillis`, `note`) VALUES ('DIESEL', 2500.0, 225000.0, 'UPI', $now, '')"
      )
      v3Helper.close()

      val migratedDb =
        Room.databaseBuilder(context, FuelDeskDatabase::class.java, dbFile.absolutePath)
          .addMigrations(
            FuelDeskDatabase.MIGRATION_1_2,
            FuelDeskDatabase.MIGRATION_2_3,
            FuelDeskDatabase.MIGRATION_3_4,
            FuelDeskDatabase.MIGRATION_4_5,
            FuelDeskDatabase.MIGRATION_5_6,
            FuelDeskDatabase.MIGRATION_6_7,
            FuelDeskDatabase.MIGRATION_7_8,
            FuelDeskDatabase.MIGRATION_8_9,
          )
          .allowMainThreadQueries()
          .build()
      try {
        val migratedRepo = FuelDeskRepository(migratedDb.fuelDeskDao())
        val tanks = migratedRepo.tankSummariesFlow.first()
        assertEquals(8000.0, tanks[FuelType.PETROL]!!.baseOpeningStockLitres, 0.01)
        assertEquals(11995.0, tanks[FuelType.PETROL]!!.currentStockLitres, 0.01)
        assertEquals(12000.0, tanks[FuelType.DIESEL]!!.baseOpeningStockLitres, 0.01)
        assertEquals(12500.0, tanks[FuelType.DIESEL]!!.currentStockLitres, 0.01)
        assertTrue(migratedRepo.settingsFlow.first().setupCompleted)
      } finally {
        migratedDb.close()
        dbFile.delete()
      }
    }

  @Test
  fun `completeFirstTimeSetup marks setup done preserves stock across later Settings edits and resets on resetAllData`() =
    runTest {
      repository.initializeDefaults()
      assertFalse(repository.settingsFlow.first().setupCompleted)

      repository.completeFirstTimeSetup(
        stationName = "Sunrise Petrol Pump",
        petrolOpeningStock = 5000.0,
        dieselOpeningStock = 10000.0,
        petrolCapacity = 25000.0,
        dieselCapacity = 35000.0,
        petrolLowLimit = 2500.0,
        dieselLowLimit = 4000.0,
      )

      val afterSetupSettings = repository.settingsFlow.first()
      assertTrue(afterSetupSettings.setupCompleted)
      assertEquals("Sunrise Petrol Pump", afterSetupSettings.stationName)

      val now = System.currentTimeMillis()
      repository.recordDelivery(
        FuelDeliveryEntity(
          fuelType = FuelType.PETROL,
          litresReceived = 10000.0,
          purchaseAmount = 950000.0,
          timestampMillis = now,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 14500.0,
          totalAmount = 1450000.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = now,
        )
      )

      // Later changing Settings (station name, capacity, alert limit) preserves stock & sales/delivery history
      repository.saveSettings(
        stationName = "Sunrise Fuel Hub",
        currencySymbol = "₹",
        themeMode = ThemeMode.DARK,
        petrolOpeningStock = 5000.0,
        dieselOpeningStock = 10000.0,
        petrolCapacity = 30000.0,
        dieselCapacity = 40000.0,
        petrolLowLimit = 3000.0,
        dieselLowLimit = 5000.0,
        petrolPricePerLitre = 102.0,
        dieselPricePerLitre = 92.0,
      )

      val afterSettingsEdit = repository.settingsFlow.first()
      assertTrue(afterSettingsEdit.setupCompleted)
      assertEquals("Sunrise Fuel Hub", afterSettingsEdit.stationName)
      val tanks = repository.tankSummariesFlow.first()
      assertEquals(500.0, tanks[FuelType.PETROL]!!.currentStockLitres, 0.01)
      assertEquals(10000.0, tanks[FuelType.DIESEL]!!.currentStockLitres, 0.01)
      assertEquals(1, repository.salesFlow.first().size)
      assertEquals(1, repository.deliveriesFlow.first().size)

      // Resetting all local data re-enables the first-time setup screen
      repository.resetAllData()
      assertFalse(repository.settingsFlow.first().setupCompleted)
      assertEquals(0.0, repository.tankSummariesFlow.first()[FuelType.PETROL]!!.currentStockLitres, 0.01)
    }

  @Test
  fun `Room MIGRATION_4_5 and MIGRATION_5_6 preserve v4 installations as setupCompleted true`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbFile = File(context.cacheDir, "migration_v4_v6_test_${System.nanoTime()}.db")
    if (dbFile.exists()) dbFile.delete()

    val now = System.currentTimeMillis()
    val helperConfig =
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(dbFile.absolutePath)
        .callback(
          object : SupportSQLiteOpenHelper.Callback(4) {
            override fun onCreate(db: SupportSQLiteDatabase) {
              db.execSQL(
                "CREATE TABLE IF NOT EXISTS `app_settings` (`id` INTEGER NOT NULL, `stationName` TEXT NOT NULL, `currencySymbol` TEXT NOT NULL, `themeMode` TEXT NOT NULL, PRIMARY KEY(`id`))"
              )
              db.execSQL(
                "CREATE TABLE IF NOT EXISTS `fuel_tanks` (`fuelType` TEXT NOT NULL, `capacityLitres` REAL NOT NULL, `initialStockLitres` REAL NOT NULL, `currentStockLitres` REAL NOT NULL, `lowStockLimitLitres` REAL NOT NULL, `defaultPricePerLitre` REAL NOT NULL, `lastUpdatedMillis` INTEGER NOT NULL, PRIMARY KEY(`fuelType`))"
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
              db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_fuel_margin_configs_effectiveDateKey` ON `fuel_margin_configs` (`effectiveDateKey`)")
              db.execSQL(
                "CREATE TABLE IF NOT EXISTS `other_incomes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `source` TEXT NOT NULL, `amount` REAL NOT NULL, `dateMillis` INTEGER NOT NULL, `note` TEXT NOT NULL)"
              )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
          }
        )
        .build()

    val v4Helper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
    val writable = v4Helper.writableDatabase
    writable.execSQL("INSERT INTO `app_settings` VALUES (1, 'Existing Station', '₹', 'DARK')")
    writable.execSQL(
      "INSERT INTO `fuel_tanks` VALUES ('PETROL', 20000.0, 5000.0, 5000.0, 2000.0, 100.0, $now)"
    )
    writable.execSQL(
      "INSERT INTO `fuel_tanks` VALUES ('DIESEL', 30000.0, 8000.0, 8000.0, 3000.0, 90.0, $now)"
    )
    v4Helper.close()

    val migratedDb =
      Room.databaseBuilder(context, FuelDeskDatabase::class.java, dbFile.absolutePath)
        .addMigrations(
          FuelDeskDatabase.MIGRATION_1_2,
          FuelDeskDatabase.MIGRATION_2_3,
          FuelDeskDatabase.MIGRATION_3_4,
          FuelDeskDatabase.MIGRATION_4_5,
          FuelDeskDatabase.MIGRATION_5_6,
          FuelDeskDatabase.MIGRATION_6_7,
          FuelDeskDatabase.MIGRATION_7_8,
          FuelDeskDatabase.MIGRATION_8_9,
        )
        .allowMainThreadQueries()
        .build()
    try {
      val migratedRepo = FuelDeskRepository(migratedDb.fuelDeskDao())
      val settings = migratedRepo.settingsFlow.first()
      assertTrue(settings.setupCompleted)
      assertEquals("Existing Station", settings.stationName)
      assertEquals(5000.0, migratedRepo.tankSummariesFlow.first()[FuelType.PETROL]!!.baseOpeningStockLitres, 0.01)
      assertEquals(5000.0, migratedRepo.tankSummariesFlow.first()[FuelType.PETROL]!!.currentStockLitres, 0.01)
    } finally {
      migratedDb.close()
      dbFile.delete()
    }
  }

  @Test
  fun `Room MIGRATION_5_6 migrates v5 schema cleanly preserving opening stock setup state deliveries sales and adjustments`() =
    runTest {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbFile = File(context.cacheDir, "migration_v5_v6_test_${System.nanoTime()}.db")
      if (dbFile.exists()) dbFile.delete()

      val now = System.currentTimeMillis()
      val helperConfig =
        SupportSQLiteOpenHelper.Configuration.builder(context)
          .name(dbFile.absolutePath)
          .callback(
            object : SupportSQLiteOpenHelper.Callback(5) {
              override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `app_settings` (`id` INTEGER NOT NULL, `stationName` TEXT NOT NULL, `currencySymbol` TEXT NOT NULL, `themeMode` TEXT NOT NULL, `initialSetupCompleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `fuel_tanks` (`fuelType` TEXT NOT NULL, `capacityLitres` REAL NOT NULL, `initialStockLitres` REAL NOT NULL, `currentStockLitres` REAL NOT NULL, `lowStockLimitLitres` REAL NOT NULL, `defaultPricePerLitre` REAL NOT NULL, `lastUpdatedMillis` INTEGER NOT NULL, PRIMARY KEY(`fuelType`))"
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
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_fuel_margin_configs_effectiveDateKey` ON `fuel_margin_configs` (`effectiveDateKey`)")
                db.execSQL(
                  "CREATE TABLE IF NOT EXISTS `other_incomes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `source` TEXT NOT NULL, `amount` REAL NOT NULL, `dateMillis` INTEGER NOT NULL, `note` TEXT NOT NULL)"
                )
              }

              override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            }
          )
          .build()

      val v5Helper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
      val writable = v5Helper.writableDatabase
      writable.execSQL("INSERT INTO `app_settings` VALUES (1, 'V5 Station', '₹', 'DARK', 1)")
      writable.execSQL(
        "INSERT INTO `fuel_tanks` VALUES ('PETROL', 25000.0, 5000.0, 480.0, 2000.0, 102.0, $now)"
      )
      writable.execSQL(
        "INSERT INTO `fuel_tanks` VALUES ('DIESEL', 30000.0, 8000.0, 8500.0, 3000.0, 91.0, $now)"
      )
      writable.execSQL(
        "INSERT INTO `fuel_deliveries` (`fuelType`, `litresReceived`, `purchaseAmount`, `timestampMillis`, `note`) VALUES ('PETROL', 10000.0, 950000.0, $now, 'Refill')"
      )
      writable.execSQL(
        "INSERT INTO `fuel_sales` (`fuelType`, `litresSold`, `totalAmount`, `paymentMethod`, `timestampMillis`, `note`) VALUES ('PETROL', 14500.0, 1450000.0, 'CASH', $now, 'Day sales')"
      )
      writable.execSQL(
        "INSERT INTO `stock_adjustments` (`fuelType`, `previousStockLitres`, `newStockLitres`, `deltaLitres`, `timestampMillis`, `reason`) VALUES ('PETROL', 500.0, 480.0, -20.0, $now, 'Dip reading')"
      )
      v5Helper.close()

      val migratedDb =
        Room.databaseBuilder(context, FuelDeskDatabase::class.java, dbFile.absolutePath)
          .addMigrations(
            FuelDeskDatabase.MIGRATION_5_6,
            FuelDeskDatabase.MIGRATION_6_7,
            FuelDeskDatabase.MIGRATION_7_8,
            FuelDeskDatabase.MIGRATION_8_9,
          )
          .allowMainThreadQueries()
          .build()
      try {
        val migratedRepo = FuelDeskRepository(migratedDb.fuelDeskDao())
        val settings = migratedRepo.settingsFlow.first()
        assertTrue(settings.setupCompleted)
        assertEquals("V5 Station", settings.stationName)
        val tanks = migratedRepo.tankSummariesFlow.first()
        val petrol = tanks[FuelType.PETROL]!!
        assertEquals(5000.0, petrol.baseOpeningStockLitres, 0.01)
        assertEquals(10000.0, petrol.totalReceivedLitres, 0.01)
        assertEquals(14500.0, petrol.totalSoldLitres, 0.01)
        assertEquals(-20.0, petrol.totalAdjustedLitres, 0.01)
        assertEquals(480.0, petrol.currentStockLitres, 0.01)
      } finally {
        migratedDb.close()
        dbFile.delete()
      }
    }

  @Test
  @Config(sdk = [36], shadows = [TestShadowPdfDocument::class])
  fun `Section 10 scenario keeps multi-day Opening Stock carry-forward consistent across Dashboard Stock Closing Excel and PDF`() =
    runTest {
      repository.initializeDefaults()
      val today = System.currentTimeMillis()
      val day1 = DateTimeUtils.startOfDayMillis(DateTimeUtils.addDays(today, -1)) + 3_600_000L
      val day2 = DateTimeUtils.startOfDayMillis(today) + 3_600_000L

      // First-time setup: Petrol Opening Stock = 5,000 L
      repository.completeFirstTimeSetup(
        stationName = "Verification Pump",
        petrolOpeningStock = 5000.0,
        dieselOpeningStock = 6000.0,
        petrolCapacity = 25000.0,
        dieselCapacity = 30000.0,
        petrolLowLimit = 1000.0,
        dieselLowLimit = 1000.0,
      )

      // Day 1: Received +10,000 L, Sold -14,500 L -> Closing = 500 L
      repository.recordDelivery(
        FuelDeliveryEntity(
          fuelType = FuelType.PETROL,
          litresReceived = 10000.0,
          purchaseAmount = 950000.0,
          timestampMillis = day1,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 14500.0,
          totalAmount = 1522500.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = day1 + 1000L,
        )
      )

      // Day 2 (Today): Received +2,000 L, Sold -1,500 L -> Opening 500 L, Closing 1,000 L
      repository.recordDelivery(
        FuelDeliveryEntity(
          fuelType = FuelType.PETROL,
          litresReceived = 2000.0,
          purchaseAmount = 190000.0,
          timestampMillis = day2,
        )
      )
      repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 1500.0,
          totalAmount = 157500.0,
          paymentMethod = PaymentMethod.UPI,
          timestampMillis = day2 + 1000L,
        )
      )

      val settings = repository.settingsFlow.first()

      // Day 1 checks across Report & Daily Closing
      val day1Report = repository.observeReport(ReportPeriod.DAILY, day1, day1).first()
      val day1Closing = repository.observeDailyClosing(day1).first()
      assertEquals(5000.0, day1Report.fuelStockSummary.petrol.openingStockLitres, 0.001)
      assertEquals(10000.0, day1Report.fuelStockSummary.petrol.totalReceivedLitres, 0.001)
      assertEquals(14500.0, day1Report.fuelStockSummary.petrol.totalSoldLitres, 0.001)
      assertEquals(500.0, day1Report.fuelStockSummary.petrol.closingStockLitres, 0.001)
      assertEquals(5000.0, day1Closing.petrolOpening, 0.001)
      assertEquals(500.0, day1Closing.petrolClosing, 0.001)

      // Day 2 checks across Dashboard, Stock, Daily Closing, Report, Profit Summary, CSV, Excel, and PDF
      val dashboard = repository.dashboardSummaryFlow.first()
      val tankSummaries = repository.tankSummariesFlow.first()
      val day2Closing = repository.observeDailyClosing(day2).first()
      val day2Report = repository.observeReport(ReportPeriod.DAILY, day2, day2).first()
      val day2Profit = repository.observeProfitSummary(ProfitPeriodFilter.TODAY, day2, day2).first()

      assertEquals(500.0, dashboard.petrolTank.openingStockToday, 0.001)
      assertEquals(1000.0, dashboard.petrolTank.currentStockLitres, 0.001)
      assertEquals(500.0, tankSummaries[FuelType.PETROL]!!.openingStockToday, 0.001)
      assertEquals(1000.0, tankSummaries[FuelType.PETROL]!!.currentStockLitres, 0.001)
      assertEquals(500.0, day2Closing.petrolOpening, 0.001)
      assertEquals(2000.0, day2Closing.petrolReceived, 0.001)
      assertEquals(1500.0, day2Closing.petrolSold, 0.001)
      assertEquals(1000.0, day2Closing.petrolClosing, 0.001)
      assertEquals(500.0, day2Report.fuelStockSummary.petrol.openingStockLitres, 0.001)
      assertEquals(2000.0, day2Report.fuelStockSummary.petrol.totalReceivedLitres, 0.001)
      assertEquals(1500.0, day2Report.fuelStockSummary.petrol.totalSoldLitres, 0.001)
      assertEquals(1000.0, day2Report.fuelStockSummary.petrol.closingStockLitres, 0.001)
      assertEquals(day2Report.fuelStockSummary, day2Profit.fuelStockSummary)

      // Excel check for Day 2
      val xlsxOut = ByteArrayOutputStream()
      com.example.util.ProfitReportExporter.writeProfitExcel(day2Profit, settings, xlsxOut)
      val entries = mutableMapOf<String, String>()
      ZipInputStream(ByteArrayInputStream(xlsxOut.toByteArray())).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }
      val sheetXml = entries["xl/worksheets/sheet1.xml"]!!
      assertFalse(sheetXml.contains("Initial Stock"))
      assertTrue(sheetXml.contains("FUEL STOCK SUMMARY"))
      assertTrue(sheetXml.contains("<v>500</v>"))
      assertTrue(sheetXml.contains("<v>2000</v>"))
      assertTrue(sheetXml.contains("<v>1500</v>"))
      assertTrue(sheetXml.contains("<v>1000</v>"))

      // PDF check for Day 2
      TestShadowPdfDocument.drawnTexts.clear()
      com.example.util.ReportPdfGenerator.writeReportPdf(day2Report, settings, ByteArrayOutputStream())
      val drawn = TestShadowPdfDocument.drawnTexts.toList()
      assertFalse(drawn.any { it.contains("Initial Stock") })
      assertTrue(drawn.any { it.contains("FUEL STOCK SUMMARY") })
      assertTrue(drawn.any { it.contains("500 L") })
      assertTrue(drawn.any { it.contains("2,000 L") })
      assertTrue(drawn.any { it.contains("1,500 L") })
      assertTrue(drawn.any { it.contains("1,000 L") })

      // Manual Dip adjustment (Update Reading to 950 L -> -50 L dip variance) without altering deliveries/sales
      repository.updateManualStock(FuelType.PETROL, 950.0, "Dip calibration")
      val postDipTanks = repository.tankSummariesFlow.first()
      val postDipReport = repository.observeReport(ReportPeriod.DAILY, day2, day2).first()
      assertEquals(950.0, postDipTanks[FuelType.PETROL]!!.currentStockLitres, 0.001)
      assertEquals(12000.0, postDipTanks[FuelType.PETROL]!!.totalReceivedLitres, 0.001)
      assertEquals(16000.0, postDipTanks[FuelType.PETROL]!!.totalSoldLitres, 0.001)
      assertEquals(-50.0, postDipReport.fuelStockSummary.petrol.adjustmentsLitres, 0.001)
      assertEquals(950.0, postDipReport.fuelStockSummary.petrol.closingStockLitres, 0.001)
    }

  @Implements(android.graphics.pdf.PdfDocument::class)
  class TestShadowPdfDocument {
    companion object {
      @Volatile
      var lastPageCount: Int = 0
      val drawnTexts: MutableList<String> = mutableListOf()
    }

    private var closed = false
    private var openPage: android.graphics.pdf.PdfDocument.Page? = null
    private val finishedInfos = mutableListOf<android.graphics.pdf.PdfDocument.PageInfo>()

    @Implementation
    fun __constructor__() {
      closed = false
      openPage = null
      finishedInfos.clear()
    }

    @Implementation
    fun startPage(pageInfo: android.graphics.pdf.PdfDocument.PageInfo): android.graphics.pdf.PdfDocument.Page {
      check(!closed) { "document is closed!" }
      check(openPage == null) { "previous page not finished" }
      val bmp =
        Bitmap.createBitmap(
          pageInfo.pageWidth.coerceAtLeast(1),
          pageInfo.pageHeight.coerceAtLeast(1),
          Bitmap.Config.ARGB_8888,
        )
      val canvas =
        object : Canvas(bmp) {
          override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
            drawnTexts.add(text)
            super.drawText(text, x, y, paint)
          }

          override fun drawText(
            text: CharSequence,
            start: Int,
            end: Int,
            x: Float,
            y: Float,
            paint: Paint,
          ) {
            drawnTexts.add(text.subSequence(start, end).toString())
            super.drawText(text, start, end, x, y, paint)
          }

          override fun drawText(text: String, start: Int, end: Int, x: Float, y: Float, paint: Paint) {
            drawnTexts.add(text.substring(start, end))
            super.drawText(text, start, end, x, y, paint)
          }
        }
      val page =
        ReflectionHelpers.callConstructor(
          android.graphics.pdf.PdfDocument.Page::class.java,
          ReflectionHelpers.ClassParameter.from(Canvas::class.java, canvas),
          ReflectionHelpers.ClassParameter.from(android.graphics.pdf.PdfDocument.PageInfo::class.java, pageInfo),
        )
      openPage = page
      return page
    }

    @Implementation
    fun finishPage(page: android.graphics.pdf.PdfDocument.Page) {
      check(!closed) { "document is closed!" }
      check(openPage === page) { "page was not started by this document" }
      finishedInfos.add(page.info)
      openPage = null
      lastPageCount = finishedInfos.size
    }

    @Implementation
    fun getPages(): List<android.graphics.pdf.PdfDocument.PageInfo> = finishedInfos.toList()

    @Implementation
    fun writeTo(out: java.io.OutputStream) {
      check(!closed) { "document is closed!" }
      check(openPage == null) { "cannot write while a page is open" }
      val payload =
        "%PDF-1.4\n% Robolectric test PDF (${finishedInfos.size} pages)\n%%EOF\n"
      out.write(payload.toByteArray(Charsets.US_ASCII))
    }

    @Implementation
    fun close() {
      closed = true
    }
  }

  private fun parseCsvColumns(line: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
      val ch = line[i]
      if (ch == '"') {
        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
          current.append('"')
          i += 1
        } else {
          inQuotes = !inQuotes
        }
      } else if (ch == ',' && !inQuotes) {
        result.add(current.toString())
        current.clear()
      } else {
        current.append(ch)
      }
      i += 1
    }
    result.add(current.toString())
    return result
  }

  private fun createSampleJpegBytes(width: Int, height: Int): ByteArray {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(Color.rgb(245, 110, 20))
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
    bmp.recycle()
    return out.toByteArray()
  }

  class TestImageContentProvider : ContentProvider() {
    companion object {
      @Volatile
      var payload: ByteArray = ByteArray(0)
    }

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
      val tmp = java.io.File.createTempFile("provider_test_", ".jpg", context!!.cacheDir)
      tmp.writeBytes(payload)
      return ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
      uri: Uri,
      projection: Array<out String>?,
      selection: String?,
      selectionArgs: Array<out String>?,
      sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String = "image/jpeg"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
      uri: Uri,
      values: ContentValues?,
      selection: String?,
      selectionArgs: Array<out String>?,
    ): Int = 0
  }
}
