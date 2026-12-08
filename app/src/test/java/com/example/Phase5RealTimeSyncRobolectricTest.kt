package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FuelDeskDatabase
import com.example.data.model.CreditPaymentEntity
import com.example.data.model.CreditRecordEntity
import com.example.data.model.DailyClosingEntity
import com.example.data.model.EmployeeEntity
import com.example.data.model.EmployeeStatus
import com.example.data.model.ExpenseEntity
import com.example.data.model.FuelDeliveryEntity
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelTankEntity
import com.example.data.model.FuelType
import com.example.data.model.LOCAL_WORKSPACE_SCOPE
import com.example.data.model.MemberPermissions
import com.example.data.model.OtherIncomeEntity
import com.example.data.model.PaymentMethod
import com.example.data.model.StockAdjustmentEntity
import com.example.data.model.SyncState
import com.example.data.model.ThemeMode
import com.example.data.model.dailyClosingDocSyncId
import com.example.data.model.marginDocSyncId
import com.example.data.model.tankDocSyncId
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
import com.example.data.remote.SyncHealth
import com.example.data.remote.SyncStatusUiState
import com.example.data.remote.SyncWorkScheduler
import com.example.data.repository.FuelDeskRepository
import com.example.trial.TrialManager
import com.example.trial.TrialStatus
import com.example.ui.components.LocalDataMigrationBanner
import com.example.ui.components.SyncStatusBadgePill
import com.example.ui.components.SyncStatusDetailCard
import com.example.ui.theme.FuelDeskTheme
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5RealTimeSyncRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private class RecordingWorkScheduler : SyncWorkScheduler {
    val enqueuedPumpIds = mutableListOf<String>()

    override fun enqueuePendingSync(pumpId: String) {
      enqueuedPumpIds.add(pumpId)
    }
  }

  /**
   * Shared in-memory multi-device cloud store simulating Firestore subcollections + atomic
   * `stockSummary` transactions + real-time snapshot broadcasts filtered by MemberPermissions.
   */
  private class InMemoryPumpCloudServer {
    val tankConfigs = linkedMapOf<String, MutableMap<FuelType, RemoteTankConfigDoc>>()
    val stockSummaries = linkedMapOf<String, MutableMap<FuelType, RemoteStockSummaryDoc>>()
    val sales = linkedMapOf<String, MutableMap<String, RemoteFuelSaleDoc>>()
    val deliveries = linkedMapOf<String, MutableMap<String, RemoteFuelDeliveryDoc>>()
    val adjustments = linkedMapOf<String, MutableMap<String, RemoteStockAdjustmentDoc>>()
    val expenses = linkedMapOf<String, MutableMap<String, RemoteExpenseDoc>>()
    val creditRecords = linkedMapOf<String, MutableMap<String, RemoteCreditRecordDoc>>()
    val creditPayments = linkedMapOf<String, MutableMap<String, RemoteCreditPaymentDoc>>()
    val employees = linkedMapOf<String, MutableMap<String, RemoteEmployeeDoc>>()
    val dailyClosings = linkedMapOf<String, MutableMap<String, RemoteDailyClosingDoc>>()
    val marginConfigs = linkedMapOf<String, MutableMap<String, RemoteMarginConfigDoc>>()
    val otherIncomes = linkedMapOf<String, MutableMap<String, RemoteOtherIncomeDoc>>()

    val changes = MutableSharedFlow<String>(extraBufferCapacity = 64)
    var failNextPermissionForSyncId: String? = null
    var simulateTransientErrorCount: Int = 0

    private fun nextServerMs(): Long = System.currentTimeMillis()

    @Synchronized
    fun recomputeStockSummary(pumpId: String, fuelType: FuelType, eventSyncId: String, uid: String, name: String) {
      val opening = tankConfigs[pumpId]?.get(fuelType)?.openingStockLitres ?: 0.0
      val received = deliveries[pumpId]?.values
        ?.filter { !it.deleted && it.fuelType == fuelType.name }
        ?.sumOf { it.litresReceived } ?: 0.0
      val sold = sales[pumpId]?.values
        ?.filter { !it.deleted && it.fuelType == fuelType.name }
        ?.sumOf { it.litresSold } ?: 0.0
      val adjusted = adjustments[pumpId]?.values
        ?.filter { !it.deleted && it.fuelType == fuelType.name }
        ?.sumOf { it.deltaLitres } ?: 0.0
      val current = opening + received - sold + adjusted
      stockSummaries.getOrPut(pumpId) { linkedMapOf() }[fuelType] =
        RemoteStockSummaryDoc(
          pumpId = pumpId,
          fuelType = fuelType.name,
          openingStockLitres = opening,
          totalReceivedLitres = received,
          totalSoldLitres = sold,
          totalAdjustedLitres = adjusted,
          currentStockLitres = current,
          lastEventSyncId = eventSyncId,
          updatedByUid = uid,
          updatedByName = name,
          updatedAt = Timestamp(Date(nextServerMs())),
        )
    }

    @Synchronized
    fun snapshotFor(pumpId: String, permissions: MemberPermissions): RemotePumpFullDownload {
      return RemotePumpFullDownload(
        tankConfigs = tankConfigs[pumpId]?.values?.toList().orEmpty(),
        stockSummaries = stockSummaries[pumpId]?.values?.toList().orEmpty(),
        sales =
          if (permissions.canRecordSales || permissions.canViewReports || permissions.canViewProfit)
            sales[pumpId]?.values?.toList().orEmpty()
          else emptyList(),
        deliveries =
          if (permissions.canManageStock || permissions.canViewReports)
            deliveries[pumpId]?.values?.toList().orEmpty()
          else emptyList(),
        adjustments =
          if (permissions.canManageStock || permissions.canViewReports)
            adjustments[pumpId]?.values?.toList().orEmpty()
          else emptyList(),
        expenses =
          if (permissions.canManageExpenses || permissions.canViewReports || permissions.canViewProfit)
            expenses[pumpId]?.values?.toList().orEmpty()
          else emptyList(),
        creditRecords =
          if (permissions.canManageCredit) creditRecords[pumpId]?.values?.toList().orEmpty()
          else emptyList(),
        creditPayments =
          if (permissions.canManageCredit) creditPayments[pumpId]?.values?.toList().orEmpty()
          else emptyList(),
        employees =
          if (permissions.canManageEmployees) employees[pumpId]?.values?.toList().orEmpty()
          else emptyList(),
        dailyClosings =
          if (permissions.canViewReports) dailyClosings[pumpId]?.values?.toList().orEmpty()
          else emptyList(),
        marginConfigs =
          if (permissions.canViewProfit || permissions.canViewReports)
            marginConfigs[pumpId]?.values?.toList().orEmpty()
          else emptyList(),
        otherIncomes =
          if (permissions.canViewProfit || permissions.canViewReports)
            otherIncomes[pumpId]?.values?.toList().orEmpty()
          else emptyList(),
      )
    }

    @Synchronized
    fun batchFor(pumpId: String, permissions: MemberPermissions): RemotePumpSnapshotBatch {
      val snap = snapshotFor(pumpId, permissions)
      return RemotePumpSnapshotBatch(
        fromCache = false,
        tankConfigs = snap.tankConfigs,
        stockSummaries = snap.stockSummaries,
        sales =
          if (permissions.canRecordSales || permissions.canViewReports || permissions.canViewProfit)
            snap.sales
          else null,
        deliveries =
          if (permissions.canManageStock || permissions.canViewReports) snap.deliveries else null,
        adjustments =
          if (permissions.canManageStock || permissions.canViewReports) snap.adjustments else null,
        expenses =
          if (permissions.canManageExpenses || permissions.canViewReports || permissions.canViewProfit)
            snap.expenses
          else null,
        creditRecords = if (permissions.canManageCredit) snap.creditRecords else null,
        creditPayments = if (permissions.canManageCredit) snap.creditPayments else null,
        employees = if (permissions.canManageEmployees) snap.employees else null,
        dailyClosings = if (permissions.canViewReports) snap.dailyClosings else null,
        marginConfigs =
          if (permissions.canViewProfit || permissions.canViewReports) snap.marginConfigs else null,
        otherIncomes =
          if (permissions.canViewProfit || permissions.canViewReports) snap.otherIncomes else null,
      )
    }

    fun asRemoteDataSource(): PumpSyncRemoteDataSource =
      object : PumpSyncRemoteDataSource {
        override val isAvailable: Boolean = true

        override fun observeCollections(
          pumpId: String,
          permissions: MemberPermissions,
        ): Flow<RemotePumpSnapshotBatch> =
          changes.map { changedPumpId ->
            if (changedPumpId == pumpId) batchFor(pumpId, permissions)
            else RemotePumpSnapshotBatch(fromCache = false)
          }

        override suspend fun fetchFullSnapshot(
          pumpId: String,
          permissions: MemberPermissions,
        ): Result<RemotePumpFullDownload> = Result.success(snapshotFor(pumpId, permissions))

        private fun checkFailures(syncId: String): Throwable? {
          if (failNextPermissionForSyncId == syncId) {
            failNextPermissionForSyncId = null
            return FirebaseFirestoreException(
              "PERMISSION_DENIED: Missing permission",
              FirebaseFirestoreException.Code.PERMISSION_DENIED,
            )
          }
          if (simulateTransientErrorCount > 0) {
            simulateTransientErrorCount -= 1
            return FirebaseFirestoreException(
              "UNAVAILABLE: Network offline",
              FirebaseFirestoreException.Code.UNAVAILABLE,
            )
          }
          return null
        }

        override suspend fun upsertTankConfigAndSummary(
          pumpId: String,
          tank: FuelTankEntity,
          actorUid: String,
          actorName: String,
        ): Result<Long> {
          val sid = tank.syncId.ifBlank { tankDocSyncId(pumpId, tank.fuelType) }
          checkFailures(sid)?.let { return Result.failure(it) }
          val now = nextServerMs()
          synchronized(this@InMemoryPumpCloudServer) {
            val map = tankConfigs.getOrPut(pumpId) { linkedMapOf() }
            val existing = map[tank.fuelType]
            map[tank.fuelType] =
              RemoteTankConfigDoc(
                syncId = sid,
                pumpId = pumpId,
                fuelType = tank.fuelType.name,
                capacityLitres = tank.capacityLitres,
                openingStockLitres = tank.openingStockLitres,
                lowStockLimitLitres = tank.lowStockLimitLitres,
                defaultPricePerLitre = tank.defaultPricePerLitre,
                lastUpdatedMillis = tank.lastUpdatedMillis,
                deleted = false,
                clientCreatedAt = existing?.clientCreatedAt ?: tank.clientCreatedAtMillis,
                clientUpdatedAt = tank.clientUpdatedAtMillis,
                createdByUid = existing?.createdByUid ?: actorUid,
                createdByName = existing?.createdByName ?: actorName,
                updatedByUid = actorUid,
                updatedByName = actorName,
                createdAt = existing?.createdAt ?: Timestamp(Date(now)),
                updatedAt = Timestamp(Date(now)),
              )
            recomputeStockSummary(pumpId, tank.fuelType, sid, actorUid, actorName)
          }
          changes.tryEmit(pumpId)
          return Result.success(now)
        }

        override suspend fun upsertSaleAndSummary(
          pumpId: String,
          sale: FuelSaleEntity,
          actorUid: String,
          actorName: String,
        ): Result<Long> {
          checkFailures(sale.syncId)?.let { return Result.failure(it) }
          val now = nextServerMs()
          synchronized(this@InMemoryPumpCloudServer) {
            val map = sales.getOrPut(pumpId) { linkedMapOf() }
            val existing = map[sale.syncId]
            if (existing == null || sale.clientUpdatedAtMillis >= existing.clientUpdatedAt) {
              map[sale.syncId] =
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
                  deletedByUid = sale.deletedByUid,
                  clientCreatedAt = existing?.clientCreatedAt ?: sale.clientCreatedAtMillis,
                  clientUpdatedAt = sale.clientUpdatedAtMillis,
                  createdByUid = existing?.createdByUid ?: actorUid,
                  createdByName = existing?.createdByName ?: actorName,
                  updatedByUid = actorUid,
                  updatedByName = actorName,
                  createdAt = existing?.createdAt ?: Timestamp(Date(now)),
                  updatedAt = Timestamp(Date(now)),
                )
              recomputeStockSummary(pumpId, sale.fuelType, sale.syncId, actorUid, actorName)
            }
          }
          changes.tryEmit(pumpId)
          return Result.success(now)
        }

        override suspend fun upsertDeliveryAndSummary(
          pumpId: String,
          delivery: FuelDeliveryEntity,
          actorUid: String,
          actorName: String,
        ): Result<Long> {
          checkFailures(delivery.syncId)?.let { return Result.failure(it) }
          val now = nextServerMs()
          synchronized(this@InMemoryPumpCloudServer) {
            val map = deliveries.getOrPut(pumpId) { linkedMapOf() }
            val existing = map[delivery.syncId]
            map[delivery.syncId] =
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
                deletedByUid = delivery.deletedByUid,
                clientCreatedAt = existing?.clientCreatedAt ?: delivery.clientCreatedAtMillis,
                clientUpdatedAt = delivery.clientUpdatedAtMillis,
                createdByUid = existing?.createdByUid ?: actorUid,
                createdByName = existing?.createdByName ?: actorName,
                updatedByUid = actorUid,
                updatedByName = actorName,
                createdAt = existing?.createdAt ?: Timestamp(Date(now)),
                updatedAt = Timestamp(Date(now)),
              )
            recomputeStockSummary(pumpId, delivery.fuelType, delivery.syncId, actorUid, actorName)
          }
          changes.tryEmit(pumpId)
          return Result.success(now)
        }

        override suspend fun upsertAdjustmentAndSummary(
          pumpId: String,
          adjustment: StockAdjustmentEntity,
          actorUid: String,
          actorName: String,
        ): Result<Long> {
          checkFailures(adjustment.syncId)?.let { return Result.failure(it) }
          val now = nextServerMs()
          synchronized(this@InMemoryPumpCloudServer) {
            val map = adjustments.getOrPut(pumpId) { linkedMapOf() }
            val existing = map[adjustment.syncId]
            map[adjustment.syncId] =
              RemoteStockAdjustmentDoc(
                syncId = adjustment.syncId,
                pumpId = pumpId,
                fuelType = adjustment.fuelType.name,
                previousStockLitres = adjustment.previousStockLitres,
                newStockLitres = adjustment.newStockLitres,
                deltaLitres = adjustment.deltaLitres,
                timestampMillis = adjustment.timestampMillis,
                reason = adjustment.reason,
                deleted = adjustment.isDeleted,
                deletedAtMillis = adjustment.deletedAtMillis,
                deletedByUid = adjustment.deletedByUid,
                clientCreatedAt = existing?.clientCreatedAt ?: adjustment.clientCreatedAtMillis,
                clientUpdatedAt = adjustment.clientUpdatedAtMillis,
                createdByUid = existing?.createdByUid ?: actorUid,
                createdByName = existing?.createdByName ?: actorName,
                updatedByUid = actorUid,
                updatedByName = actorName,
                createdAt = existing?.createdAt ?: Timestamp(Date(now)),
                updatedAt = Timestamp(Date(now)),
              )
            recomputeStockSummary(pumpId, adjustment.fuelType, adjustment.syncId, actorUid, actorName)
          }
          changes.tryEmit(pumpId)
          return Result.success(now)
        }

        override suspend fun upsertExpense(
          pumpId: String,
          expense: ExpenseEntity,
          actorUid: String,
          actorName: String,
        ): Result<Long> {
          checkFailures(expense.syncId)?.let { return Result.failure(it) }
          val now = nextServerMs()
          synchronized(this@InMemoryPumpCloudServer) {
            val map = expenses.getOrPut(pumpId) { linkedMapOf() }
            val existing = map[expense.syncId]
            map[expense.syncId] =
              RemoteExpenseDoc(
                syncId = expense.syncId,
                pumpId = pumpId,
                category = expense.category,
                amount = expense.amount,
                paymentMethod = expense.paymentMethod.name,
                dateMillis = expense.dateMillis,
                description = expense.description,
                deleted = expense.isDeleted,
                deletedAtMillis = expense.deletedAtMillis,
                deletedByUid = expense.deletedByUid,
                clientCreatedAt = existing?.clientCreatedAt ?: expense.clientCreatedAtMillis,
                clientUpdatedAt = expense.clientUpdatedAtMillis,
                createdByUid = existing?.createdByUid ?: actorUid,
                createdByName = existing?.createdByName ?: actorName,
                updatedByUid = actorUid,
                updatedByName = actorName,
                createdAt = existing?.createdAt ?: Timestamp(Date(now)),
                updatedAt = Timestamp(Date(now)),
              )
          }
          changes.tryEmit(pumpId)
          return Result.success(now)
        }

        override suspend fun upsertEmployee(
          pumpId: String,
          employee: EmployeeEntity,
          actorUid: String,
          actorName: String,
        ): Result<Long> {
          checkFailures(employee.syncId)?.let { return Result.failure(it) }
          val now = nextServerMs()
          synchronized(this@InMemoryPumpCloudServer) {
            val map = employees.getOrPut(pumpId) { linkedMapOf() }
            val existing = map[employee.syncId]
            // Device-local photoPath intentionally NOT stored on remote doc
            map[employee.syncId] =
              RemoteEmployeeDoc(
                syncId = employee.syncId,
                pumpId = pumpId,
                name = employee.name,
                phone = employee.phone,
                role = employee.role,
                salaryAmount = employee.salaryAmount,
                salaryCycle = employee.salaryCycle,
                status = employee.status.name,
                joinedDateMillis = employee.joinedDateMillis,
                deleted = employee.isDeleted,
                deletedAtMillis = employee.deletedAtMillis,
                deletedByUid = employee.deletedByUid,
                clientCreatedAt = existing?.clientCreatedAt ?: employee.clientCreatedAtMillis,
                clientUpdatedAt = employee.clientUpdatedAtMillis,
                createdByUid = existing?.createdByUid ?: actorUid,
                createdByName = existing?.createdByName ?: actorName,
                updatedByUid = actorUid,
                updatedByName = actorName,
                createdAt = existing?.createdAt ?: Timestamp(Date(now)),
                updatedAt = Timestamp(Date(now)),
              )
          }
          changes.tryEmit(pumpId)
          return Result.success(now)
        }

        override suspend fun upsertDailyClosing(
          pumpId: String,
          closing: DailyClosingEntity,
          actorUid: String,
          actorName: String,
        ): Result<Long> {
          val sid = closing.syncId.ifBlank { dailyClosingDocSyncId(pumpId, closing.dateKey) }
          checkFailures(sid)?.let { return Result.failure(it) }
          val now = nextServerMs()
          synchronized(this@InMemoryPumpCloudServer) {
            val map = dailyClosings.getOrPut(pumpId) { linkedMapOf() }
            val existing = map[closing.dateKey]
            map[closing.dateKey] =
              RemoteDailyClosingDoc(
                syncId = sid,
                pumpId = pumpId,
                dateKey = closing.dateKey,
                dateMillis = closing.dateMillis,
                petrolOpening = closing.petrolOpening,
                petrolReceived = closing.petrolReceived,
                petrolSold = closing.petrolSold,
                petrolClosing = closing.petrolClosing,
                dieselOpening = closing.dieselOpening,
                dieselReceived = closing.dieselReceived,
                dieselSold = closing.dieselSold,
                dieselClosing = closing.dieselClosing,
                totalSalesAmount = closing.totalSalesAmount,
                cashSales = closing.cashSales,
                upiSales = closing.upiSales,
                cardSales = closing.cardSales,
                creditSales = closing.creditSales,
                totalExpenses = closing.totalExpenses,
                closedAtMillis = closing.closedAtMillis,
                note = closing.note,
                deleted = closing.isDeleted,
                deletedAtMillis = closing.deletedAtMillis,
                deletedByUid = closing.deletedByUid,
                clientCreatedAt = existing?.clientCreatedAt ?: closing.clientCreatedAtMillis,
                clientUpdatedAt = closing.clientUpdatedAtMillis,
                createdByUid = existing?.createdByUid ?: actorUid,
                createdByName = existing?.createdByName ?: actorName,
                updatedByUid = actorUid,
                updatedByName = actorName,
                createdAt = existing?.createdAt ?: Timestamp(Date(now)),
                updatedAt = Timestamp(Date(now)),
              )
          }
          changes.tryEmit(pumpId)
          return Result.success(now)
        }

        override suspend fun upsertMarginConfig(
          pumpId: String,
          margin: com.example.data.model.FuelMarginEntity,
          actorUid: String,
          actorName: String,
        ): Result<Long> {
          val sid = margin.syncId.ifBlank { marginDocSyncId(pumpId, margin.effectiveDateKey) }
          checkFailures(sid)?.let { return Result.failure(it) }
          val now = nextServerMs()
          synchronized(this@InMemoryPumpCloudServer) {
            val map = marginConfigs.getOrPut(pumpId) { linkedMapOf() }
            val existing = map[margin.effectiveDateKey]
            map[margin.effectiveDateKey] =
              RemoteMarginConfigDoc(
                syncId = sid,
                pumpId = pumpId,
                effectiveDateKey = margin.effectiveDateKey,
                effectiveFromMillis = margin.effectiveFromMillis,
                petrolMarginPerLitre = margin.petrolMarginPerLitre,
                dieselMarginPerLitre = margin.dieselMarginPerLitre,
                updatedAtMillis = margin.updatedAtMillis,
                note = margin.note,
                deleted = margin.isDeleted,
                deletedAtMillis = margin.deletedAtMillis,
                deletedByUid = margin.deletedByUid,
                clientCreatedAt = existing?.clientCreatedAt ?: margin.clientCreatedAtMillis,
                clientUpdatedAt = margin.clientUpdatedAtMillis,
                createdByUid = existing?.createdByUid ?: actorUid,
                createdByName = existing?.createdByName ?: actorName,
                updatedByUid = actorUid,
                updatedByName = actorName,
                createdAt = existing?.createdAt ?: Timestamp(Date(now)),
                updatedAt = Timestamp(Date(now)),
              )
          }
          changes.tryEmit(pumpId)
          return Result.success(now)
        }

        override suspend fun upsertOtherIncome(
          pumpId: String,
          income: OtherIncomeEntity,
          actorUid: String,
          actorName: String,
        ): Result<Long> {
          checkFailures(income.syncId)?.let { return Result.failure(it) }
          val now = nextServerMs()
          synchronized(this@InMemoryPumpCloudServer) {
            val map = otherIncomes.getOrPut(pumpId) { linkedMapOf() }
            val existing = map[income.syncId]
            map[income.syncId] =
              RemoteOtherIncomeDoc(
                syncId = income.syncId,
                pumpId = pumpId,
                source = income.source,
                amount = income.amount,
                dateMillis = income.dateMillis,
                note = income.note,
                deleted = income.isDeleted,
                deletedAtMillis = income.deletedAtMillis,
                deletedByUid = income.deletedByUid,
                clientCreatedAt = existing?.clientCreatedAt ?: income.clientCreatedAtMillis,
                clientUpdatedAt = income.clientUpdatedAtMillis,
                createdByUid = existing?.createdByUid ?: actorUid,
                createdByName = existing?.createdByName ?: actorName,
                updatedByUid = actorUid,
                updatedByName = actorName,
                createdAt = existing?.createdAt ?: Timestamp(Date(now)),
                updatedAt = Timestamp(Date(now)),
              )
          }
          changes.tryEmit(pumpId)
          return Result.success(now)
        }

        override suspend fun upsertCreditRecord(
          pumpId: String,
          record: CreditRecordEntity,
          actorUid: String,
          actorName: String,
        ): Result<Long> {
          checkFailures(record.syncId)?.let { return Result.failure(it) }
          val now = nextServerMs()
          synchronized(this@InMemoryPumpCloudServer) {
            val map = creditRecords.getOrPut(pumpId) { linkedMapOf() }
            val existing = map[record.syncId]
            map[record.syncId] =
              RemoteCreditRecordDoc(
                syncId = record.syncId,
                pumpId = pumpId,
                personName = record.personName,
                phoneNumber = record.phoneNumber,
                creditAmount = record.creditAmount,
                creditDateMillis = record.creditDateMillis,
                description = record.description,
                createdAtMillis = record.createdAtMillis,
                deleted = record.isDeleted,
                deletedAtMillis = record.deletedAtMillis,
                deletedByUid = record.deletedByUid,
                clientCreatedAt = existing?.clientCreatedAt ?: record.clientCreatedAtMillis,
                clientUpdatedAt = record.clientUpdatedAtMillis,
                createdByUid = existing?.createdByUid ?: actorUid,
                createdByName = existing?.createdByName ?: actorName,
                updatedByUid = actorUid,
                updatedByName = actorName,
                createdAt = existing?.createdAt ?: Timestamp(Date(now)),
                updatedAt = Timestamp(Date(now)),
              )
          }
          changes.tryEmit(pumpId)
          return Result.success(now)
        }

        override suspend fun upsertCreditPayment(
          pumpId: String,
          payment: CreditPaymentEntity,
          actorUid: String,
          actorName: String,
        ): Result<Long> {
          checkFailures(payment.syncId)?.let { return Result.failure(it) }
          val now = nextServerMs()
          synchronized(this@InMemoryPumpCloudServer) {
            val map = creditPayments.getOrPut(pumpId) { linkedMapOf() }
            val existing = map[payment.syncId]
            map[payment.syncId] =
              RemoteCreditPaymentDoc(
                syncId = payment.syncId,
                pumpId = pumpId,
                creditSyncId = payment.creditSyncId,
                amountPaid = payment.amountPaid,
                paymentDateMillis = payment.paymentDateMillis,
                note = payment.note,
                deleted = payment.isDeleted,
                deletedAtMillis = payment.deletedAtMillis,
                deletedByUid = payment.deletedByUid,
                clientCreatedAt = existing?.clientCreatedAt ?: payment.clientCreatedAtMillis,
                clientUpdatedAt = payment.clientUpdatedAtMillis,
                createdByUid = existing?.createdByUid ?: actorUid,
                createdByName = existing?.createdByName ?: actorName,
                updatedByUid = actorUid,
                updatedByName = actorName,
                createdAt = existing?.createdAt ?: Timestamp(Date(now)),
                updatedAt = Timestamp(Date(now)),
              )
          }
          changes.tryEmit(pumpId)
          return Result.success(now)
        }
      }
  }

  private data class DeviceHarness(
    val db: FuelDeskDatabase,
    val scheduler: RecordingWorkScheduler,
    val coordinator: PumpSyncCoordinator,
    val repository: FuelDeskRepository,
  ) {
    fun close() {
      coordinator.close()
      db.close()
    }
  }

  private fun createDeviceHarness(
    context: Context,
    cloud: InMemoryPumpCloudServer,
  ): DeviceHarness {
    val db =
      Room.inMemoryDatabaseBuilder(context, FuelDeskDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    val scheduler = RecordingWorkScheduler()
    val dispatcher = UnconfinedTestDispatcher()
    val coordinator =
      PumpSyncCoordinator(
        dao = db.fuelDeskDao(),
        remoteDataSource = cloud.asRemoteDataSource(),
        workScheduler = scheduler,
        ioDispatcher = dispatcher,
      )
    val repo =
      FuelDeskRepository(
        dao = db.fuelDeskDao(),
        activeScopeFlow = coordinator.activeWorkspaceScope,
        activeActorProvider = { coordinator.activeActor.value },
        permissionsProvider = { coordinator.effectivePermissions.value },
        remoteStockSummariesFlow = coordinator.remoteStockSummaries,
        onLocalMutation = { coordinator.notifyLocalMutation() },
      )
    return DeviceHarness(db, scheduler, coordinator, repo)
  }

  private suspend fun settle(ms: Long = 120L) {
    delay(ms)
  }

  @Test
  fun test1_twoDeviceRealTimeSalesSyncUpdatesStockSummaryAndLiveTankStock() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val cloud = InMemoryPumpCloudServer()
    val ownerDevice = createDeviceHarness(context, cloud)
    val workerDevice = createDeviceHarness(context, cloud)
    try {
      val pumpId = "PUMP-SYNC01"
      ownerDevice.coordinator.activateCloudWorkspace(
        pumpId = pumpId,
        pumpName = "Highway Fuel",
        uid = "owner_1",
        userName = "Alice",
        permissions = MemberPermissions.allEnabled(),
        isOnline = true,
      )
      settle()

      ownerDevice.repository.completeFirstTimeSetup(
        stationName = "Highway Fuel",
        petrolOpeningStock = 10000.0,
        dieselOpeningStock = 15000.0,
        petrolCapacity = 25000.0,
        dieselCapacity = 30000.0,
        petrolLowLimit = 2000.0,
        dieselLowLimit = 2500.0,
      )
      settle(160)

      // Worker connects with sales-only permission (cannot read deliveries or adjustments directly)
      val workerPerms =
        MemberPermissions(
          canRecordSales = true,
          canManageStock = false,
          canManageExpenses = false,
          canManageCredit = false,
          canViewReports = false,
          canViewProfit = false,
          canManageEmployees = false,
          canManageSettings = false,
        )
      workerDevice.coordinator.activateCloudWorkspace(
        pumpId = pumpId,
        pumpName = "Highway Fuel",
        uid = "worker_1",
        userName = "Raju",
        permissions = workerPerms,
        isOnline = true,
      )
      settle(160)

      // Owner records a 125 L Petrol sale
      val sale =
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 125.0,
          totalAmount = 13125.0,
          paymentMethod = PaymentMethod.UPI,
          timestampMillis = System.currentTimeMillis(),
          note = "Nozzle 1",
        )
      ownerDevice.repository.recordSale(sale)
      settle(200)

      // Worker sees the sale and updated Petrol stock (10000 - 125 = 9875)
      val workerSales = workerDevice.repository.salesFlow.first()
      assertEquals(1, workerSales.size)
      assertEquals(125.0, workerSales.first().litresSold, 0.01)
      val workerPetrol = workerDevice.repository.tankSummariesFlow.first()[FuelType.PETROL]!!
      assertEquals(9875.0, workerPetrol.currentStockLitres, 0.01)

      // Worker soft-deletes the sale -> Owner tank stock is restored to 10000 L
      workerDevice.repository.deleteSale(workerSales.first())
      settle(200)

      assertTrue(ownerDevice.repository.salesFlow.first().isEmpty())
      val ownerPetrol = ownerDevice.repository.tankSummariesFlow.first()[FuelType.PETROL]!!
      assertEquals(10000.0, ownerPetrol.currentStockLitres, 0.01)
    } finally {
      ownerDevice.close()
      workerDevice.close()
    }
  }

  @Test
  fun test2_operationalCollectionsAndOrphanPaymentAndCreditCascadeSyncAcrossDevices() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val cloud = InMemoryPumpCloudServer()
    val deviceA = createDeviceHarness(context, cloud)
    val deviceB = createDeviceHarness(context, cloud)
    try {
      val pumpId = "PUMP-OPS002"
      deviceA.coordinator.activateCloudWorkspace(
        pumpId = pumpId,
        pumpName = "Metro Pump",
        uid = "owner_a",
        userName = "Owner A",
        permissions = MemberPermissions.allEnabled(),
        isOnline = true,
      )
      deviceB.coordinator.activateCloudWorkspace(
        pumpId = pumpId,
        pumpName = "Metro Pump",
        uid = "mgr_b",
        userName = "Manager B",
        permissions = MemberPermissions.defaultForRole(com.example.data.model.PumpRole.MANAGER),
        isOnline = true,
      )
      settle(150)

      deviceA.repository.completeFirstTimeSetup(
        stationName = "Metro Pump",
        petrolOpeningStock = 8000.0,
        dieselOpeningStock = 12000.0,
        petrolCapacity = 20000.0,
        dieselCapacity = 25000.0,
        petrolLowLimit = 1500.0,
        dieselLowLimit = 2000.0,
      )
      deviceA.repository.recordDelivery(
        FuelDeliveryEntity(
          fuelType = FuelType.DIESEL,
          litresReceived = 3000.0,
          purchaseAmount = 270000.0,
          timestampMillis = System.currentTimeMillis(),
          note = "Tanker 4",
        )
      )
      deviceA.repository.updateManualStock(FuelType.PETROL, 7950.0, "Dip calibration")
      deviceA.repository.addExpense(
        ExpenseEntity(
          category = "Power",
          amount = 2200.0,
          paymentMethod = PaymentMethod.CASH,
          dateMillis = System.currentTimeMillis(),
          description = "Generator fuel",
        )
      )
      deviceA.repository.saveMarginConfig(
        effectiveDateMillis = System.currentTimeMillis(),
        petrolMarginPerLitre = 3.5,
        dieselMarginPerLitre = 2.9,
        note = "Current slab",
      )
      deviceA.repository.addOtherIncome(
        OtherIncomeEntity(
          source = "Lube Sales",
          amount = 900.0,
          dateMillis = System.currentTimeMillis(),
          note = "2T oil",
        )
      )

      // Credit record + payment + subsequent parent update must NOT delete child payment
      val creditId =
        deviceA.repository.addCreditRecord(
          CreditRecordEntity(
            personName = "Sharma Transport",
            phoneNumber = "9876500001",
            creditAmount = 10000.0,
            creditDateMillis = System.currentTimeMillis(),
            description = "Diesel credit",
            createdAtMillis = System.currentTimeMillis(),
          )
        )
      deviceA.repository.recordCreditPayment(
        creditRecordId = creditId,
        amountPaid = 4000.0,
        paymentDateMillis = System.currentTimeMillis(),
        note = "Cash partial",
      )
      settle(200)

      val syncedCreditB = deviceB.repository.creditDashboardSummaryFlow.first()
      assertEquals(10000.0, syncedCreditB.totalCreditGiven, 0.01)
      assertEquals(4000.0, syncedCreditB.totalPaymentsReceived, 0.01)
      assertEquals(6000.0, syncedCreditB.totalRemainingPending, 0.01)

      // Device A updates credit record note/amount -> Device B must keep its child payment!
      val existingA = deviceA.db.fuelDeskDao().getAllCreditRecordsSync(pumpId).first()
      deviceA.repository.updateCreditRecord(existingA.copy(creditAmount = 12000.0, description = "Updated fleet"))
      settle(200)

      val afterParentUpdateB = deviceB.repository.creditDashboardSummaryFlow.first()
      assertEquals(12000.0, afterParentUpdateB.totalCreditGiven, 0.01)
      assertEquals(4000.0, afterParentUpdateB.totalPaymentsReceived, 0.01)
      assertEquals(8000.0, afterParentUpdateB.totalRemainingPending, 0.01)

      // Out-of-order orphan payment injected before parent credit record arrives
      val orphanParentSyncId = "cred_orphan_parent_99"
      val now = System.currentTimeMillis()
      cloud.creditPayments.getOrPut(pumpId) { linkedMapOf() }["pay_orphan_1"] =
        RemoteCreditPaymentDoc(
          syncId = "pay_orphan_1",
          pumpId = pumpId,
          creditSyncId = orphanParentSyncId,
          amountPaid = 2500.0,
          paymentDateMillis = now,
          note = "Arrived first",
          deleted = false,
          clientCreatedAt = now,
          clientUpdatedAt = now,
          createdByUid = "owner_a",
          createdByName = "Owner A",
          updatedByUid = "owner_a",
          updatedByName = "Owner A",
          createdAt = Timestamp(Date(now)),
          updatedAt = Timestamp(Date(now)),
        )
      cloud.changes.tryEmit(pumpId)
      settle(120)

      // Now parent credit arrives -> orphan payment drains automatically!
      cloud.creditRecords.getOrPut(pumpId) { linkedMapOf() }[orphanParentSyncId] =
        RemoteCreditRecordDoc(
          syncId = orphanParentSyncId,
          pumpId = pumpId,
          personName = "Orphan Fixed Fleet",
          phoneNumber = "9000000000",
          creditAmount = 5000.0,
          creditDateMillis = now,
          description = "Arrived second",
          createdAtMillis = now,
          deleted = false,
          clientCreatedAt = now,
          clientUpdatedAt = now,
          createdByUid = "owner_a",
          createdByName = "Owner A",
          updatedByUid = "owner_a",
          updatedByName = "Owner A",
          createdAt = Timestamp(Date(now)),
          updatedAt = Timestamp(Date(now)),
        )
      cloud.changes.tryEmit(pumpId)
      settle(200)

      val afterOrphanDrainB = deviceB.repository.creditDashboardSummaryFlow.first()
      assertEquals(17000.0, afterOrphanDrainB.totalCreditGiven, 0.01)
      assertEquals(6500.0, afterOrphanDrainB.totalPaymentsReceived, 0.01)

      // Soft-delete credit record -> cascades to payments on both devices
      deviceA.repository.deleteCreditRecord(existingA)
      settle(200)
      val afterCascadeB = deviceB.repository.creditDashboardSummaryFlow.first()
      assertEquals(5000.0, afterCascadeB.totalCreditGiven, 0.01)
      assertEquals(2500.0, afterCascadeB.totalPaymentsReceived, 0.01)
    } finally {
      deviceA.close()
      deviceB.close()
    }
  }

  @Test
  fun test3_offlineQueuingWorkManagerSchedulingAndAutoFlushOnReconnect() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val cloud = InMemoryPumpCloudServer()
    val deviceA = createDeviceHarness(context, cloud)
    val deviceB = createDeviceHarness(context, cloud)
    try {
      val pumpId = "PUMP-OFF003"
      deviceA.coordinator.activateCloudWorkspace(
        pumpId = pumpId,
        pumpName = "Highway Offline Test",
        uid = "uid_a",
        userName = "User A",
        permissions = MemberPermissions.allEnabled(),
        isOnline = true,
      )
      deviceB.coordinator.activateCloudWorkspace(
        pumpId = pumpId,
        pumpName = "Highway Offline Test",
        uid = "uid_b",
        userName = "User B",
        permissions = MemberPermissions.allEnabled(),
        isOnline = true,
      )
      settle(120)

      // Device A goes offline
      deviceA.coordinator.updateConnectivity(false)
      settle(50)

      deviceA.repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 40.0,
          totalAmount = 4200.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = System.currentTimeMillis(),
          note = "Offline sale",
        )
      )
      deviceA.repository.addExpense(
        ExpenseEntity(
          category = "Water",
          amount = 300.0,
          paymentMethod = PaymentMethod.CASH,
          dateMillis = System.currentTimeMillis(),
          description = "Offline expense",
        )
      )
      settle(120)

      val offlineStatus = deviceA.coordinator.syncStatus.value
      assertEquals(SyncHealth.OFFLINE, offlineStatus.health)
      assertEquals(2, offlineStatus.pendingCount)
      assertTrue(deviceA.scheduler.enqueuedPumpIds.contains(pumpId))
      assertTrue(deviceB.repository.salesFlow.first().isEmpty())

      // Reconnect -> auto-flushes queued items to cloud & Device B
      deviceA.coordinator.updateConnectivity(true)
      settle(250)

      val onlineStatus = deviceA.coordinator.syncStatus.value
      assertEquals(SyncHealth.SYNCED, onlineStatus.health)
      assertEquals(0, onlineStatus.pendingCount)
      assertEquals(1, deviceB.repository.salesFlow.first().size)
      assertEquals(1, deviceB.repository.expensesFlow.first().size)

      // Also verify WorkManager worker entrypoint executes cleanly
      assertTrue(deviceA.coordinator.syncOnceFromWorker(pumpId))
    } finally {
      deviceA.close()
      deviceB.close()
    }
  }

  @Test
  fun test4_concurrentOfflineEditsAndMidUploadEditProtectionMaintainStockIntegrity() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val cloud = InMemoryPumpCloudServer()
    val deviceA = createDeviceHarness(context, cloud)
    val deviceB = createDeviceHarness(context, cloud)
    try {
      val pumpId = "PUMP-CONC04"
      deviceA.coordinator.activateCloudWorkspace(
        pumpId = pumpId,
        pumpName = "Concurrent Pump",
        uid = "uid_a",
        userName = "User A",
        permissions = MemberPermissions.allEnabled(),
        isOnline = true,
      )
      settle(120)
      deviceA.repository.completeFirstTimeSetup(
        stationName = "Concurrent Pump",
        petrolOpeningStock = 10000.0,
        dieselOpeningStock = 10000.0,
        petrolCapacity = 25000.0,
        dieselCapacity = 25000.0,
        petrolLowLimit = 1000.0,
        dieselLowLimit = 1000.0,
      )
      settle(150)

      deviceB.coordinator.activateCloudWorkspace(
        pumpId = pumpId,
        pumpName = "Concurrent Pump",
        uid = "uid_b",
        userName = "User B",
        permissions = MemberPermissions.allEnabled(),
        isOnline = true,
      )
      settle(150)

      // Both devices go offline concurrently
      deviceA.coordinator.updateConnectivity(false)
      deviceB.coordinator.updateConnectivity(false)
      settle(50)

      // Device A records 120 L Petrol sale; Device B records 2000 L Petrol refill
      deviceA.repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 120.0,
          totalAmount = 12600.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = System.currentTimeMillis(),
        )
      )
      deviceB.repository.recordDelivery(
        FuelDeliveryEntity(
          fuelType = FuelType.PETROL,
          litresReceived = 2000.0,
          purchaseAmount = 180000.0,
          timestampMillis = System.currentTimeMillis(),
        )
      )
      settle(100)

      // Both reconnect and flush
      deviceA.coordinator.updateConnectivity(true)
      deviceB.coordinator.updateConnectivity(true)
      settle(300)

      // Expected: 10000 + 2000 - 120 = 11880 L on BOTH devices
      val petrolA = deviceA.repository.tankSummariesFlow.first()[FuelType.PETROL]!!
      val petrolB = deviceB.repository.tankSummariesFlow.first()[FuelType.PETROL]!!
      assertEquals(11880.0, petrolA.currentStockLitres, 0.01)
      assertEquals(11880.0, petrolB.currentStockLitres, 0.01)

      // Conditional mark*Synced check: stale clientUpdatedAtMillis does NOT clear newer PENDING_UPLOAD
      val dao = deviceA.db.fuelDeskDao()
      val sale = dao.getAllSalesSync(pumpId).first()
      dao.updateSaleRow(sale.copy(litresSold = 130.0, syncState = SyncState.PENDING_UPLOAD, clientUpdatedAtMillis = 2000L))
      dao.markSaleSynced(pumpId, sale.syncId, clientUpdatedMs = 1000L, serverMs = 5000L)
      val stillPending = dao.getSaleBySyncId(pumpId, sale.syncId)!!
      assertEquals(SyncState.PENDING_UPLOAD, stillPending.syncState)
    } finally {
      deviceA.close()
      deviceB.close()
    }
  }

  @Test
  fun test5_rbacBlocksUnauthorizedMutationsAndCoordinatorSurfacesPermanentErrors() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val cloud = InMemoryPumpCloudServer()
    val workerDevice = createDeviceHarness(context, cloud)
    try {
      val pumpId = "PUMP-RBAC05"
      val workerPerms =
        MemberPermissions(
          canRecordSales = true,
          canManageStock = false,
          canManageExpenses = false,
          canManageCredit = false,
          canViewReports = false,
          canViewProfit = false,
          canManageEmployees = false,
          canManageSettings = false,
        )
      workerDevice.coordinator.activateCloudWorkspace(
        pumpId = pumpId,
        pumpName = "RBAC Pump",
        uid = "worker_rbac",
        userName = "Worker",
        permissions = workerPerms,
        isOnline = true,
      )
      settle(120)

      // Repository RBAC rejects unauthorized operations with SecurityException
      val deliveryDenied = runCatching {
        workerDevice.repository.recordDelivery(
          FuelDeliveryEntity(
            fuelType = FuelType.PETROL,
            litresReceived = 500.0,
            purchaseAmount = 45000.0,
            timestampMillis = System.currentTimeMillis(),
          )
        )
      }
      assertTrue(deliveryDenied.exceptionOrNull() is SecurityException)

      val expenseDenied = runCatching {
        workerDevice.repository.addExpense(
          ExpenseEntity(
            category = "Tea",
            amount = 50.0,
            paymentMethod = PaymentMethod.CASH,
            dateMillis = System.currentTimeMillis(),
            description = "",
          )
        )
      }
      assertTrue(expenseDenied.exceptionOrNull() is SecurityException)

      val creditDenied = runCatching {
        workerDevice.repository.addCreditRecord(
          CreditRecordEntity(
            personName = "Test",
            phoneNumber = "",
            creditAmount = 100.0,
            creditDateMillis = System.currentTimeMillis(),
            description = "",
            createdAtMillis = System.currentTimeMillis(),
          )
        )
      }
      assertTrue(creditDenied.exceptionOrNull() is SecurityException)

      // Partial-permission worker still computes live tank stock from remoteStockSummaries
      cloud.sales.getOrPut(pumpId) { linkedMapOf() }["sale_seed_500"] =
        RemoteFuelSaleDoc(
          syncId = "sale_seed_500",
          pumpId = pumpId,
          fuelType = FuelType.PETROL.name,
          litresSold = 500.0,
          totalAmount = 52500.0,
          paymentMethod = PaymentMethod.CASH.name,
          timestampMillis = System.currentTimeMillis() - 60_000L,
          note = "Prior shift sale",
          clientCreatedAt = 1000L,
          clientUpdatedAt = 1000L,
          createdByUid = "owner",
          createdByName = "Owner",
          updatedByUid = "owner",
          updatedByName = "Owner",
          createdAt = Timestamp.now(),
          updatedAt = Timestamp.now(),
        )
      cloud.stockSummaries.getOrPut(pumpId) { linkedMapOf() }[FuelType.PETROL] =
        RemoteStockSummaryDoc(
          pumpId = pumpId,
          fuelType = FuelType.PETROL.name,
          openingStockLitres = 5000.0,
          totalReceivedLitres = 2000.0,
          totalSoldLitres = 500.0,
          totalAdjustedLitres = -50.0,
          currentStockLitres = 6450.0,
          lastEventSyncId = "evt_1",
          updatedByUid = "owner",
          updatedByName = "Owner",
          updatedAt = Timestamp.now(),
        )
      cloud.changes.tryEmit(pumpId)
      settle(150)

      val workerPetrol = workerDevice.repository.tankSummariesFlow.first()[FuelType.PETROL]!!
      assertEquals(6450.0, workerPetrol.currentStockLitres, 0.01)

      // Permanent permission rejection on a queued upload marks record ERROR without halting valid items
      workerDevice.repository.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 20.0,
          totalAmount = 2100.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = System.currentTimeMillis(),
        )
      )
      settle(150)
      val dao = workerDevice.db.fuelDeskDao()
      val deniedSale =
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 10.0,
          totalAmount = 1050.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = System.currentTimeMillis(),
          workspaceScope = pumpId,
          syncId = "sale_perm_denied_1",
          syncState = SyncState.PENDING_UPLOAD,
          clientCreatedAtMillis = 1000L,
          clientUpdatedAtMillis = 1000L,
        )
      cloud.failNextPermissionForSyncId = "sale_perm_denied_1"
      dao.insertSale(deniedSale)
      workerDevice.coordinator.notifyLocalMutation()
      settle(250)

      val status = workerDevice.coordinator.syncStatus.value
      assertEquals(SyncHealth.ERROR, status.health)
      assertEquals(1, status.errorCount)
      assertNotNull(status.lastErrorMessage)
      assertEquals(SyncState.ERROR, dao.getSaleBySyncId(pumpId, "sale_perm_denied_1")?.syncState)
    } finally {
      workerDevice.close()
    }
  }

  @Test
  fun test6_deviceLocalExclusionsThemeTrialAndEmployeePhotoPathPreserved() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val cloud = InMemoryPumpCloudServer()
    val deviceA = createDeviceHarness(context, cloud)
    val deviceB = createDeviceHarness(context, cloud)
    try {
      val pumpId = "PUMP-PRIV06"
      deviceA.coordinator.activateCloudWorkspace(
        pumpId = pumpId,
        pumpName = "Privacy Pump",
        uid = "uid_a",
        userName = "User A",
        permissions = MemberPermissions.allEnabled(),
        isOnline = true,
      )
      deviceB.coordinator.activateCloudWorkspace(
        pumpId = pumpId,
        pumpName = "Privacy Pump",
        uid = "uid_b",
        userName = "User B",
        permissions = MemberPermissions.allEnabled(),
        isOnline = true,
      )
      settle(120)

      // ThemeMode stays strictly device-local
      deviceA.repository.updateThemeMode(ThemeMode.DARK)
      deviceB.repository.updateThemeMode(ThemeMode.LIGHT)
      settle(120)
      assertEquals(ThemeMode.DARK, deviceA.repository.settingsFlow.first().themeMode)
      assertEquals(ThemeMode.LIGHT, deviceB.repository.settingsFlow.first().themeMode)

      // TrialManager state stays strictly device-local and unaffected by cloud sync
      val trialManager = TrialManager.getInstance(context)
      trialManager.onFreshAppLaunch()
      val trialBefore = trialManager.trialState.value
      assertEquals(TrialStatus.ACTIVE, trialBefore.status)

      // Employee photoPath excluded from remote doc & local photoPath preserved on remote update
      val localPhotoPath = "/data/user/0/com.aistudio.fueldesk/files/worker_photos/suresh.jpg"
      deviceA.repository.addEmployee(
        EmployeeEntity(
          name = "Suresh",
          phone = "9876543210",
          role = "Attendant",
          salaryAmount = 14000.0,
          salaryCycle = "Monthly",
          status = EmployeeStatus.ACTIVE,
          joinedDateMillis = System.currentTimeMillis(),
          photoPath = localPhotoPath,
        )
      )
      settle(200)

      val employeesB = deviceB.repository.employeesFlow.first()
      assertEquals(1, employeesB.size)
      assertEquals("", employeesB.first().photoPath)

      // Device B updates Suresh's salary -> Device A keeps its local photoPath!
      deviceB.repository.updateEmployee(employeesB.first().copy(salaryAmount = 15500.0))
      settle(200)

      val updatedOnA = deviceA.repository.employeesFlow.first().first()
      assertEquals(15500.0, updatedOnA.salaryAmount, 0.01)
      assertEquals(localPhotoPath, updatedOnA.photoPath)
      assertEquals(trialBefore.activationTimestampMs, trialManager.trialState.value.activationTimestampMs)
    } finally {
      deviceA.close()
      deviceB.close()
    }
  }

  @Test
  fun test7_migration7To8PreservesLocalDataIsolatesFromPumpAndSupportsImportOrKeepSeparate() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_7_8_sync_test_${System.nanoTime()}.db"
    val dbFile: File = context.getDatabasePath(dbName)
    dbFile.parentFile?.mkdirs()

    // Create genuine Room v7 schema & seed pre-existing local records
    val openHelper: SupportSQLiteOpenHelper =
      FrameworkSQLiteOpenHelperFactory().create(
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

              override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }
          )
          .build()
      )
    val v7 = openHelper.writableDatabase
    v7.execSQL("INSERT INTO app_settings VALUES (1, 'Legacy Station', '₹', 'DARK', 1)")
    v7.execSQL("INSERT INTO fuel_tanks VALUES ('PETROL', 20000, 9000, 8950, 2000, 104, 1000)")
    v7.execSQL("INSERT INTO fuel_sales VALUES (1, 'PETROL', 50, 5200, 'CASH', 2000, 'Legacy sale')")
    v7.execSQL("INSERT INTO credit_records VALUES (1, 'Legacy Fleet', '999', 3000, 2000, 'Fuel', 2000)")
    v7.execSQL("INSERT INTO credit_payments VALUES (1, 1, 1000, 2500, 'Part')")
    v7.close()
    openHelper.close()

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

    val cloud = InMemoryPumpCloudServer()
    val coordinator =
      PumpSyncCoordinator(
        dao = migratedDb.fuelDeskDao(),
        remoteDataSource = cloud.asRemoteDataSource(),
        workScheduler = RecordingWorkScheduler(),
        ioDispatcher = UnconfinedTestDispatcher(),
      )
    val repo =
      FuelDeskRepository(
        dao = migratedDb.fuelDeskDao(),
        activeScopeFlow = coordinator.activeWorkspaceScope,
        activeActorProvider = { coordinator.activeActor.value },
        permissionsProvider = { coordinator.effectivePermissions.value },
        remoteStockSummariesFlow = coordinator.remoteStockSummaries,
        onLocalMutation = { coordinator.notifyLocalMutation() },
      )

    try {
      // Offline local records preserved intact
      assertEquals(1, repo.salesFlow.first().size)
      assertEquals(3000.0, repo.creditDashboardSummaryFlow.first().totalCreditGiven, 0.01)

      // Link a new cloud pump -> local records are isolated & prompt is shown
      val pumpId = "PUMP-MIG007"
      coordinator.activateCloudWorkspace(
        pumpId = pumpId,
        pumpName = "Cloud Station",
        uid = "owner_mig",
        userName = "Owner",
        permissions = MemberPermissions.allEnabled(),
        isOnline = true,
      )
      settle(160)

      assertTrue(repo.salesFlow.first().isEmpty())
      val statusPrompt = coordinator.syncStatus.value
      assertTrue(statusPrompt.showLocalMigrationPrompt)
      assertTrue(statusPrompt.unlinkedLocalRecordCount >= 3)

      // Keep separate preserves local records in LOCAL scope & hides prompt
      coordinator.keepLocalRecordsSeparate()
      settle(100)
      assertFalse(coordinator.syncStatus.value.showLocalMigrationPrompt)
      assertEquals(1, migratedDb.fuelDeskDao().getAllSalesSync(LOCAL_WORKSPACE_SCOPE).size)

      // Explicit Import to Pump migrates LOCAL records into PUMP-MIG007 and pushes to cloud
      val importResult = coordinator.importLocalRecordsToPump()
      assertTrue(importResult.isSuccess)
      assertTrue((importResult.getOrNull() ?: 0) >= 3)
      settle(250)

      assertEquals(1, repo.salesFlow.first().size)
      assertEquals(1, cloud.sales[pumpId]?.size ?: 0)
      assertEquals(1, cloud.creditRecords[pumpId]?.size ?: 0)
      assertEquals(1, cloud.creditPayments[pumpId]?.size ?: 0)
    } finally {
      coordinator.close()
      migratedDb.close()
      dbFile.delete()
    }
  }

  @Test
  fun test8_memberDeactivationCleanupAndSyncUiComponents() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val cloud = InMemoryPumpCloudServer()
    val device = createDeviceHarness(context, cloud)
    try {
      val pumpId = "PUMP-UI0008"
      device.coordinator.activateCloudWorkspace(
        pumpId = pumpId,
        pumpName = "Sunrise Fuel",
        uid = "owner_ui",
        userName = "Owner",
        permissions = MemberPermissions.allEnabled(),
        isOnline = true,
      )
      settle(120)

      // Deactivating/signing out cleanly returns to Offline Local Mode
      device.coordinator.deactivateToOfflineLocal()
      assertEquals(LOCAL_WORKSPACE_SCOPE, device.coordinator.activeWorkspaceScope.value)
      assertEquals(SyncHealth.OFFLINE_LOCAL, device.coordinator.syncStatus.value.health)
      assertFalse(device.coordinator.syncStatus.value.isCloudWorkspace)
    } finally {
      device.close()
    }

    // Compose UI assertions for SyncStatusBadgePill, SyncStatusDetailCard & LocalDataMigrationBanner
    var retryClicks = 0
    var importClicks = 0
    var keepSeparateClicks = 0
    val uiState =
      SyncStatusUiState(
        isCloudWorkspace = true,
        pumpId = "PUMP-UI0008",
        pumpName = "Sunrise Fuel",
        health = SyncHealth.ERROR,
        pendingCount = 2,
        errorCount = 1,
        lastSyncAtMillis = System.currentTimeMillis() - 30_000L,
        isOnline = true,
        lastErrorMessage = "Permission denied on 1 record(s)",
        unlinkedLocalRecordCount = 4,
        showLocalMigrationPrompt = true,
      )

    composeTestRule.setContent {
      FuelDeskTheme(themeMode = ThemeMode.LIGHT) {
        androidx.compose.foundation.layout.Column {
          SyncStatusBadgePill(syncStatus = uiState, onClick = { retryClicks++ })
          SyncStatusDetailCard(syncStatus = uiState, onRetrySync = { retryClicks++ })
          LocalDataMigrationBanner(
            syncStatus = uiState,
            onImportLocalData = { importClicks++ },
            onKeepSeparate = { keepSeparateClicks++ },
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("sync_status_detail_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("Permission denied on 1 record(s)").assertIsDisplayed()
    composeTestRule.onNodeWithTag("sync_retry_button").performClick()
    assertEquals(1, retryClicks)

    composeTestRule.onNodeWithTag("local_migration_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("local_migration_keep_separate_button").performClick()
    composeTestRule.onNodeWithTag("local_migration_import_button").performClick()
    assertEquals(1, keepSeparateClicks)
    assertEquals(1, importClicks)
  }
}
