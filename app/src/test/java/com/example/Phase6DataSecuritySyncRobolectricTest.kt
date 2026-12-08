package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CleanupPreview
import com.example.data.local.DataRetentionManager
import com.example.data.local.FuelDeskDatabase
import com.example.data.local.TombstonePurgeCounts
import com.example.data.model.AppSettingsEntity
import com.example.data.model.CreditDashboardSummary
import com.example.data.model.CreditPaymentEntity
import com.example.data.model.CreditRecordEntity
import com.example.data.model.CreditStatus
import com.example.data.model.DailyClosingEntity
import com.example.data.model.EmployeeEntity
import com.example.data.model.ExpenseEntity
import com.example.data.model.FuelDeliveryEntity
import com.example.data.model.FuelMarginEntity
import com.example.data.model.FuelPeriodStockDetail
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelStockReportSummary
import com.example.data.model.FuelTankEntity
import com.example.data.model.FuelType
import com.example.data.model.LOCAL_WORKSPACE_SCOPE
import com.example.data.model.MemberPermissions
import com.example.data.model.OtherIncomeEntity
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentSummary
import com.example.data.model.ProfitCalculatorSummary
import com.example.data.model.ProfitPeriodFilter
import com.example.data.model.PumpReportData
import com.example.data.model.PumpRole
import com.example.data.model.ReportPeriod
import com.example.data.model.StockAdjustmentEntity
import com.example.data.model.SyncState
import com.example.data.model.TankSummary
import com.example.data.remote.FirebaseUsageSnapshot
import com.example.data.remote.FirebaseUsageTracker
import com.example.data.remote.OperationType
import com.example.data.remote.PumpSyncCoordinator
import com.example.data.remote.PumpSyncRemoteDataSource
import com.example.data.remote.RemoteCreditPaymentDoc
import com.example.data.remote.RemoteCreditRecordDoc
import com.example.data.remote.RemoteDailyClosingDoc
import com.example.data.remote.RemoteEmployeeDoc
import com.example.data.remote.RemoteExpenseDoc
import com.example.data.remote.RemoteFuelDeliveryDoc
import com.example.data.remote.RemoteFuelSaleDoc
import com.example.data.remote.RemoteMarginConfigDoc
import com.example.data.remote.RemoteOtherIncomeDoc
import com.example.data.remote.RemotePumpFullDownload
import com.example.data.remote.RemotePumpSnapshotBatch
import com.example.data.remote.RemoteStockAdjustmentDoc
import com.example.data.remote.RemoteStockSummaryDoc
import com.example.data.remote.RemoteTankConfigDoc
import androidx.compose.runtime.collectAsState
import com.example.data.remote.SyncWorkScheduler
import com.example.data.remote.handleFirestoreError
import com.example.data.remote.maskEmail
import com.example.data.repository.FuelDeskRepository
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.viewmodel.AccountUiState
import com.example.ui.viewmodel.PumpWorkspaceUiState
import com.example.ui.viewmodel.ReportFilterState
import com.example.util.CreditReportExporter
import com.example.util.ProfitReportExporter
import com.example.util.ReportExcelGenerator
import com.example.util.ReportPdfGenerator
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.Timestamp
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Date
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase6DataSecuritySyncRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private class InMemoryPhase6Cloud(private val usageTracker: FirebaseUsageTracker? = null) {
    val tankConfigs = linkedMapOf<String, MutableMap<FuelType, RemoteTankConfigDoc>>()
    val stockSummaries = linkedMapOf<String, MutableMap<FuelType, RemoteStockSummaryDoc>>()
    val sales = linkedMapOf<String, MutableMap<String, RemoteFuelSaleDoc>>()
    val deliveries = linkedMapOf<String, MutableMap<String, RemoteFuelDeliveryDoc>>()
    val adjustments = linkedMapOf<String, MutableMap<String, RemoteStockAdjustmentDoc>>()
    val expenses = linkedMapOf<String, MutableMap<String, RemoteExpenseDoc>>()
    val creditRecords = linkedMapOf<String, MutableMap<String, RemoteCreditRecordDoc>>()
    val creditPayments = linkedMapOf<String, MutableMap<String, RemoteCreditPaymentDoc>>()
    val changes = MutableSharedFlow<String>(extraBufferCapacity = 32)
    var transientFailCount = 0
    var fullPullCount = 0
    var deltaPullCount = 0
    var purgedCloudTombstonesCount = 0

    @Synchronized
    fun recomputeSummary(pumpId: String, fuel: FuelType, syncId: String, uid: String, name: String) {
      val opening = tankConfigs[pumpId]?.get(fuel)?.openingStockLitres ?: 0.0
      val received = deliveries[pumpId]?.values?.filter { !it.deleted && it.fuelType == fuel.name }?.sumOf { it.litresReceived } ?: 0.0
      val sold = sales[pumpId]?.values?.filter { !it.deleted && it.fuelType == fuel.name }?.sumOf { it.litresSold } ?: 0.0
      val adj = adjustments[pumpId]?.values?.filter { !it.deleted && it.fuelType == fuel.name }?.sumOf { it.deltaLitres } ?: 0.0
      stockSummaries.getOrPut(pumpId) { linkedMapOf() }[fuel] =
        RemoteStockSummaryDoc(
          pumpId = pumpId,
          fuelType = fuel.name,
          openingStockLitres = opening,
          totalReceivedLitres = received,
          totalSoldLitres = sold,
          totalAdjustedLitres = adj,
          currentStockLitres = opening + received - sold + adj,
          lastEventSyncId = syncId,
          updatedByUid = uid,
          updatedByName = name,
          updatedAt = Timestamp.now(),
        )
    }

    fun dataSource(): PumpSyncRemoteDataSource =
      object : PumpSyncRemoteDataSource {
        override val isAvailable: Boolean = true

        override fun observeCollections(pumpId: String, permissions: MemberPermissions): Flow<RemotePumpSnapshotBatch> =
          changes.map { changedPump ->
            if (changedPump != pumpId) RemotePumpSnapshotBatch(fromCache = false)
            else RemotePumpSnapshotBatch(
              fromCache = false,
              tankConfigs = tankConfigs[pumpId]?.values?.toList(),
              stockSummaries = stockSummaries[pumpId]?.values?.toList(),
              sales = if (permissions.canRecordSales || permissions.canViewReports) sales[pumpId]?.values?.toList() else null,
              deliveries = if (permissions.canManageStock || permissions.canViewReports) deliveries[pumpId]?.values?.toList() else null,
              adjustments = if (permissions.canManageStock || permissions.canViewReports) adjustments[pumpId]?.values?.toList() else null,
              expenses = if (permissions.canManageExpenses || permissions.canViewReports) expenses[pumpId]?.values?.toList() else null,
              creditRecords = if (permissions.canManageCredit) creditRecords[pumpId]?.values?.toList() else null,
              creditPayments = if (permissions.canManageCredit) creditPayments[pumpId]?.values?.toList() else null,
            )
          }

        override suspend fun fetchFullSnapshot(pumpId: String, permissions: MemberPermissions): Result<RemotePumpFullDownload> {
          fullPullCount++
          val allSales = if (permissions.canRecordSales || permissions.canViewReports) sales[pumpId]?.values?.toList().orEmpty() else emptyList()
          val allDel = if (permissions.canManageStock || permissions.canViewReports) deliveries[pumpId]?.values?.toList().orEmpty() else emptyList()
          val allTanks = tankConfigs[pumpId]?.values?.toList().orEmpty()
          val allSum = stockSummaries[pumpId]?.values?.toList().orEmpty()
          usageTracker?.recordReads((allSales.size + allDel.size + allTanks.size + allSum.size).toLong())
          return Result.success(
            RemotePumpFullDownload(
              tankConfigs = allTanks,
              stockSummaries = allSum,
              sales = allSales,
              deliveries = allDel,
              adjustments = adjustments[pumpId]?.values?.toList().orEmpty(),
              expenses = expenses[pumpId]?.values?.toList().orEmpty(),
              creditRecords = creditRecords[pumpId]?.values?.toList().orEmpty(),
              creditPayments = creditPayments[pumpId]?.values?.toList().orEmpty(),
            )
          )
        }

        override suspend fun fetchDeltaSnapshot(pumpId: String, permissions: MemberPermissions, sinceServerMillis: Long): Result<RemotePumpFullDownload> {
          deltaPullCount++
          val cutoff = (sinceServerMillis - 60_000L).coerceAtLeast(0L)
          val deltaSales = sales[pumpId]?.values?.filter { (it.updatedAt?.toDate()?.time ?: it.clientUpdatedAt) > cutoff }.orEmpty()
          val deltaDel = deliveries[pumpId]?.values?.filter { (it.updatedAt?.toDate()?.time ?: it.clientUpdatedAt) > cutoff }.orEmpty()
          val tanks = tankConfigs[pumpId]?.values?.toList().orEmpty()
          val sums = stockSummaries[pumpId]?.values?.toList().orEmpty()
          usageTracker?.recordReads((deltaSales.size + deltaDel.size + tanks.size + sums.size).toLong())
          return Result.success(
            RemotePumpFullDownload(
              tankConfigs = tanks,
              stockSummaries = sums,
              sales = deltaSales,
              deliveries = deltaDel,
            )
          )
        }

        override suspend fun purgeOldTombstones(pumpId: String, cutoffMillis: Long): Result<Int> {
          var deleted = 0
          val sMap = sales[pumpId]
          if (sMap != null) {
            val keys = sMap.filter { (_, doc) -> doc.deleted && (doc.deletedAtMillis ?: 0L) in 1L until cutoffMillis }.keys.toList()
            keys.forEach { sMap.remove(it); deleted++ }
          }
          purgedCloudTombstonesCount += deleted
          usageTracker?.recordDeletes(deleted.toLong())
          return Result.success(deleted)
        }

        override suspend fun upsertTankConfigAndSummary(pumpId: String, tank: FuelTankEntity, actorUid: String, actorName: String): Result<Long> {
          tankConfigs.getOrPut(pumpId) { linkedMapOf() }[tank.fuelType] =
            RemoteTankConfigDoc(
              pumpId = pumpId,
              fuelType = tank.fuelType.name,
              capacityLitres = tank.capacityLitres,
              openingStockLitres = tank.openingStockLitres,
              lowStockLimitLitres = tank.lowStockLimitLitres,
              defaultPricePerLitre = tank.defaultPricePerLitre,
              clientCreatedAt = tank.clientCreatedAtMillis,
              clientUpdatedAt = tank.clientUpdatedAtMillis,
              updatedAt = Timestamp.now(),
            )
          recomputeSummary(pumpId, tank.fuelType, tank.syncId, actorUid, actorName)
          usageTracker?.recordWrites(2L)
          changes.tryEmit(pumpId)
          return Result.success(System.currentTimeMillis())
        }

        override suspend fun upsertSaleAndSummary(pumpId: String, sale: FuelSaleEntity, actorUid: String, actorName: String): Result<Long> {
          if (transientFailCount > 0) {
            transientFailCount--
            return Result.failure(FirebaseNetworkException("Simulated transient offline network"))
          }
          sales.getOrPut(pumpId) { linkedMapOf() }[sale.syncId] =
            RemoteFuelSaleDoc(
              syncId = sale.syncId,
              pumpId = pumpId,
              fuelType = sale.fuelType.name,
              litresSold = sale.litresSold,
              totalAmount = sale.totalAmount,
              paymentMethod = sale.paymentMethod.name,
              timestampMillis = sale.timestampMillis,
              note = sale.note,
              deleted = sale.isDeleted,
              deletedAtMillis = sale.deletedAtMillis,
              clientCreatedAt = sale.clientCreatedAtMillis,
              clientUpdatedAt = sale.clientUpdatedAtMillis,
              updatedAt = Timestamp.now(),
            )
          recomputeSummary(pumpId, sale.fuelType, sale.syncId, actorUid, actorName)
          usageTracker?.recordWrites(2L)
          changes.tryEmit(pumpId)
          return Result.success(System.currentTimeMillis())
        }

        override suspend fun upsertDeliveryAndSummary(pumpId: String, delivery: FuelDeliveryEntity, actorUid: String, actorName: String): Result<Long> {
          deliveries.getOrPut(pumpId) { linkedMapOf() }[delivery.syncId] =
            RemoteFuelDeliveryDoc(
              syncId = delivery.syncId,
              pumpId = pumpId,
              fuelType = delivery.fuelType.name,
              litresReceived = delivery.litresReceived,
              purchaseAmount = delivery.purchaseAmount,
              timestampMillis = delivery.timestampMillis,
              note = delivery.note,
              deleted = delivery.isDeleted,
              deletedAtMillis = delivery.deletedAtMillis,
              clientCreatedAt = delivery.clientCreatedAtMillis,
              clientUpdatedAt = delivery.clientUpdatedAtMillis,
              updatedAt = Timestamp.now(),
            )
          recomputeSummary(pumpId, delivery.fuelType, delivery.syncId, actorUid, actorName)
          usageTracker?.recordWrites(2L)
          changes.tryEmit(pumpId)
          return Result.success(System.currentTimeMillis())
        }

        override suspend fun upsertAdjustmentAndSummary(pumpId: String, adjustment: StockAdjustmentEntity, actorUid: String, actorName: String): Result<Long> = Result.success(System.currentTimeMillis())
        override suspend fun upsertExpense(pumpId: String, expense: ExpenseEntity, actorUid: String, actorName: String): Result<Long> = Result.success(System.currentTimeMillis())
        override suspend fun upsertEmployee(pumpId: String, employee: EmployeeEntity, actorUid: String, actorName: String): Result<Long> = Result.success(System.currentTimeMillis())
        override suspend fun upsertDailyClosing(pumpId: String, closing: DailyClosingEntity, actorUid: String, actorName: String): Result<Long> = Result.success(System.currentTimeMillis())
        override suspend fun upsertMarginConfig(pumpId: String, margin: FuelMarginEntity, actorUid: String, actorName: String): Result<Long> = Result.success(System.currentTimeMillis())
        override suspend fun upsertOtherIncome(pumpId: String, income: OtherIncomeEntity, actorUid: String, actorName: String): Result<Long> = Result.success(System.currentTimeMillis())
        override suspend fun upsertCreditRecord(pumpId: String, record: CreditRecordEntity, actorUid: String, actorName: String): Result<Long> = Result.success(System.currentTimeMillis())
        override suspend fun upsertCreditPayment(pumpId: String, payment: CreditPaymentEntity, actorUid: String, actorName: String): Result<Long> = Result.success(System.currentTimeMillis())
      }
  }

  private fun newInMemoryDb(context: Context): FuelDeskDatabase =
    Room.inMemoryDatabaseBuilder(context, FuelDeskDatabase::class.java)
      .allowMainThreadQueries()
      .build()

  @Test
  fun test1_sixMonthRetentionCleanupSafetyAndScopeIsolation(): Unit = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = newInMemoryDb(context)
    val dao = db.fuelDeskDao()
    val cloud = InMemoryPhase6Cloud()

    try {
      val now = 1_800_000_000_000L
      val oldDeletedMs = now - (200L * 24 * 60 * 60 * 1000) // 200 days ago (> 180d)
      val recentDeletedMs = now - (30L * 24 * 60 * 60 * 1000) // 30 days ago (< 180d)
      val pumpA = "PUMP-6M0001"
      val pumpB = "PUMP-OTHER2"

      dao.ensureDefaultsInitialized(pumpA)
      dao.ensureDefaultsInitialized(pumpB)

      // 1. Active old business records (300d old) -> MUST NEVER BE DELETED
      dao.insertSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 50.0,
          totalAmount = 5000.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = now - (300L * 24 * 60 * 60 * 1000),
          workspaceScope = pumpA,
          syncId = "active_old_sale",
          syncState = SyncState.SYNCED,
          isDeleted = false,
        )
      )
      val activeCreditId =
        dao.insertCreditRecord(
          CreditRecordEntity(
            personName = "Fleet Customer",
            creditAmount = 12000.0,
            creditDateMillis = now - (300L * 24 * 60 * 60 * 1000),
            workspaceScope = pumpA,
            syncId = "active_old_credit",
            syncState = SyncState.SYNCED,
            isDeleted = false,
          )
        )

      // 2. >180d synced tombstones in pumpA -> MUST BE CLEANED AFTER CONFIRMATION
      dao.insertSale(
        FuelSaleEntity(
          fuelType = FuelType.DIESEL,
          litresSold = 20.0,
          totalAmount = 1800.0,
          paymentMethod = PaymentMethod.UPI,
          timestampMillis = oldDeletedMs,
          workspaceScope = pumpA,
          syncId = "expired_tombstone_sale",
          syncState = SyncState.SYNCED,
          isDeleted = true,
          deletedAtMillis = oldDeletedMs,
        )
      )
      dao.insertExpense(
        ExpenseEntity(
          category = "Misc",
          amount = 200.0,
          paymentMethod = PaymentMethod.CASH,
          dateMillis = oldDeletedMs,
          workspaceScope = pumpA,
          syncId = "expired_tombstone_expense",
          syncState = SyncState.SYNCED,
          isDeleted = true,
          deletedAtMillis = oldDeletedMs,
        )
      )
      val expCreditId =
        dao.insertCreditRecord(
          CreditRecordEntity(
            personName = "Old Tombstone Credit",
            creditAmount = 500.0,
            creditDateMillis = oldDeletedMs,
            workspaceScope = pumpA,
            syncId = "expired_tombstone_credit",
            syncState = SyncState.SYNCED,
            isDeleted = true,
            deletedAtMillis = oldDeletedMs,
          )
        )
      dao.insertCreditPayment(
        CreditPaymentEntity(
          creditRecordId = expCreditId,
          creditSyncId = "expired_tombstone_credit",
          amountPaid = 500.0,
          paymentDateMillis = oldDeletedMs,
          workspaceScope = pumpA,
          syncId = "expired_tombstone_payment",
          syncState = SyncState.SYNCED,
          isDeleted = true,
          deletedAtMillis = oldDeletedMs,
        )
      )

      // 3. Protected tombstones (<180d, PENDING_DELETE, and other workspace pumpB)
      dao.insertSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 10.0,
          totalAmount = 1000.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = recentDeletedMs,
          workspaceScope = pumpA,
          syncId = "recent_tombstone_sale",
          syncState = SyncState.SYNCED,
          isDeleted = true,
          deletedAtMillis = recentDeletedMs,
        )
      )
      dao.insertSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 15.0,
          totalAmount = 1500.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = oldDeletedMs,
          workspaceScope = pumpA,
          syncId = "pending_delete_tombstone_sale",
          syncState = SyncState.PENDING_DELETE,
          isDeleted = true,
          deletedAtMillis = oldDeletedMs,
        )
      )
      dao.insertSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 30.0,
          totalAmount = 3000.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = oldDeletedMs,
          workspaceScope = pumpB,
          syncId = "pump_b_expired_tombstone",
          syncState = SyncState.SYNCED,
          isDeleted = true,
          deletedAtMillis = oldDeletedMs,
        )
      )

      // 4. Temp export cache files (one >180d, one fresh)
      val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
      exportsDir.listFiles()?.forEach { it.delete() }
      val oldExport = File(exportsDir, "old_report.xlsx").apply {
        writeText("dummy_old_xlsx")
        setLastModified(oldDeletedMs)
      }
      val freshExport = File(exportsDir, "fresh_report.pdf").apply {
        writeText("dummy_fresh_pdf")
        setLastModified(now - 60_000L)
      }

      // 5. Cloud tombstone >180d
      cloud.sales.getOrPut(pumpA) { linkedMapOf() }["cloud_old_tomb"] =
        RemoteFuelSaleDoc(
          syncId = "cloud_old_tomb",
          pumpId = pumpA,
          deleted = true,
          deletedAtMillis = oldDeletedMs,
        )

      val manager = DataRetentionManager(context, dao, cloud.dataSource())
      val preview = manager.previewCleanup(activeScope = pumpA, isOwner = true, isOnline = true, nowMillis = now)

      assertEquals(4, preview.syncedTombstonesCount)
      assertEquals(1, preview.expiredExportFilesCount)
      assertEquals(2, preview.activeBusinessRecordsPreserved)
      assertEquals(1, preview.pendingSyncRecordsPreserved)
      assertTrue(preview.canPurgeCloudData)

      // Confirm preview made zero deletions
      assertNotNull(dao.getSaleBySyncId(pumpA, "expired_tombstone_sale"))
      assertTrue(oldExport.exists())

      // Execute confirmed cleanup
      val result =
        manager.executeConfirmedCleanup(
          activeScope = pumpA,
          ownerUid = "owner_1",
          isOwner = true,
          isOnline = true,
          includeCloudPurge = true,
          nowMillis = now,
        )

      assertEquals(4, result.purgedLocalTombstones)
      assertEquals(1, result.deletedExportFiles)
      assertEquals(1, result.purgedCloudTombstones)

      // Verify >180d synced tombstones & old export removed
      assertNull(dao.getSaleBySyncId(pumpA, "expired_tombstone_sale"))
      assertNull(dao.getExpenseBySyncId(pumpA, "expired_tombstone_expense"))
      assertNull(dao.getCreditRecordBySyncId(pumpA, "expired_tombstone_credit"))
      assertNull(dao.getCreditPaymentBySyncId(pumpA, "expired_tombstone_payment"))
      assertFalse(oldExport.exists())

      // Verify active data, <180d, pending delete, fresh export, and other pump untouched
      assertNotNull(dao.getSaleBySyncId(pumpA, "active_old_sale"))
      assertNotNull(dao.getCreditRecordBySyncId(pumpA, "active_old_credit"))
      assertTrue(activeCreditId > 0L)
      assertNotNull(dao.getSaleBySyncId(pumpA, "recent_tombstone_sale"))
      assertNotNull(dao.getSaleBySyncId(pumpA, "pending_delete_tombstone_sale"))
      assertNotNull(dao.getSaleBySyncId(pumpB, "pump_b_expired_tombstone"))
      assertTrue(freshExport.exists())
      assertTrue(freshExport.delete())
    } finally {
      db.close()
    }
  }

  @Test
  @Config(sdk = [36], shadows = [ExampleRobolectricTest.TestShadowPdfDocument::class])
  fun test2_excelAndPdfExportsAcrossPeriodsWithoutDuplicates() {
    val settings = AppSettingsEntity(stationName = "Highway Fuel Plaza", currencySymbol = "₹")
    val now = 1_750_000_000_000L
    val petrolTank =
      TankSummary(
        fuelType = FuelType.PETROL,
        capacityLitres = 20000.0,
        baseOpeningStockLitres = 5000.0,
        currentStockLitres = 6200.0,
        lowStockLimitLitres = 2000.0,
        defaultPricePerLitre = 102.0,
      )
    val dieselTank =
      TankSummary(
        fuelType = FuelType.DIESEL,
        capacityLitres = 25000.0,
        baseOpeningStockLitres = 8000.0,
        currentStockLitres = 9100.0,
        lowStockLimitLitres = 2500.0,
        defaultPricePerLitre = 92.0,
      )
    val profitSummary =
      ProfitCalculatorSummary(
        filter = ProfitPeriodFilter.THIS_MONTH,
        startMillis = now - 86_400_000L * 5,
        endMillis = now,
        petrolLitresSold = 800.0,
        petrolEarnings = 2400.0,
        dieselLitresSold = 900.0,
        dieselEarnings = 2250.0,
        totalFuelEarnings = 4650.0,
        otherIncome = 350.0,
        totalExpenses = 1000.0,
        estimatedNetEarnings = 4000.0,
        activePetrolMarginPerLitre = 3.0,
        activeDieselMarginPerLitre = 2.5,
        activeMarginEffectiveDateKey = "2025-06-15",
        petrolEffectiveAverageMargin = 3.0,
        dieselEffectiveAverageMargin = 2.5,
        hasMultipleMarginRatesInPeriod = false,
        hasAnyConfiguredMargin = true,
        dailyRows = emptyList(),
        otherIncomeEntries = emptyList(),
        marginHistory = emptyList(),
      )

    listOf(ReportPeriod.DAILY, ReportPeriod.MONTHLY, ReportPeriod.CUSTOM).forEach { period ->
      val report =
        PumpReportData(
          period = period,
          startMillis = now - 86_400_000L,
          endMillis = now,
          petrolLitresSold = 800.0,
          petrolSalesAmount = 81600.0,
          dieselLitresSold = 900.0,
          dieselSalesAmount = 82800.0,
          totalLitresSold = 1700.0,
          totalSalesAmount = 164400.0,
          salesCount = 12,
          totalExpensesAmount = 1000.0,
          expensesCount = 2,
          expensesByCategory = emptyList(),
          deliveries = listOf(FuelDeliveryEntity(fuelType = FuelType.PETROL, litresReceived = 2000.0, purchaseAmount = 190000.0, timestampMillis = now)),
          totalDeliveriesLitres = 2000.0,
          totalDeliveriesPurchaseAmount = 190000.0,
          paymentSummary = PaymentSummary(cashAmount = 100000.0, upiAmount = 64400.0),
          petrolTank = petrolTank,
          dieselTank = dieselTank,
          profitSummary = profitSummary,
          fuelStockSummary =
            FuelStockReportSummary(
              petrol = FuelPeriodStockDetail(FuelType.PETROL, 5000.0, 2000.0, 800.0, 0.0, 6200.0),
              diesel = FuelPeriodStockDetail(FuelType.DIESEL, 8000.0, 2000.0, 900.0, 0.0, 9100.0),
            ),
        )

      val xlsxBytes = ByteArrayOutputStream().also { ReportExcelGenerator.writeReportExcel(report, settings, it) }.toByteArray()
      val entries = linkedMapOf<String, String>()
      ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zin ->
        var e = zin.nextEntry
        while (e != null) {
          entries[e.name] = zin.readBytes().toString(Charsets.UTF_8)
          e = zin.nextEntry
        }
      }
      assertTrue(entries.containsKey("[Content_Types].xml"))
      assertTrue(entries.containsKey("xl/workbook.xml"))
      assertTrue(entries.containsKey("xl/styles.xml"))
      val sheetXml = entries["xl/worksheets/sheet1.xml"]!!
      assertTrue(sheetXml.contains("Highway Fuel Plaza"))
      assertTrue(sheetXml.contains("FUEL STOCK SUMMARY"))
      assertTrue(sheetXml.contains("164400"))

      val pdfBytes = ByteArrayOutputStream().also { ReportPdfGenerator.writeReportPdf(report, settings, it) }.toByteArray()
      assertTrue(pdfBytes.isNotEmpty())
      assertTrue(pdfBytes.copyOfRange(0, 4).toString(Charsets.US_ASCII) == "%PDF")
    }

    val profitXlsx = ByteArrayOutputStream().also { ProfitReportExporter.writeProfitExcel(profitSummary, settings, it) }.toByteArray()
    assertTrue(profitXlsx.size > 200)

    val creditSummary = CreditDashboardSummary(totalCreditGiven = 5000.0, totalPaymentsReceived = 2000.0, totalRemainingPending = 3000.0)
    val creditXlsx = ByteArrayOutputStream().also { CreditReportExporter.writeCreditExcel(creditSummary, settings, it) }.toByteArray()
    assertTrue(creditXlsx.size > 200)
  }

  @Test
  fun test3_firestoreErrorHandlerMasksEmailPii() {
    assertEquals("al***@example.com", maskEmail("alice.pump@example.com"))
    assertEquals("a***@b.co", maskEmail("a@b.co"))
    assertEquals("***", maskEmail("invalid_email"))
    assertNull(maskEmail("   "))
    assertNull(maskEmail(null))

    val sensitive = "sensitive.owner@fueldesk.in"
    val masked = maskEmail(sensitive)!!
    assertFalse("Raw email leaked in masked string: $masked", masked.contains(sensitive))
    assertEquals("se***@fueldesk.in", masked)

    val json =
      handleFirestoreError(
        exception = IllegalStateException("permission denied"),
        operationType = OperationType.WRITE,
        path = "petrolPumps/PUMP-123456/sales/s1",
        auth = null,
      )
    assertTrue(json.contains("\"operationType\":\"write\""))
    assertTrue(json.contains("petrolPumps\\/PUMP-123456\\/sales\\/s1") || json.contains("petrolPumps/PUMP-123456/sales/s1"))
    assertFalse(json.contains(sensitive))
  }

  private suspend fun awaitCondition(timeoutMs: Long = 3000L, predicate: suspend () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      if (predicate()) return
      delay(25L)
    }
    assertTrue("Timed out after ${timeoutMs}ms waiting for condition", predicate())
  }

  @Test
  fun test4_tenFirebaseSyncScenariosAndIncrementalDeltaTelemetry(): Unit = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbA = newInMemoryDb(context)
    val dbB = newInMemoryDb(context)
    val usageTracker = FirebaseUsageTracker(context)
    usageTracker.resetSessionCounters()
    val cloud = InMemoryPhase6Cloud(usageTracker)
    val pumpId = "PUMP-SYNC60"
    val dispatcher = UnconfinedTestDispatcher()
    val scheduler = SyncWorkScheduler {}

    val coordA = PumpSyncCoordinator(dbA.fuelDeskDao(), cloud.dataSource(), scheduler, dispatcher, usageTracker)
    val coordB = PumpSyncCoordinator(dbB.fuelDeskDao(), cloud.dataSource(), scheduler, dispatcher, usageTracker)

    try {
      val repoA = FuelDeskRepository(
        dbA.fuelDeskDao(),
        coordA.activeWorkspaceScope,
        { coordA.activeActor.value },
        { coordA.effectivePermissions.value },
        coordA.remoteStockSummaries,
        { coordA.notifyLocalMutation() },
      )
      val repoB = FuelDeskRepository(
        dbB.fuelDeskDao(),
        coordB.activeWorkspaceScope,
        { coordB.activeActor.value },
        { coordB.effectivePermissions.value },
        coordB.remoteStockSummaries,
        { coordB.notifyLocalMutation() },
      )

      // Migrate local record first (Scenario 10)
      dbA.fuelDeskDao().ensureDefaultsInitialized(LOCAL_WORKSPACE_SCOPE)
      dbA.fuelDeskDao().insertSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 50.0,
          totalAmount = 5000.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = System.currentTimeMillis() - 10_000L,
          workspaceScope = LOCAL_WORKSPACE_SCOPE,
          syncId = "local_pre_mig",
        )
      )

      coordA.activateCloudWorkspace(pumpId, "Phase 6 Pump", "uid_owner", "Owner", MemberPermissions.allEnabled(), isOnline = true)
      val imported = coordA.importLocalRecordsToPump().getOrThrow()
      assertEquals(1, imported)

      // Scenario 1: Online setup + delivery + sale -> immediate SYNCED
      repoA.completeFirstTimeSetup("Phase 6 Pump", 5000.0, 6000.0, 20000.0, 20000.0, 2000.0, 2000.0)
      repoA.recordDelivery(
        FuelDeliveryEntity(
          fuelType = FuelType.PETROL,
          litresReceived = 1000.0,
          purchaseAmount = 92000.0,
          timestampMillis = System.currentTimeMillis(),
          note = "Tanker 1",
        )
      )
      repoA.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 200.0,
          totalAmount = 20000.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = System.currentTimeMillis(),
          note = "Online sale",
        )
      )
      awaitCondition {
        dbA.fuelDeskDao().getAllSalesSync(pumpId).firstOrNull { it.note == "Online sale" }?.syncState == SyncState.SYNCED
      }
      assertEquals(SyncState.SYNCED, dbA.fuelDeskDao().getAllSalesSync(pumpId).first { it.note == "Online sale" }.syncState)
      assertTrue(usageTracker.snapshot.value.firestoreWrites > 0)

      // Scenario 2 & 3: Offline create -> PENDING_UPLOAD -> reconnect auto-flush
      coordA.updateConnectivity(false)
      repoA.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 100.0,
          totalAmount = 10000.0,
          paymentMethod = PaymentMethod.UPI,
          timestampMillis = System.currentTimeMillis(),
          note = "Offline sale",
        )
      )
      assertEquals(SyncState.PENDING_UPLOAD, dbA.fuelDeskDao().getAllSalesSync(pumpId).first { it.note == "Offline sale" }.syncState)
      coordA.updateConnectivity(true)
      awaitCondition {
        dbA.fuelDeskDao().getAllSalesSync(pumpId).firstOrNull { it.note == "Offline sale" }?.syncState == SyncState.SYNCED
      }
      assertEquals(SyncState.SYNCED, dbA.fuelDeskDao().getAllSalesSync(pumpId).first { it.note == "Offline sale" }.syncState)

      // Scenario 4 & 7: Transient failure retry + WorkManager recovery
      cloud.transientFailCount = 1
      repoA.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.DIESEL,
          litresSold = 150.0,
          totalAmount = 13500.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = System.currentTimeMillis(),
          note = "Retry sale",
        )
      )
      assertEquals(SyncState.PENDING_UPLOAD, dbA.fuelDeskDao().getAllSalesSync(pumpId).first { it.note == "Retry sale" }.syncState)
      assertTrue(coordA.syncOnceFromWorker(pumpId))
      assertEquals(SyncState.SYNCED, dbA.fuelDeskDao().getAllSalesSync(pumpId).first { it.note == "Retry sale" }.syncState)

      // Scenario 5: Multi-device sync + Incremental Delta Pull on second reconnect
      coordB.activateCloudWorkspace(pumpId, "Phase 6 Pump", "uid_mgr", "Manager", MemberPermissions.defaultForRole(PumpRole.MANAGER), isOnline = true)
      awaitCondition {
        cloud.fullPullCount >= 2 &&
          dbB.fuelDeskDao().getWorkspaceConfigSync(pumpId)?.initialSyncCompleted == true
      }
      assertEquals(2, cloud.fullPullCount) // 1 for Device A + 1 for Device B initial pull
      val petrolB = repoB.tanksFlow.first().first { it.fuelType == FuelType.PETROL }
      // 5000 + 1000 - 50 (migrated) - 200 - 100 = 5650.0 L
      assertEquals(5650.0, petrolB.currentStockLitres, 0.01)

      // Toggle offline -> online to trigger delta pull after initialSyncCompleted == true
      coordB.updateConnectivity(false)
      coordB.activateCloudWorkspace(pumpId, "Phase 6 Pump", "uid_mgr", "Manager", MemberPermissions.defaultForRole(PumpRole.MANAGER), isOnline = true)
      awaitCondition { cloud.deltaPullCount >= 1 }
      assertTrue(cloud.deltaPullCount >= 1)
      assertEquals(2, cloud.fullPullCount) // No extra full pull on delta reconnect
      assertTrue(usageTracker.snapshot.value.deltaSyncPulls >= 1L)

      // Scenario 6 & 8: LWW protection & soft delete propagation
      val offlinePending =
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 40.0,
          totalAmount = 4000.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = System.currentTimeMillis(),
          workspaceScope = pumpId,
          syncId = "lww_sale_1",
          syncState = SyncState.PENDING_UPLOAD,
          clientUpdatedAtMillis = 9_999_999_999_999L,
        )
      dbA.fuelDeskDao().insertSale(offlinePending)
      dbA.fuelDeskDao().applyRemoteSale(offlinePending.copy(litresSold = 10.0, clientUpdatedAtMillis = 1_000_000L))
      assertEquals(40.0, dbA.fuelDeskDao().getSaleBySyncId(pumpId, "lww_sale_1")!!.litresSold, 0.01)
      dbA.fuelDeskDao().deleteSaleAndRestoreStock(dbA.fuelDeskDao().getSaleBySyncId(pumpId, "lww_sale_1")!!, softDelete = true, deletedByUid = "uid_owner")
      coordA.flushPendingUploads()
      assertTrue(cloud.sales[pumpId]?.get("lww_sale_1")?.deleted == true)

      // Scenario 9 & 10: Diagnostics refresh & consistency
      val diag = usageTracker.refreshStorageDiagnostics(dbA.fuelDeskDao(), pumpId, context)
      assertTrue(diag.activeLocalRecordsCount >= 5)
      assertEquals(0, diag.pendingSyncCount)
    } finally {
      coordA.close()
      coordB.close()
      dbA.close()
      dbB.close()
    }
  }

  @Test
  fun test5_composeSettingsCleanupUsageAndReportsExcelUi() {
    var requestedPreview = false
    var confirmedCleanup = false

    val previewState = MutableStateFlow<CleanupPreview?>(null)
    composeTestRule.setContent {
      val currentPreview = previewState.collectAsState().value
      FuelDeskTheme {
        SettingsScreen(
          settings = AppSettingsEntity(stationName = "Test Pump"),
          onSaveSettings = { _, _ -> },
          onGenerateBackupJson = { "{}" },
          onRestoreBackupJson = {},
          onResetAllData = {},
          onNotify = {},
          onNavigateBack = {},
          accountUiState = AccountUiState(isSignedIn = true, isOnline = true),
          pumpUiState = PumpWorkspaceUiState(userId = "u1"),
          canManageSettings = true,
          usageSummary =
            FirebaseUsageSnapshot(
              firestoreReads = 14,
              firestoreWrites = 6,
              firestoreDeletes = 1,
              roomDbBytes = 4096,
              activeLocalRecordsCount = 25,
            ),
          cleanupPreview = currentPreview,
          onRequestCleanupPreview = { _, _ ->
            requestedPreview = true
            previewState.value =
              CleanupPreview(
                workspaceScope = LOCAL_WORKSPACE_SCOPE,
                cutoffMillis = 1_700_000_000_000L,
                syncedTombstonesCount = 3,
                tombstoneCounts = TombstonePurgeCounts(salesDeleted = 3),
                expiredExportFilesCount = 2,
                estimatedExportBytesFreed = 2048L,
                estimatedLocalDbBytesFreed = 1536L,
                activeBusinessRecordsPreserved = 25,
              )
          },
          onConfirmCleanup = { _, _, _, _ ->
            confirmedCleanup = true
            previewState.value = null
          },
          onDismissCleanupPreview = { previewState.value = null },
        )
      }
    }

    composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("review_cleanup_button"))
    composeTestRule.onNodeWithTag("review_cleanup_button").assertIsDisplayed().performClick()
    assertTrue(requestedPreview)
    composeTestRule.onNodeWithTag("cleanup_confirm_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("cleanup_export_backup_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_cleanup_button").assertIsDisplayed().performClick()
    assertTrue(confirmedCleanup)
    composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("firebase_usage_card"))
    composeTestRule.onNodeWithTag("firebase_usage_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("reset_data_button"))
    composeTestRule.onNodeWithTag("reset_data_button").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("backup_before_reset_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_delete_button").assertIsDisplayed()
  }

  @Test
  fun test6_reportsScreenExcelExportDialogDisplaysSaveAndShare() {
    val now = 1_750_000_000_000L
    val report =
      PumpReportData(
        period = ReportPeriod.DAILY,
        startMillis = now,
        endMillis = now,
        petrolLitresSold = 100.0,
        petrolSalesAmount = 10000.0,
        dieselLitresSold = 50.0,
        dieselSalesAmount = 4500.0,
        totalLitresSold = 150.0,
        totalSalesAmount = 14500.0,
        salesCount = 3,
        totalExpensesAmount = 0.0,
        expensesCount = 0,
        expensesByCategory = emptyList(),
        deliveries = emptyList(),
        totalDeliveriesLitres = 0.0,
        totalDeliveriesPurchaseAmount = 0.0,
        paymentSummary = PaymentSummary(cashAmount = 14500.0),
        petrolTank =
          TankSummary(
            fuelType = FuelType.PETROL,
            capacityLitres = 10000.0,
            baseOpeningStockLitres = 2000.0,
            currentStockLitres = 1900.0,
            lowStockLimitLitres = 500.0,
            defaultPricePerLitre = 100.0,
          ),
        dieselTank =
          TankSummary(
            fuelType = FuelType.DIESEL,
            capacityLitres = 10000.0,
            baseOpeningStockLitres = 2000.0,
            currentStockLitres = 1950.0,
            lowStockLimitLitres = 500.0,
            defaultPricePerLitre = 90.0,
          ),
        profitSummary =
          ProfitCalculatorSummary(
            filter = ProfitPeriodFilter.TODAY,
            startMillis = now,
            endMillis = now,
            petrolLitresSold = 100.0,
            petrolEarnings = 300.0,
            dieselLitresSold = 50.0,
            dieselEarnings = 125.0,
            totalFuelEarnings = 425.0,
            otherIncome = 0.0,
            totalExpenses = 0.0,
            estimatedNetEarnings = 425.0,
            activePetrolMarginPerLitre = 3.0,
            activeDieselMarginPerLitre = 2.5,
            activeMarginEffectiveDateKey = "2025-06-15",
            petrolEffectiveAverageMargin = 3.0,
            dieselEffectiveAverageMargin = 2.5,
            hasMultipleMarginRatesInPeriod = false,
            hasAnyConfiguredMargin = true,
            dailyRows = emptyList(),
            otherIncomeEntries = emptyList(),
            marginHistory = emptyList(),
          ),
      )

    composeTestRule.setContent {
      FuelDeskTheme {
        ReportsScreen(
          reportFilter = ReportFilterState(),
          reportData = report,
          settings = AppSettingsEntity(stationName = "Test Pump"),
          onSelectPeriod = {},
          onSetDailyDate = {},
          onSetCustomRange = { _, _ -> },
          onBuildCsv = { "" },
          onBuildShareText = { "" },
          onNotify = {},
          onNavigateBack = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("export_excel_button").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("save_excel_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("share_excel_button").assertIsDisplayed()
  }
}
