package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.AppSettingsEntity
import com.example.data.model.CreditPaymentEntity
import com.example.data.model.CreditRecordEntity
import com.example.data.model.DailyClosingEntity
import com.example.data.model.EmployeeEntity
import com.example.data.model.ExpenseEntity
import com.example.data.model.FuelDeliveryEntity
import com.example.data.model.FuelMarginEntity
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelTankEntity
import com.example.data.model.FuelType
import com.example.data.model.LOCAL_WORKSPACE_SCOPE
import com.example.data.model.OtherIncomeEntity
import com.example.data.model.StockAdjustmentEntity
import com.example.data.model.SyncState
import com.example.data.model.ThemeMode
import com.example.data.model.WorkspaceConfigEntity
import com.example.data.model.dailyClosingDocSyncId
import com.example.data.model.marginDocSyncId
import com.example.data.model.newSyncId
import com.example.data.model.tankDocSyncId
import kotlinx.coroutines.flow.Flow

data class TombstonePurgeCounts(
  val salesDeleted: Int = 0,
  val deliveriesDeleted: Int = 0,
  val adjustmentsDeleted: Int = 0,
  val expensesDeleted: Int = 0,
  val employeesDeleted: Int = 0,
  val dailyClosingsDeleted: Int = 0,
  val marginConfigsDeleted: Int = 0,
  val otherIncomesDeleted: Int = 0,
  val creditRecordsDeleted: Int = 0,
  val creditPaymentsDeleted: Int = 0,
) {
  val totalCount: Int
    get() =
      salesDeleted +
        deliveriesDeleted +
        adjustmentsDeleted +
        expensesDeleted +
        employeesDeleted +
        dailyClosingsDeleted +
        marginConfigsDeleted +
        otherIncomesDeleted +
        creditRecordsDeleted +
        creditPaymentsDeleted
}

@Dao
interface FuelDeskDao {

  // Device-local App Settings (ThemeMode & LOCAL workspace fallback)
  @Query("SELECT * FROM app_settings WHERE id = 1")
  fun observeSettings(): Flow<AppSettingsEntity?>

  @Query("SELECT * FROM app_settings WHERE id = 1")
  suspend fun getSettingsSync(): AppSettingsEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSettings(settings: AppSettingsEntity)

  // Workspace-scoped station configuration & sync metadata
  @Query("SELECT * FROM workspace_configs WHERE workspaceScope = :scope LIMIT 1")
  fun observeWorkspaceConfig(scope: String): Flow<WorkspaceConfigEntity?>

  @Query("SELECT * FROM workspace_configs WHERE workspaceScope = :scope LIMIT 1")
  suspend fun getWorkspaceConfigSync(scope: String): WorkspaceConfigEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertWorkspaceConfig(config: WorkspaceConfigEntity)

  // Tanks (scoped, non-deleted)
  @Query(
    "SELECT * FROM fuel_tanks WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY fuelType ASC"
  )
  fun observeTanks(scope: String = LOCAL_WORKSPACE_SCOPE): Flow<List<FuelTankEntity>>

  @Query(
    "SELECT * FROM fuel_tanks WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY fuelType ASC"
  )
  suspend fun getTanksSync(scope: String = LOCAL_WORKSPACE_SCOPE): List<FuelTankEntity>

  @Query(
    "SELECT * FROM fuel_tanks WHERE workspaceScope = :scope AND fuelType = :fuelType LIMIT 1"
  )
  suspend fun getTankSync(
    fuelType: FuelType,
    scope: String = LOCAL_WORKSPACE_SCOPE,
  ): FuelTankEntity?

  @Query("SELECT * FROM fuel_tanks WHERE workspaceScope = :scope AND syncId = :syncId LIMIT 1")
  suspend fun getTankBySyncId(scope: String, syncId: String): FuelTankEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTank(tank: FuelTankEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTanks(tanks: List<FuelTankEntity>)

  @Query(
    "SELECT COALESCE(SUM(litresSold), 0.0) FROM fuel_sales WHERE workspaceScope = :scope AND isDeleted = 0 AND fuelType = :fuelType"
  )
  suspend fun getTotalSoldLitresSync(
    fuelType: FuelType,
    scope: String = LOCAL_WORKSPACE_SCOPE,
  ): Double

  @Query(
    "SELECT COALESCE(SUM(litresReceived), 0.0) FROM fuel_deliveries WHERE workspaceScope = :scope AND isDeleted = 0 AND fuelType = :fuelType"
  )
  suspend fun getTotalReceivedLitresSync(
    fuelType: FuelType,
    scope: String = LOCAL_WORKSPACE_SCOPE,
  ): Double

  @Query(
    "SELECT COALESCE(SUM(deltaLitres), 0.0) FROM stock_adjustments WHERE workspaceScope = :scope AND isDeleted = 0 AND fuelType = :fuelType"
  )
  suspend fun getTotalAdjustmentDeltaSync(
    fuelType: FuelType,
    scope: String = LOCAL_WORKSPACE_SCOPE,
  ): Double

  @Transaction
  suspend fun recalculateTankStock(
    fuelType: FuelType,
    scope: String = LOCAL_WORKSPACE_SCOPE,
  ) {
    val tank = getTankSync(fuelType, scope) ?: return
    val totalReceived = getTotalReceivedLitresSync(fuelType, scope)
    val totalSold = getTotalSoldLitresSync(fuelType, scope)
    val totalAdjusted = getTotalAdjustmentDeltaSync(fuelType, scope)
    val computedCurrent = tank.openingStockLitres + totalReceived - totalSold + totalAdjusted
    upsertTank(
      tank.copy(
        currentStockLitres = computedCurrent,
        lastUpdatedMillis = System.currentTimeMillis(),
      )
    )
  }

  @Transaction
  suspend fun recalculateAllTanks(scope: String = LOCAL_WORKSPACE_SCOPE) {
    FuelType.entries.forEach { fuelType -> recalculateTankStock(fuelType, scope) }
  }

  @Transaction
  suspend fun updateTankConfigAndRecalculate(
    fuelType: FuelType,
    capacityLitres: Double,
    openingStockLitres: Double,
    lowStockLimitLitres: Double,
    defaultPricePerLitre: Double,
    fallbackTank: FuelTankEntity,
    scope: String = LOCAL_WORKSPACE_SCOPE,
    syncState: SyncState = SyncState.LOCAL_ONLY,
    actorUid: String = "",
    actorName: String = "",
  ) {
    val now = System.currentTimeMillis()
    val existing = getTankSync(fuelType, scope) ?: fallbackTank.copy(
      workspaceScope = scope,
      syncId = tankDocSyncId(scope, fuelType),
    )
    val totalReceived = getTotalReceivedLitresSync(fuelType, scope)
    val totalSold = getTotalSoldLitresSync(fuelType, scope)
    val totalAdjusted = getTotalAdjustmentDeltaSync(fuelType, scope)
    val computedCurrent = openingStockLitres + totalReceived - totalSold + totalAdjusted
    upsertTank(
      existing.copy(
        workspaceScope = scope,
        syncId = tankDocSyncId(scope, fuelType),
        capacityLitres = capacityLitres,
        openingStockLitres = openingStockLitres,
        currentStockLitres = computedCurrent,
        lowStockLimitLitres = lowStockLimitLitres,
        defaultPricePerLitre = defaultPricePerLitre,
        lastUpdatedMillis = now,
        syncState = syncState,
        isDeleted = false,
        clientCreatedAtMillis =
          if (existing.clientCreatedAtMillis > 0L) existing.clientCreatedAtMillis else now,
        clientUpdatedAtMillis = now,
        createdByUid = existing.createdByUid.ifBlank { actorUid },
        createdByName = existing.createdByName.ifBlank { actorName },
        updatedByUid = actorUid.ifBlank { existing.updatedByUid },
        updatedByName = actorName.ifBlank { existing.updatedByName },
        syncErrorMessage = null,
      )
    )
  }

  @Transaction
  suspend fun updateOpeningStockAndRecalculate(
    fuelType: FuelType,
    openingStockLitres: Double,
    fallbackTank: FuelTankEntity,
    scope: String = LOCAL_WORKSPACE_SCOPE,
    syncState: SyncState = SyncState.LOCAL_ONLY,
    actorUid: String = "",
    actorName: String = "",
  ) {
    val now = System.currentTimeMillis()
    val existing = getTankSync(fuelType, scope) ?: fallbackTank.copy(
      workspaceScope = scope,
      syncId = tankDocSyncId(scope, fuelType),
    )
    val totalReceived = getTotalReceivedLitresSync(fuelType, scope)
    val totalSold = getTotalSoldLitresSync(fuelType, scope)
    val totalAdjusted = getTotalAdjustmentDeltaSync(fuelType, scope)
    val computedCurrent = openingStockLitres + totalReceived - totalSold + totalAdjusted
    upsertTank(
      existing.copy(
        workspaceScope = scope,
        syncId = tankDocSyncId(scope, fuelType),
        openingStockLitres = openingStockLitres,
        currentStockLitres = computedCurrent,
        lastUpdatedMillis = now,
        syncState = syncState,
        isDeleted = false,
        clientCreatedAtMillis =
          if (existing.clientCreatedAtMillis > 0L) existing.clientCreatedAtMillis else now,
        clientUpdatedAtMillis = now,
        createdByUid = existing.createdByUid.ifBlank { actorUid },
        createdByName = existing.createdByName.ifBlank { actorName },
        updatedByUid = actorUid.ifBlank { existing.updatedByUid },
        updatedByName = actorName.ifBlank { existing.updatedByName },
        syncErrorMessage = null,
      )
    )
  }

  // Sales
  @Query(
    "SELECT * FROM fuel_sales WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY timestampMillis DESC, id DESC"
  )
  fun observeAllSales(scope: String = LOCAL_WORKSPACE_SCOPE): Flow<List<FuelSaleEntity>>

  @Query(
    "SELECT * FROM fuel_sales WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY timestampMillis DESC, id DESC"
  )
  suspend fun getAllSalesSync(scope: String = LOCAL_WORKSPACE_SCOPE): List<FuelSaleEntity>

  @Query("SELECT * FROM fuel_sales WHERE id = :id")
  suspend fun getSaleById(id: Long): FuelSaleEntity?

  @Query("SELECT * FROM fuel_sales WHERE workspaceScope = :scope AND syncId = :syncId LIMIT 1")
  suspend fun getSaleBySyncId(scope: String, syncId: String): FuelSaleEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSale(sale: FuelSaleEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSales(sales: List<FuelSaleEntity>)

  @Update suspend fun updateSaleRow(sale: FuelSaleEntity)

  @Delete suspend fun deleteSaleRow(sale: FuelSaleEntity)

  @Query("DELETE FROM fuel_sales WHERE workspaceScope = :scope")
  suspend fun deleteAllSales(scope: String = LOCAL_WORKSPACE_SCOPE)

  // Deliveries
  @Query(
    "SELECT * FROM fuel_deliveries WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY timestampMillis DESC, id DESC"
  )
  fun observeAllDeliveries(scope: String = LOCAL_WORKSPACE_SCOPE): Flow<List<FuelDeliveryEntity>>

  @Query(
    "SELECT * FROM fuel_deliveries WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY timestampMillis DESC, id DESC"
  )
  suspend fun getAllDeliveriesSync(scope: String = LOCAL_WORKSPACE_SCOPE): List<FuelDeliveryEntity>

  @Query("SELECT * FROM fuel_deliveries WHERE id = :id")
  suspend fun getDeliveryById(id: Long): FuelDeliveryEntity?

  @Query("SELECT * FROM fuel_deliveries WHERE workspaceScope = :scope AND syncId = :syncId LIMIT 1")
  suspend fun getDeliveryBySyncId(scope: String, syncId: String): FuelDeliveryEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertDelivery(delivery: FuelDeliveryEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertDeliveries(deliveries: List<FuelDeliveryEntity>)

  @Update suspend fun updateDeliveryRow(delivery: FuelDeliveryEntity)

  @Delete suspend fun deleteDeliveryRow(delivery: FuelDeliveryEntity)

  @Query("DELETE FROM fuel_deliveries WHERE workspaceScope = :scope")
  suspend fun deleteAllDeliveries(scope: String = LOCAL_WORKSPACE_SCOPE)

  // Stock adjustments
  @Query(
    "SELECT * FROM stock_adjustments WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY timestampMillis DESC, id DESC"
  )
  fun observeStockAdjustments(
    scope: String = LOCAL_WORKSPACE_SCOPE
  ): Flow<List<StockAdjustmentEntity>>

  @Query(
    "SELECT * FROM stock_adjustments WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY timestampMillis DESC, id DESC"
  )
  suspend fun getAllAdjustmentsSync(
    scope: String = LOCAL_WORKSPACE_SCOPE
  ): List<StockAdjustmentEntity>

  @Query(
    "SELECT * FROM stock_adjustments WHERE workspaceScope = :scope AND syncId = :syncId LIMIT 1"
  )
  suspend fun getAdjustmentBySyncId(scope: String, syncId: String): StockAdjustmentEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAdjustment(adjustment: StockAdjustmentEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAdjustments(adjustments: List<StockAdjustmentEntity>)

  @Update suspend fun updateAdjustmentRow(adjustment: StockAdjustmentEntity)

  @Query("DELETE FROM stock_adjustments WHERE workspaceScope = :scope")
  suspend fun deleteAllAdjustments(scope: String = LOCAL_WORKSPACE_SCOPE)

  // Expenses
  @Query(
    "SELECT * FROM expenses WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC"
  )
  fun observeAllExpenses(scope: String = LOCAL_WORKSPACE_SCOPE): Flow<List<ExpenseEntity>>

  @Query(
    "SELECT * FROM expenses WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC"
  )
  suspend fun getAllExpensesSync(scope: String = LOCAL_WORKSPACE_SCOPE): List<ExpenseEntity>

  @Query("SELECT * FROM expenses WHERE id = :id")
  suspend fun getExpenseById(id: Long): ExpenseEntity?

  @Query("SELECT * FROM expenses WHERE workspaceScope = :scope AND syncId = :syncId LIMIT 1")
  suspend fun getExpenseBySyncId(scope: String, syncId: String): ExpenseEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertExpense(expense: ExpenseEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertExpenses(expenses: List<ExpenseEntity>)

  @Update suspend fun updateExpense(expense: ExpenseEntity)

  @Delete suspend fun deleteExpense(expense: ExpenseEntity)

  @Query("DELETE FROM expenses WHERE workspaceScope = :scope")
  suspend fun deleteAllExpenses(scope: String = LOCAL_WORKSPACE_SCOPE)

  // Employees
  @Query(
    "SELECT * FROM employees WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY status ASC, name ASC"
  )
  fun observeAllEmployees(scope: String = LOCAL_WORKSPACE_SCOPE): Flow<List<EmployeeEntity>>

  @Query(
    "SELECT * FROM employees WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY name ASC"
  )
  suspend fun getAllEmployeesSync(scope: String = LOCAL_WORKSPACE_SCOPE): List<EmployeeEntity>

  @Query("SELECT * FROM employees WHERE id = :id")
  suspend fun getEmployeeById(id: Long): EmployeeEntity?

  @Query("SELECT * FROM employees WHERE workspaceScope = :scope AND syncId = :syncId LIMIT 1")
  suspend fun getEmployeeBySyncId(scope: String, syncId: String): EmployeeEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertEmployee(employee: EmployeeEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertEmployees(employees: List<EmployeeEntity>)

  @Update suspend fun updateEmployee(employee: EmployeeEntity)

  @Delete suspend fun deleteEmployee(employee: EmployeeEntity)

  @Query("DELETE FROM employees WHERE workspaceScope = :scope")
  suspend fun deleteAllEmployees(scope: String = LOCAL_WORKSPACE_SCOPE)

  // Daily Closings
  @Query(
    "SELECT * FROM daily_closings WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY dateMillis DESC"
  )
  fun observeDailyClosings(scope: String = LOCAL_WORKSPACE_SCOPE): Flow<List<DailyClosingEntity>>

  @Query(
    "SELECT * FROM daily_closings WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY dateMillis DESC"
  )
  suspend fun getAllDailyClosingsSync(
    scope: String = LOCAL_WORKSPACE_SCOPE
  ): List<DailyClosingEntity>

  @Query("SELECT * FROM daily_closings WHERE workspaceScope = :scope AND syncId = :syncId LIMIT 1")
  suspend fun getDailyClosingBySyncId(scope: String, syncId: String): DailyClosingEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDailyClosing(closing: DailyClosingEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDailyClosings(closings: List<DailyClosingEntity>)

  @Query("DELETE FROM daily_closings WHERE workspaceScope = :scope")
  suspend fun deleteAllDailyClosings(scope: String = LOCAL_WORKSPACE_SCOPE)

  // Fuel Margins (dated history)
  @Query(
    "SELECT * FROM fuel_margin_configs WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY effectiveDateKey DESC, id DESC"
  )
  fun observeMarginConfigs(scope: String = LOCAL_WORKSPACE_SCOPE): Flow<List<FuelMarginEntity>>

  @Query(
    "SELECT * FROM fuel_margin_configs WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY effectiveDateKey DESC, id DESC"
  )
  suspend fun getAllMarginConfigsSync(
    scope: String = LOCAL_WORKSPACE_SCOPE
  ): List<FuelMarginEntity>

  @Query(
    "SELECT * FROM fuel_margin_configs WHERE workspaceScope = :scope AND effectiveDateKey = :dateKey LIMIT 1"
  )
  suspend fun getMarginConfigByDateKey(
    dateKey: String,
    scope: String = LOCAL_WORKSPACE_SCOPE,
  ): FuelMarginEntity?

  @Query(
    "SELECT * FROM fuel_margin_configs WHERE workspaceScope = :scope AND syncId = :syncId LIMIT 1"
  )
  suspend fun getMarginConfigBySyncId(scope: String, syncId: String): FuelMarginEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertMarginConfig(config: FuelMarginEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertMarginConfigs(configs: List<FuelMarginEntity>)

  @Update suspend fun updateMarginConfig(config: FuelMarginEntity)

  @Delete suspend fun deleteMarginConfig(config: FuelMarginEntity)

  @Query("DELETE FROM fuel_margin_configs WHERE workspaceScope = :scope")
  suspend fun deleteAllMarginConfigs(scope: String = LOCAL_WORKSPACE_SCOPE)

  @Transaction
  suspend fun upsertMarginForEffectiveDate(config: FuelMarginEntity) {
    val scope = config.workspaceScope
    val existing = getMarginConfigByDateKey(config.effectiveDateKey, scope)
    val now = System.currentTimeMillis()
    if (existing != null) {
      updateMarginConfig(
        config.copy(
          id = existing.id,
          syncId = existing.syncId.ifBlank { marginDocSyncId(scope, config.effectiveDateKey) },
          isDeleted = false,
          deletedAtMillis = null,
          deletedByUid = null,
          clientCreatedAtMillis =
            if (existing.clientCreatedAtMillis > 0L) existing.clientCreatedAtMillis else now,
          clientUpdatedAtMillis = now,
          updatedAtMillis = now,
        )
      )
    } else {
      insertMarginConfig(
        config.copy(
          id = 0L,
          syncId = config.syncId.ifBlank { marginDocSyncId(scope, config.effectiveDateKey) },
          clientCreatedAtMillis = now,
          clientUpdatedAtMillis = now,
          updatedAtMillis = now,
        )
      )
    }
  }

  // Other Income (optional)
  @Query(
    "SELECT * FROM other_incomes WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC"
  )
  fun observeOtherIncomes(scope: String = LOCAL_WORKSPACE_SCOPE): Flow<List<OtherIncomeEntity>>

  @Query(
    "SELECT * FROM other_incomes WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY dateMillis DESC, id DESC"
  )
  suspend fun getAllOtherIncomesSync(scope: String = LOCAL_WORKSPACE_SCOPE): List<OtherIncomeEntity>

  @Query("SELECT * FROM other_incomes WHERE id = :id")
  suspend fun getOtherIncomeById(id: Long): OtherIncomeEntity?

  @Query("SELECT * FROM other_incomes WHERE workspaceScope = :scope AND syncId = :syncId LIMIT 1")
  suspend fun getOtherIncomeBySyncId(scope: String, syncId: String): OtherIncomeEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertOtherIncome(income: OtherIncomeEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertOtherIncomes(incomes: List<OtherIncomeEntity>)

  @Update suspend fun updateOtherIncome(income: OtherIncomeEntity)

  @Delete suspend fun deleteOtherIncome(income: OtherIncomeEntity)

  @Query("DELETE FROM other_incomes WHERE workspaceScope = :scope")
  suspend fun deleteAllOtherIncomes(scope: String = LOCAL_WORKSPACE_SCOPE)

  // Credit Management
  @Query(
    "SELECT * FROM credit_records WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY creditDateMillis DESC, id DESC"
  )
  fun observeCreditRecords(scope: String = LOCAL_WORKSPACE_SCOPE): Flow<List<CreditRecordEntity>>

  @Query(
    "SELECT * FROM credit_records WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY creditDateMillis DESC, id DESC"
  )
  suspend fun getAllCreditRecordsSync(
    scope: String = LOCAL_WORKSPACE_SCOPE
  ): List<CreditRecordEntity>

  @Query("SELECT * FROM credit_records WHERE id = :id")
  suspend fun getCreditRecordById(id: Long): CreditRecordEntity?

  @Query("SELECT * FROM credit_records WHERE workspaceScope = :scope AND syncId = :syncId LIMIT 1")
  suspend fun getCreditRecordBySyncId(scope: String, syncId: String): CreditRecordEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCreditRecord(record: CreditRecordEntity): Long

  @Query("UPDATE credit_records SET billNumber = :billNumber WHERE id = :id")
  suspend fun updateCreditRecordBillNumber(id: Long, billNumber: String)

  @Transaction
  suspend fun insertCreditRecordWithBillId(record: CreditRecordEntity): Long {
    val insertedId = insertCreditRecord(record)
    if (record.billNumber.isBlank()) {
      updateCreditRecordBillNumber(insertedId, "CR-${insertedId.toString().padStart(4, '0')}")
    }
    return insertedId
  }

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCreditRecords(records: List<CreditRecordEntity>)

  @Update suspend fun updateCreditRecord(record: CreditRecordEntity)

  @Delete suspend fun deleteCreditRecord(record: CreditRecordEntity)

  @Query("DELETE FROM credit_records WHERE workspaceScope = :scope")
  suspend fun deleteAllCreditRecords(scope: String = LOCAL_WORKSPACE_SCOPE)

  @Query(
    "SELECT * FROM credit_payments WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY paymentDateMillis DESC, id DESC"
  )
  fun observeCreditPayments(scope: String = LOCAL_WORKSPACE_SCOPE): Flow<List<CreditPaymentEntity>>

  @Query(
    "SELECT * FROM credit_payments WHERE workspaceScope = :scope AND isDeleted = 0 ORDER BY paymentDateMillis DESC, id DESC"
  )
  suspend fun getAllCreditPaymentsSync(
    scope: String = LOCAL_WORKSPACE_SCOPE
  ): List<CreditPaymentEntity>

  @Query("SELECT * FROM credit_payments WHERE id = :id")
  suspend fun getCreditPaymentById(id: Long): CreditPaymentEntity?

  @Query("SELECT * FROM credit_payments WHERE workspaceScope = :scope AND syncId = :syncId LIMIT 1")
  suspend fun getCreditPaymentBySyncId(scope: String, syncId: String): CreditPaymentEntity?

  @Query(
    "SELECT * FROM credit_payments WHERE creditRecordId = :creditRecordId AND isDeleted = 0 ORDER BY paymentDateMillis DESC, id DESC"
  )
  suspend fun getPaymentsForCreditSync(creditRecordId: Long): List<CreditPaymentEntity>

  @Query("SELECT * FROM credit_payments WHERE creditRecordId = :creditRecordId")
  suspend fun getAllPaymentsIncludingDeletedForCreditSync(
    creditRecordId: Long
  ): List<CreditPaymentEntity>

  @Query(
    "SELECT COALESCE(SUM(amountPaid), 0.0) FROM credit_payments WHERE creditRecordId = :creditRecordId AND isDeleted = 0"
  )
  suspend fun getTotalPaidForCreditSync(creditRecordId: Long): Double

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCreditPayment(payment: CreditPaymentEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCreditPayments(payments: List<CreditPaymentEntity>)

  @Update suspend fun updateCreditPayment(payment: CreditPaymentEntity)

  @Delete suspend fun deleteCreditPayment(payment: CreditPaymentEntity)

  @Query("DELETE FROM credit_payments WHERE workspaceScope = :scope")
  suspend fun deleteAllCreditPayments(scope: String = LOCAL_WORKSPACE_SCOPE)

  @Transaction
  suspend fun recordCreditPaymentVerified(
    creditRecordId: Long,
    amountPaid: Double,
    paymentDateMillis: Long,
    note: String,
    syncState: SyncState = SyncState.LOCAL_ONLY,
    actorUid: String = "",
    actorName: String = "",
  ): CreditPaymentEntity {
    val record = getCreditRecordById(creditRecordId)
      ?: throw IllegalArgumentException("Credit record not found")
    val alreadyPaid = getTotalPaidForCreditSync(creditRecordId)
    val remaining = (record.creditAmount - alreadyPaid).coerceAtLeast(0.0)
    require(amountPaid.isFinite() && amountPaid > 0.0) {
      "Enter a valid payment amount greater than 0"
    }
    require(remaining > 0.009) {
      "This credit record is already fully paid"
    }
    require(amountPaid <= remaining + 0.01) {
      "Payment cannot exceed remaining balance"
    }
    val appliedAmount = minOf(amountPaid, remaining)
    val now = System.currentTimeMillis()
    val entity =
      CreditPaymentEntity(
        creditRecordId = creditRecordId,
        amountPaid = appliedAmount,
        paymentDateMillis = paymentDateMillis,
        note = note.trim(),
        creditSyncId = record.syncId,
        workspaceScope = record.workspaceScope,
        syncId = newSyncId(),
        syncState = syncState,
        isDeleted = false,
        clientCreatedAtMillis = now,
        clientUpdatedAtMillis = now,
        createdByUid = actorUid,
        createdByName = actorName,
        updatedByUid = actorUid,
        updatedByName = actorName,
      )
    val insertedId = insertCreditPayment(entity)
    return entity.copy(id = insertedId)
  }

  @Transaction
  suspend fun ensureDefaultsInitialized(scope: String = LOCAL_WORKSPACE_SCOPE) {
    if (getSettingsSync() == null) {
      upsertSettings(
        AppSettingsEntity(
          id = 1,
          stationName = "My Petrol Pump",
          currencySymbol = "₹",
          themeMode = ThemeMode.SYSTEM,
          setupCompleted = false,
        )
      )
    }
    if (scope == LOCAL_WORKSPACE_SCOPE && getWorkspaceConfigSync(scope) == null) {
      val localApp = getSettingsSync()
      upsertWorkspaceConfig(
        WorkspaceConfigEntity(
          workspaceScope = LOCAL_WORKSPACE_SCOPE,
          stationName = localApp?.stationName ?: "My Petrol Pump",
          setupCompleted = localApp?.setupCompleted ?: false,
        )
      )
    }
    val now = System.currentTimeMillis()
    if (getTankSync(FuelType.PETROL, scope) == null) {
      upsertTank(
        FuelTankEntity(
          fuelType = FuelType.PETROL,
          capacityLitres = 20000.0,
          openingStockLitres = 0.0,
          currentStockLitres = 0.0,
          lowStockLimitLitres = 2000.0,
          defaultPricePerLitre = 0.0,
          lastUpdatedMillis = now,
          workspaceScope = scope,
          syncId = tankDocSyncId(scope, FuelType.PETROL),
        )
      )
    }
    if (getTankSync(FuelType.DIESEL, scope) == null) {
      upsertTank(
        FuelTankEntity(
          fuelType = FuelType.DIESEL,
          capacityLitres = 30000.0,
          openingStockLitres = 0.0,
          currentStockLitres = 0.0,
          lowStockLimitLitres = 3000.0,
          defaultPricePerLitre = 0.0,
          lastUpdatedMillis = now,
          workspaceScope = scope,
          syncId = tankDocSyncId(scope, FuelType.DIESEL),
        )
      )
    }
  }

  @Transaction
  suspend fun recordSaleAndDeductStock(sale: FuelSaleEntity) {
    insertSale(sale)
    recalculateTankStock(sale.fuelType, sale.workspaceScope)
  }

  @Transaction
  suspend fun updateSaleAndAdjustStock(updatedSale: FuelSaleEntity) {
    val existing = getSaleById(updatedSale.id) ?: return
    updateSaleRow(
      updatedSale.copy(
        workspaceScope = existing.workspaceScope,
        syncId = existing.syncId,
        clientCreatedAtMillis = existing.clientCreatedAtMillis,
        createdByUid = existing.createdByUid,
        createdByName = existing.createdByName,
      )
    )
    recalculateTankStock(existing.fuelType, existing.workspaceScope)
    if (existing.fuelType != updatedSale.fuelType) {
      recalculateTankStock(updatedSale.fuelType, existing.workspaceScope)
    }
  }

  @Transaction
  suspend fun deleteSaleAndRestoreStock(
    sale: FuelSaleEntity,
    softDelete: Boolean = false,
    deletedByUid: String = "",
  ) {
    val existing = getSaleById(sale.id) ?: return
    if (softDelete) {
      val now = System.currentTimeMillis()
      updateSaleRow(
        existing.copy(
          isDeleted = true,
          syncState = SyncState.PENDING_DELETE,
          deletedAtMillis = now,
          deletedByUid = deletedByUid,
          clientUpdatedAtMillis = now,
          updatedByUid = deletedByUid,
          syncErrorMessage = null,
        )
      )
    } else {
      deleteSaleRow(existing)
    }
    recalculateTankStock(existing.fuelType, existing.workspaceScope)
  }

  @Transaction
  suspend fun recordDeliveryAndAddStock(delivery: FuelDeliveryEntity) {
    insertDelivery(delivery)
    recalculateTankStock(delivery.fuelType, delivery.workspaceScope)
  }

  @Transaction
  suspend fun updateDeliveryAndAdjustStock(updatedDelivery: FuelDeliveryEntity) {
    val existing = getDeliveryById(updatedDelivery.id) ?: return
    updateDeliveryRow(
      updatedDelivery.copy(
        workspaceScope = existing.workspaceScope,
        syncId = existing.syncId,
        clientCreatedAtMillis = existing.clientCreatedAtMillis,
        createdByUid = existing.createdByUid,
        createdByName = existing.createdByName,
      )
    )
    recalculateTankStock(existing.fuelType, existing.workspaceScope)
    if (existing.fuelType != updatedDelivery.fuelType) {
      recalculateTankStock(updatedDelivery.fuelType, existing.workspaceScope)
    }
  }

  @Transaction
  suspend fun deleteDeliveryAndRevertStock(
    delivery: FuelDeliveryEntity,
    softDelete: Boolean = false,
    deletedByUid: String = "",
  ) {
    val existing = getDeliveryById(delivery.id) ?: return
    if (softDelete) {
      val now = System.currentTimeMillis()
      updateDeliveryRow(
        existing.copy(
          isDeleted = true,
          syncState = SyncState.PENDING_DELETE,
          deletedAtMillis = now,
          deletedByUid = deletedByUid,
          clientUpdatedAtMillis = now,
          updatedByUid = deletedByUid,
          syncErrorMessage = null,
        )
      )
    } else {
      deleteDeliveryRow(existing)
    }
    recalculateTankStock(existing.fuelType, existing.workspaceScope)
  }

  @Transaction
  suspend fun updateManualStock(
    fuelType: FuelType,
    newStockLitres: Double,
    reason: String,
    scope: String = LOCAL_WORKSPACE_SCOPE,
    syncState: SyncState = SyncState.LOCAL_ONLY,
    actorUid: String = "",
    actorName: String = "",
  ): StockAdjustmentEntity? {
    val tank = getTankSync(fuelType, scope) ?: return null
    val currentBefore =
      tank.openingStockLitres +
        getTotalReceivedLitresSync(fuelType, scope) -
        getTotalSoldLitresSync(fuelType, scope) +
        getTotalAdjustmentDeltaSync(fuelType, scope)
    val now = System.currentTimeMillis()
    val delta = newStockLitres - currentBefore
    val adj =
      StockAdjustmentEntity(
        fuelType = fuelType,
        previousStockLitres = currentBefore,
        newStockLitres = newStockLitres,
        deltaLitres = delta,
        timestampMillis = now,
        reason = reason.ifBlank { "Manual dip reading update" },
        workspaceScope = scope,
        syncId = newSyncId(),
        syncState = syncState,
        isDeleted = false,
        clientCreatedAtMillis = now,
        clientUpdatedAtMillis = now,
        createdByUid = actorUid,
        createdByName = actorName,
        updatedByUid = actorUid,
        updatedByName = actorName,
      )
    val insertedId = insertAdjustment(adj)
    recalculateTankStock(fuelType, scope)
    return adj.copy(id = insertedId)
  }

  // Sync queue queries & counts
  @Query(
    """
    SELECT
      (SELECT COUNT(*) FROM fuel_tanks WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE')) +
      (SELECT COUNT(*) FROM fuel_sales WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE')) +
      (SELECT COUNT(*) FROM fuel_deliveries WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE')) +
      (SELECT COUNT(*) FROM stock_adjustments WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE')) +
      (SELECT COUNT(*) FROM expenses WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE')) +
      (SELECT COUNT(*) FROM employees WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE')) +
      (SELECT COUNT(*) FROM daily_closings WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE')) +
      (SELECT COUNT(*) FROM fuel_margin_configs WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE')) +
      (SELECT COUNT(*) FROM other_incomes WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE')) +
      (SELECT COUNT(*) FROM credit_records WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE')) +
      (SELECT COUNT(*) FROM credit_payments WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE'))
    """
  )
  fun observePendingSyncCount(scope: String): Flow<Int>

  @Query(
    """
    SELECT
      (SELECT COUNT(*) FROM fuel_tanks WHERE workspaceScope = :scope AND syncState = 'ERROR') +
      (SELECT COUNT(*) FROM fuel_sales WHERE workspaceScope = :scope AND syncState = 'ERROR') +
      (SELECT COUNT(*) FROM fuel_deliveries WHERE workspaceScope = :scope AND syncState = 'ERROR') +
      (SELECT COUNT(*) FROM stock_adjustments WHERE workspaceScope = :scope AND syncState = 'ERROR') +
      (SELECT COUNT(*) FROM expenses WHERE workspaceScope = :scope AND syncState = 'ERROR') +
      (SELECT COUNT(*) FROM employees WHERE workspaceScope = :scope AND syncState = 'ERROR') +
      (SELECT COUNT(*) FROM daily_closings WHERE workspaceScope = :scope AND syncState = 'ERROR') +
      (SELECT COUNT(*) FROM fuel_margin_configs WHERE workspaceScope = :scope AND syncState = 'ERROR') +
      (SELECT COUNT(*) FROM other_incomes WHERE workspaceScope = :scope AND syncState = 'ERROR') +
      (SELECT COUNT(*) FROM credit_records WHERE workspaceScope = :scope AND syncState = 'ERROR') +
      (SELECT COUNT(*) FROM credit_payments WHERE workspaceScope = :scope AND syncState = 'ERROR')
    """
  )
  fun observeSyncErrorCount(scope: String): Flow<Int>

  @Query(
    "SELECT * FROM fuel_tanks WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE')"
  )
  suspend fun getPendingTanksSync(scope: String): List<FuelTankEntity>

  @Query(
    "SELECT * FROM fuel_sales WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE') ORDER BY clientCreatedAtMillis ASC"
  )
  suspend fun getPendingSalesSync(scope: String): List<FuelSaleEntity>

  @Query(
    "SELECT * FROM fuel_deliveries WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE') ORDER BY clientCreatedAtMillis ASC"
  )
  suspend fun getPendingDeliveriesSync(scope: String): List<FuelDeliveryEntity>

  @Query(
    "SELECT * FROM stock_adjustments WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE') ORDER BY clientCreatedAtMillis ASC"
  )
  suspend fun getPendingAdjustmentsSync(scope: String): List<StockAdjustmentEntity>

  @Query(
    "SELECT * FROM expenses WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE') ORDER BY clientCreatedAtMillis ASC"
  )
  suspend fun getPendingExpensesSync(scope: String): List<ExpenseEntity>

  @Query(
    "SELECT * FROM employees WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE') ORDER BY clientCreatedAtMillis ASC"
  )
  suspend fun getPendingEmployeesSync(scope: String): List<EmployeeEntity>

  @Query(
    "SELECT * FROM daily_closings WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE') ORDER BY clientCreatedAtMillis ASC"
  )
  suspend fun getPendingDailyClosingsSync(scope: String): List<DailyClosingEntity>

  @Query(
    "SELECT * FROM fuel_margin_configs WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE') ORDER BY clientCreatedAtMillis ASC"
  )
  suspend fun getPendingMarginConfigsSync(scope: String): List<FuelMarginEntity>

  @Query(
    "SELECT * FROM other_incomes WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE') ORDER BY clientCreatedAtMillis ASC"
  )
  suspend fun getPendingOtherIncomesSync(scope: String): List<OtherIncomeEntity>

  @Query(
    "SELECT * FROM credit_records WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE') ORDER BY clientCreatedAtMillis ASC"
  )
  suspend fun getPendingCreditRecordsSync(scope: String): List<CreditRecordEntity>

  @Query(
    "SELECT * FROM credit_payments WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE') ORDER BY clientCreatedAtMillis ASC"
  )
  suspend fun getPendingCreditPaymentsSync(scope: String): List<CreditPaymentEntity>

  // Requeue errored rows on explicit user retry
  @Transaction
  suspend fun requeueErroredItems(scope: String) {
    requeueErroredTanks(scope)
    requeueErroredSales(scope)
    requeueErroredDeliveries(scope)
    requeueErroredAdjustments(scope)
    requeueErroredExpenses(scope)
    requeueErroredEmployees(scope)
    requeueErroredClosings(scope)
    requeueErroredMargins(scope)
    requeueErroredOtherIncomes(scope)
    requeueErroredCreditRecords(scope)
    requeueErroredCreditPayments(scope)
  }

  @Query(
    "UPDATE fuel_tanks SET syncState = CASE WHEN isDeleted = 1 THEN 'PENDING_DELETE' ELSE 'PENDING_UPLOAD' END, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncState = 'ERROR'"
  )
  suspend fun requeueErroredTanks(scope: String)

  @Query(
    "UPDATE fuel_sales SET syncState = CASE WHEN isDeleted = 1 THEN 'PENDING_DELETE' ELSE 'PENDING_UPLOAD' END, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncState = 'ERROR'"
  )
  suspend fun requeueErroredSales(scope: String)

  @Query(
    "UPDATE fuel_deliveries SET syncState = CASE WHEN isDeleted = 1 THEN 'PENDING_DELETE' ELSE 'PENDING_UPLOAD' END, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncState = 'ERROR'"
  )
  suspend fun requeueErroredDeliveries(scope: String)

  @Query(
    "UPDATE stock_adjustments SET syncState = CASE WHEN isDeleted = 1 THEN 'PENDING_DELETE' ELSE 'PENDING_UPLOAD' END, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncState = 'ERROR'"
  )
  suspend fun requeueErroredAdjustments(scope: String)

  @Query(
    "UPDATE expenses SET syncState = CASE WHEN isDeleted = 1 THEN 'PENDING_DELETE' ELSE 'PENDING_UPLOAD' END, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncState = 'ERROR'"
  )
  suspend fun requeueErroredExpenses(scope: String)

  @Query(
    "UPDATE employees SET syncState = CASE WHEN isDeleted = 1 THEN 'PENDING_DELETE' ELSE 'PENDING_UPLOAD' END, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncState = 'ERROR'"
  )
  suspend fun requeueErroredEmployees(scope: String)

  @Query(
    "UPDATE daily_closings SET syncState = CASE WHEN isDeleted = 1 THEN 'PENDING_DELETE' ELSE 'PENDING_UPLOAD' END, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncState = 'ERROR'"
  )
  suspend fun requeueErroredClosings(scope: String)

  @Query(
    "UPDATE fuel_margin_configs SET syncState = CASE WHEN isDeleted = 1 THEN 'PENDING_DELETE' ELSE 'PENDING_UPLOAD' END, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncState = 'ERROR'"
  )
  suspend fun requeueErroredMargins(scope: String)

  @Query(
    "UPDATE other_incomes SET syncState = CASE WHEN isDeleted = 1 THEN 'PENDING_DELETE' ELSE 'PENDING_UPLOAD' END, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncState = 'ERROR'"
  )
  suspend fun requeueErroredOtherIncomes(scope: String)

  @Query(
    "UPDATE credit_records SET syncState = CASE WHEN isDeleted = 1 THEN 'PENDING_DELETE' ELSE 'PENDING_UPLOAD' END, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncState = 'ERROR'"
  )
  suspend fun requeueErroredCreditRecords(scope: String)

  @Query(
    "UPDATE credit_payments SET syncState = CASE WHEN isDeleted = 1 THEN 'PENDING_DELETE' ELSE 'PENDING_UPLOAD' END, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncState = 'ERROR'"
  )
  suspend fun requeueErroredCreditPayments(scope: String)

  // Conditional sync-state updates (only apply if clientUpdatedAtMillis still matches snapshot)
  @Query(
    "UPDATE fuel_tanks SET syncState = 'SYNCED', serverUpdatedAtMillis = :serverMs, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markTankSynced(scope: String, syncId: String, clientUpdatedMs: Long, serverMs: Long)

  @Query(
    "UPDATE fuel_tanks SET syncState = 'ERROR', syncErrorMessage = :errorMessage WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markTankSyncError(scope: String, syncId: String, clientUpdatedMs: Long, errorMessage: String)

  @Query(
    "UPDATE fuel_sales SET syncState = 'SYNCED', serverUpdatedAtMillis = :serverMs, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markSaleSynced(scope: String, syncId: String, clientUpdatedMs: Long, serverMs: Long)

  @Query(
    "UPDATE fuel_sales SET syncState = 'ERROR', syncErrorMessage = :errorMessage WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markSaleSyncError(scope: String, syncId: String, clientUpdatedMs: Long, errorMessage: String)

  @Query(
    "UPDATE fuel_deliveries SET syncState = 'SYNCED', serverUpdatedAtMillis = :serverMs, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markDeliverySynced(scope: String, syncId: String, clientUpdatedMs: Long, serverMs: Long)

  @Query(
    "UPDATE fuel_deliveries SET syncState = 'ERROR', syncErrorMessage = :errorMessage WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markDeliverySyncError(scope: String, syncId: String, clientUpdatedMs: Long, errorMessage: String)

  @Query(
    "UPDATE stock_adjustments SET syncState = 'SYNCED', serverUpdatedAtMillis = :serverMs, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markAdjustmentSynced(scope: String, syncId: String, clientUpdatedMs: Long, serverMs: Long)

  @Query(
    "UPDATE stock_adjustments SET syncState = 'ERROR', syncErrorMessage = :errorMessage WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markAdjustmentSyncError(scope: String, syncId: String, clientUpdatedMs: Long, errorMessage: String)

  @Query(
    "UPDATE expenses SET syncState = 'SYNCED', serverUpdatedAtMillis = :serverMs, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markExpenseSynced(scope: String, syncId: String, clientUpdatedMs: Long, serverMs: Long)

  @Query(
    "UPDATE expenses SET syncState = 'ERROR', syncErrorMessage = :errorMessage WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markExpenseSyncError(scope: String, syncId: String, clientUpdatedMs: Long, errorMessage: String)

  @Query(
    "UPDATE employees SET syncState = 'SYNCED', serverUpdatedAtMillis = :serverMs, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markEmployeeSynced(scope: String, syncId: String, clientUpdatedMs: Long, serverMs: Long)

  @Query(
    "UPDATE employees SET syncState = 'ERROR', syncErrorMessage = :errorMessage WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markEmployeeSyncError(scope: String, syncId: String, clientUpdatedMs: Long, errorMessage: String)

  @Query(
    "UPDATE daily_closings SET syncState = 'SYNCED', serverUpdatedAtMillis = :serverMs, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markDailyClosingSynced(scope: String, syncId: String, clientUpdatedMs: Long, serverMs: Long)

  @Query(
    "UPDATE daily_closings SET syncState = 'ERROR', syncErrorMessage = :errorMessage WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markDailyClosingSyncError(scope: String, syncId: String, clientUpdatedMs: Long, errorMessage: String)

  @Query(
    "UPDATE fuel_margin_configs SET syncState = 'SYNCED', serverUpdatedAtMillis = :serverMs, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markMarginConfigSynced(scope: String, syncId: String, clientUpdatedMs: Long, serverMs: Long)

  @Query(
    "UPDATE fuel_margin_configs SET syncState = 'ERROR', syncErrorMessage = :errorMessage WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markMarginConfigSyncError(scope: String, syncId: String, clientUpdatedMs: Long, errorMessage: String)

  @Query(
    "UPDATE other_incomes SET syncState = 'SYNCED', serverUpdatedAtMillis = :serverMs, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markOtherIncomeSynced(scope: String, syncId: String, clientUpdatedMs: Long, serverMs: Long)

  @Query(
    "UPDATE other_incomes SET syncState = 'ERROR', syncErrorMessage = :errorMessage WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markOtherIncomeSyncError(scope: String, syncId: String, clientUpdatedMs: Long, errorMessage: String)

  @Query(
    "UPDATE credit_records SET syncState = 'SYNCED', serverUpdatedAtMillis = :serverMs, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markCreditRecordSynced(scope: String, syncId: String, clientUpdatedMs: Long, serverMs: Long)

  @Query(
    "UPDATE credit_records SET syncState = 'ERROR', syncErrorMessage = :errorMessage WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markCreditRecordSyncError(scope: String, syncId: String, clientUpdatedMs: Long, errorMessage: String)

  @Query(
    "UPDATE credit_payments SET syncState = 'SYNCED', serverUpdatedAtMillis = :serverMs, syncErrorMessage = NULL WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markCreditPaymentSynced(scope: String, syncId: String, clientUpdatedMs: Long, serverMs: Long)

  @Query(
    "UPDATE credit_payments SET syncState = 'ERROR', syncErrorMessage = :errorMessage WHERE workspaceScope = :scope AND syncId = :syncId AND clientUpdatedAtMillis = :clientUpdatedMs"
  )
  suspend fun markCreditPaymentSyncError(scope: String, syncId: String, clientUpdatedMs: Long, errorMessage: String)

  @Query(
    """
    SELECT syncErrorMessage FROM (
      SELECT syncErrorMessage FROM fuel_tanks WHERE workspaceScope = :scope AND syncState = 'ERROR' AND syncErrorMessage IS NOT NULL
      UNION ALL SELECT syncErrorMessage FROM fuel_sales WHERE workspaceScope = :scope AND syncState = 'ERROR' AND syncErrorMessage IS NOT NULL
      UNION ALL SELECT syncErrorMessage FROM fuel_deliveries WHERE workspaceScope = :scope AND syncState = 'ERROR' AND syncErrorMessage IS NOT NULL
      UNION ALL SELECT syncErrorMessage FROM stock_adjustments WHERE workspaceScope = :scope AND syncState = 'ERROR' AND syncErrorMessage IS NOT NULL
      UNION ALL SELECT syncErrorMessage FROM expenses WHERE workspaceScope = :scope AND syncState = 'ERROR' AND syncErrorMessage IS NOT NULL
      UNION ALL SELECT syncErrorMessage FROM employees WHERE workspaceScope = :scope AND syncState = 'ERROR' AND syncErrorMessage IS NOT NULL
      UNION ALL SELECT syncErrorMessage FROM daily_closings WHERE workspaceScope = :scope AND syncState = 'ERROR' AND syncErrorMessage IS NOT NULL
      UNION ALL SELECT syncErrorMessage FROM fuel_margin_configs WHERE workspaceScope = :scope AND syncState = 'ERROR' AND syncErrorMessage IS NOT NULL
      UNION ALL SELECT syncErrorMessage FROM other_incomes WHERE workspaceScope = :scope AND syncState = 'ERROR' AND syncErrorMessage IS NOT NULL
      UNION ALL SELECT syncErrorMessage FROM credit_records WHERE workspaceScope = :scope AND syncState = 'ERROR' AND syncErrorMessage IS NOT NULL
      UNION ALL SELECT syncErrorMessage FROM credit_payments WHERE workspaceScope = :scope AND syncState = 'ERROR' AND syncErrorMessage IS NOT NULL
    ) LIMIT 1
    """
  )
  suspend fun getFirstSyncErrorMessage(scope: String): String?

  @Transaction
  suspend fun softDeleteCreditRecordCascade(
    recordId: Long,
    deletedByUid: String,
    actorName: String,
  ) {
    val existing = getCreditRecordById(recordId) ?: return
    val now = System.currentTimeMillis()
    updateCreditRecord(
      existing.copy(
        isDeleted = true,
        syncState = SyncState.PENDING_DELETE,
        deletedAtMillis = now,
        deletedByUid = deletedByUid,
        clientUpdatedAtMillis = now,
        updatedByUid = deletedByUid,
        updatedByName = actorName,
        syncErrorMessage = null,
      )
    )
    getAllPaymentsIncludingDeletedForCreditSync(recordId).forEach { pay ->
      if (!pay.isDeleted) {
        updateCreditPayment(
          pay.copy(
            isDeleted = true,
            syncState = SyncState.PENDING_DELETE,
            deletedAtMillis = now,
            deletedByUid = deletedByUid,
            clientUpdatedAtMillis = now,
            updatedByUid = deletedByUid,
            updatedByName = actorName,
            syncErrorMessage = null,
          )
        )
      }
    }
  }

  // Key-preserving remote apply helpers (NEVER cascade-delete child credit_payments via REPLACE)
  @Transaction
  suspend fun applyRemoteTank(remote: FuelTankEntity) {
    val existing = getTankBySyncId(remote.workspaceScope, remote.syncId)
    if (
      existing != null &&
        (existing.syncState == SyncState.PENDING_UPLOAD || existing.syncState == SyncState.PENDING_DELETE) &&
        existing.clientUpdatedAtMillis > remote.clientUpdatedAtMillis
    ) {
      return
    }
    upsertTank(
      remote.copy(
        syncState = SyncState.SYNCED,
        syncErrorMessage = null,
      )
    )
    recalculateTankStock(remote.fuelType, remote.workspaceScope)
  }

  @Transaction
  suspend fun applyRemoteSale(remote: FuelSaleEntity) {
    val existing = getSaleBySyncId(remote.workspaceScope, remote.syncId)
    if (existing != null) {
      if (
        (existing.syncState == SyncState.PENDING_UPLOAD || existing.syncState == SyncState.PENDING_DELETE) &&
          existing.clientUpdatedAtMillis > remote.clientUpdatedAtMillis
      ) {
        return
      }
      updateSaleRow(
        remote.copy(
          id = existing.id,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    } else {
      insertSale(
        remote.copy(
          id = 0L,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    }
  }

  @Transaction
  suspend fun applyRemoteDelivery(remote: FuelDeliveryEntity) {
    val existing = getDeliveryBySyncId(remote.workspaceScope, remote.syncId)
    if (existing != null) {
      if (
        (existing.syncState == SyncState.PENDING_UPLOAD || existing.syncState == SyncState.PENDING_DELETE) &&
          existing.clientUpdatedAtMillis > remote.clientUpdatedAtMillis
      ) {
        return
      }
      updateDeliveryRow(
        remote.copy(
          id = existing.id,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    } else {
      insertDelivery(
        remote.copy(
          id = 0L,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    }
  }

  @Transaction
  suspend fun applyRemoteAdjustment(remote: StockAdjustmentEntity) {
    val existing = getAdjustmentBySyncId(remote.workspaceScope, remote.syncId)
    if (existing != null) {
      if (
        (existing.syncState == SyncState.PENDING_UPLOAD || existing.syncState == SyncState.PENDING_DELETE) &&
          existing.clientUpdatedAtMillis > remote.clientUpdatedAtMillis
      ) {
        return
      }
      updateAdjustmentRow(
        remote.copy(
          id = existing.id,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    } else {
      insertAdjustment(
        remote.copy(
          id = 0L,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    }
  }

  @Transaction
  suspend fun applyRemoteExpense(remote: ExpenseEntity) {
    val existing = getExpenseBySyncId(remote.workspaceScope, remote.syncId)
    if (existing != null) {
      if (
        (existing.syncState == SyncState.PENDING_UPLOAD || existing.syncState == SyncState.PENDING_DELETE) &&
          existing.clientUpdatedAtMillis > remote.clientUpdatedAtMillis
      ) {
        return
      }
      updateExpense(
        remote.copy(
          id = existing.id,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    } else {
      insertExpense(
        remote.copy(
          id = 0L,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    }
  }

  @Transaction
  suspend fun applyRemoteEmployee(remote: EmployeeEntity) {
    val existing = getEmployeeBySyncId(remote.workspaceScope, remote.syncId)
    if (existing != null) {
      if (
        (existing.syncState == SyncState.PENDING_UPLOAD || existing.syncState == SyncState.PENDING_DELETE) &&
          existing.clientUpdatedAtMillis > remote.clientUpdatedAtMillis
      ) {
        return
      }
      // Always preserve device-local photoPath; never overwrite or sync it from cloud
      updateEmployee(
        remote.copy(
          id = existing.id,
          photoPath = existing.photoPath,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    } else {
      insertEmployee(
        remote.copy(
          id = 0L,
          photoPath = "",
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    }
  }

  @Transaction
  suspend fun applyRemoteDailyClosing(remote: DailyClosingEntity) {
    val existing = getDailyClosingBySyncId(remote.workspaceScope, remote.syncId)
    if (
      existing != null &&
        (existing.syncState == SyncState.PENDING_UPLOAD || existing.syncState == SyncState.PENDING_DELETE) &&
        existing.clientUpdatedAtMillis > remote.clientUpdatedAtMillis
    ) {
      return
    }
    upsertDailyClosing(
      remote.copy(
        syncState = SyncState.SYNCED,
        syncErrorMessage = null,
      )
    )
  }

  @Transaction
  suspend fun applyRemoteMarginConfig(remote: FuelMarginEntity) {
    val existing =
      getMarginConfigBySyncId(remote.workspaceScope, remote.syncId)
        ?: getMarginConfigByDateKey(remote.effectiveDateKey, remote.workspaceScope)
    if (existing != null) {
      if (
        (existing.syncState == SyncState.PENDING_UPLOAD || existing.syncState == SyncState.PENDING_DELETE) &&
          existing.clientUpdatedAtMillis > remote.clientUpdatedAtMillis
      ) {
        return
      }
      updateMarginConfig(
        remote.copy(
          id = existing.id,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    } else {
      insertMarginConfig(
        remote.copy(
          id = 0L,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    }
  }

  @Transaction
  suspend fun applyRemoteOtherIncome(remote: OtherIncomeEntity) {
    val existing = getOtherIncomeBySyncId(remote.workspaceScope, remote.syncId)
    if (existing != null) {
      if (
        (existing.syncState == SyncState.PENDING_UPLOAD || existing.syncState == SyncState.PENDING_DELETE) &&
          existing.clientUpdatedAtMillis > remote.clientUpdatedAtMillis
      ) {
        return
      }
      updateOtherIncome(
        remote.copy(
          id = existing.id,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    } else {
      insertOtherIncome(
        remote.copy(
          id = 0L,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    }
  }

  @Transaction
  suspend fun applyRemoteCreditRecord(remote: CreditRecordEntity) {
    val existing = getCreditRecordBySyncId(remote.workspaceScope, remote.syncId)
    if (existing != null) {
      if (
        (existing.syncState == SyncState.PENDING_UPLOAD || existing.syncState == SyncState.PENDING_DELETE) &&
          existing.clientUpdatedAtMillis > remote.clientUpdatedAtMillis
      ) {
        return
      }
      // @Update preserves existing.id and never triggers ForeignKey.CASCADE on credit_payments!
      updateCreditRecord(
        remote.copy(
          id = existing.id,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
      if (remote.isDeleted) {
        val now = System.currentTimeMillis()
        getAllPaymentsIncludingDeletedForCreditSync(existing.id).forEach { pay ->
          if (!pay.isDeleted) {
            updateCreditPayment(
              pay.copy(
                isDeleted = true,
                syncState = SyncState.SYNCED,
                deletedAtMillis = remote.deletedAtMillis ?: now,
                deletedByUid = remote.deletedByUid,
                syncErrorMessage = null,
              )
            )
          }
        }
      }
    } else {
      insertCreditRecord(
        remote.copy(
          id = 0L,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    }
  }

  @Transaction
  suspend fun applyRemoteCreditPayment(remote: CreditPaymentEntity): Boolean {
    val parent = getCreditRecordBySyncId(remote.workspaceScope, remote.creditSyncId) ?: return false
    val existing = getCreditPaymentBySyncId(remote.workspaceScope, remote.syncId)
    if (existing != null) {
      if (
        (existing.syncState == SyncState.PENDING_UPLOAD || existing.syncState == SyncState.PENDING_DELETE) &&
          existing.clientUpdatedAtMillis > remote.clientUpdatedAtMillis
      ) {
        return true
      }
      updateCreditPayment(
        remote.copy(
          id = existing.id,
          creditRecordId = parent.id,
          creditSyncId = parent.syncId,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    } else {
      insertCreditPayment(
        remote.copy(
          id = 0L,
          creditRecordId = parent.id,
          creditSyncId = parent.syncId,
          syncState = SyncState.SYNCED,
          syncErrorMessage = null,
        )
      )
    }
    return true
  }

  // Unlinked LOCAL data detection & explicit migration into a newly linked pump
  @Query(
    """
    SELECT
      (SELECT COUNT(*) FROM fuel_sales WHERE workspaceScope = 'LOCAL' AND isDeleted = 0) +
      (SELECT COUNT(*) FROM fuel_deliveries WHERE workspaceScope = 'LOCAL' AND isDeleted = 0) +
      (SELECT COUNT(*) FROM stock_adjustments WHERE workspaceScope = 'LOCAL' AND isDeleted = 0) +
      (SELECT COUNT(*) FROM expenses WHERE workspaceScope = 'LOCAL' AND isDeleted = 0) +
      (SELECT COUNT(*) FROM employees WHERE workspaceScope = 'LOCAL' AND isDeleted = 0) +
      (SELECT COUNT(*) FROM daily_closings WHERE workspaceScope = 'LOCAL' AND isDeleted = 0) +
      (SELECT COUNT(*) FROM fuel_margin_configs WHERE workspaceScope = 'LOCAL' AND isDeleted = 0) +
      (SELECT COUNT(*) FROM other_incomes WHERE workspaceScope = 'LOCAL' AND isDeleted = 0) +
      (SELECT COUNT(*) FROM credit_records WHERE workspaceScope = 'LOCAL' AND isDeleted = 0)
    """
  )
  suspend fun countLocalTransactionsSync(): Int

  @Query(
    "SELECT COUNT(*) FROM fuel_tanks WHERE workspaceScope = 'LOCAL' AND isDeleted = 0 AND (openingStockLitres > 0.0 OR defaultPricePerLitre > 0.0)"
  )
  suspend fun countConfiguredLocalTanksSync(): Int

  @Transaction
  suspend fun countUnlinkedLocalRecordsSync(): Int {
    val txCount = countLocalTransactionsSync()
    val localCfg = getWorkspaceConfigSync(LOCAL_WORKSPACE_SCOPE)
    val localSettings = getSettingsSync()
    val localSetup = localCfg?.setupCompleted ?: localSettings?.setupCompleted ?: false
    val configuredTanks = countConfiguredLocalTanksSync()
    return txCount + if (localSetup && configuredTanks > 0) configuredTanks else 0
  }

  /**
   * Explicitly migrates active LOCAL records into [targetPumpScope] when the user confirms
   * "Import Local Data to Pump". Never overwrites existing pump records sharing a syncId or dateKey.
   */
  @Transaction
  suspend fun migrateLocalRecordsToPump(
    targetPumpScope: String,
    actorUid: String,
    actorName: String,
  ): Int {
    val now = System.currentTimeMillis()
    var migratedCount = 0

    // 1. Copy tank config only if target pump doesn't already have configured opening stock / prices
    getTanksSync(LOCAL_WORKSPACE_SCOPE).forEach { localTank ->
      val targetSyncId = tankDocSyncId(targetPumpScope, localTank.fuelType)
      val existingTarget = getTankBySyncId(targetPumpScope, targetSyncId)
      val targetUnconfigured =
        existingTarget == null ||
          (existingTarget.openingStockLitres == 0.0 && existingTarget.defaultPricePerLitre == 0.0)
      if (targetUnconfigured && (localTank.openingStockLitres > 0.0 || localTank.defaultPricePerLitre > 0.0)) {
        upsertTank(
          localTank.copy(
            workspaceScope = targetPumpScope,
            syncId = targetSyncId,
            syncState = SyncState.PENDING_UPLOAD,
            clientCreatedAtMillis = now,
            clientUpdatedAtMillis = now,
            lastUpdatedMillis = now,
            createdByUid = actorUid,
            createdByName = actorName,
            updatedByUid = actorUid,
            updatedByName = actorName,
            syncErrorMessage = null,
          )
        )
        migratedCount++
      }
    }

    getAllSalesSync(LOCAL_WORKSPACE_SCOPE).forEach { sale ->
      val migratedSyncId = "mig_${sale.syncId}"
      if (getSaleBySyncId(targetPumpScope, migratedSyncId) == null) {
        insertSale(
          sale.copy(
            id = 0L,
            workspaceScope = targetPumpScope,
            syncId = migratedSyncId,
            syncState = SyncState.PENDING_UPLOAD,
            clientUpdatedAtMillis = now,
            createdByUid = actorUid,
            createdByName = actorName,
            updatedByUid = actorUid,
            updatedByName = actorName,
            syncErrorMessage = null,
          )
        )
        migratedCount++
      }
    }

    getAllDeliveriesSync(LOCAL_WORKSPACE_SCOPE).forEach { delivery ->
      val migratedSyncId = "mig_${delivery.syncId}"
      if (getDeliveryBySyncId(targetPumpScope, migratedSyncId) == null) {
        insertDelivery(
          delivery.copy(
            id = 0L,
            workspaceScope = targetPumpScope,
            syncId = migratedSyncId,
            syncState = SyncState.PENDING_UPLOAD,
            clientUpdatedAtMillis = now,
            createdByUid = actorUid,
            createdByName = actorName,
            updatedByUid = actorUid,
            updatedByName = actorName,
            syncErrorMessage = null,
          )
        )
        migratedCount++
      }
    }

    getAllAdjustmentsSync(LOCAL_WORKSPACE_SCOPE).forEach { adj ->
      val migratedSyncId = "mig_${adj.syncId}"
      if (getAdjustmentBySyncId(targetPumpScope, migratedSyncId) == null) {
        insertAdjustment(
          adj.copy(
            id = 0L,
            workspaceScope = targetPumpScope,
            syncId = migratedSyncId,
            syncState = SyncState.PENDING_UPLOAD,
            clientUpdatedAtMillis = now,
            createdByUid = actorUid,
            createdByName = actorName,
            updatedByUid = actorUid,
            updatedByName = actorName,
            syncErrorMessage = null,
          )
        )
        migratedCount++
      }
    }

    getAllExpensesSync(LOCAL_WORKSPACE_SCOPE).forEach { exp ->
      val migratedSyncId = "mig_${exp.syncId}"
      if (getExpenseBySyncId(targetPumpScope, migratedSyncId) == null) {
        insertExpense(
          exp.copy(
            id = 0L,
            workspaceScope = targetPumpScope,
            syncId = migratedSyncId,
            syncState = SyncState.PENDING_UPLOAD,
            clientUpdatedAtMillis = now,
            createdByUid = actorUid,
            createdByName = actorName,
            updatedByUid = actorUid,
            updatedByName = actorName,
            syncErrorMessage = null,
          )
        )
        migratedCount++
      }
    }

    getAllEmployeesSync(LOCAL_WORKSPACE_SCOPE).forEach { emp ->
      val migratedSyncId = "mig_${emp.syncId}"
      if (getEmployeeBySyncId(targetPumpScope, migratedSyncId) == null) {
        insertEmployee(
          emp.copy(
            id = 0L,
            workspaceScope = targetPumpScope,
            syncId = migratedSyncId,
            syncState = SyncState.PENDING_UPLOAD,
            clientUpdatedAtMillis = now,
            createdByUid = actorUid,
            createdByName = actorName,
            updatedByUid = actorUid,
            updatedByName = actorName,
            syncErrorMessage = null,
          )
        )
        migratedCount++
      }
    }

    getAllDailyClosingsSync(LOCAL_WORKSPACE_SCOPE).forEach { closing ->
      val migratedSyncId = dailyClosingDocSyncId(targetPumpScope, closing.dateKey)
      if (getDailyClosingBySyncId(targetPumpScope, migratedSyncId) == null) {
        upsertDailyClosing(
          closing.copy(
            workspaceScope = targetPumpScope,
            syncId = migratedSyncId,
            syncState = SyncState.PENDING_UPLOAD,
            clientUpdatedAtMillis = now,
            createdByUid = actorUid,
            createdByName = actorName,
            updatedByUid = actorUid,
            updatedByName = actorName,
            syncErrorMessage = null,
          )
        )
        migratedCount++
      }
    }

    getAllMarginConfigsSync(LOCAL_WORKSPACE_SCOPE).forEach { margin ->
      val migratedSyncId = marginDocSyncId(targetPumpScope, margin.effectiveDateKey)
      if (getMarginConfigByDateKey(margin.effectiveDateKey, targetPumpScope) == null) {
        insertMarginConfig(
          margin.copy(
            id = 0L,
            workspaceScope = targetPumpScope,
            syncId = migratedSyncId,
            syncState = SyncState.PENDING_UPLOAD,
            clientUpdatedAtMillis = now,
            createdByUid = actorUid,
            createdByName = actorName,
            updatedByUid = actorUid,
            updatedByName = actorName,
            syncErrorMessage = null,
          )
        )
        migratedCount++
      }
    }

    getAllOtherIncomesSync(LOCAL_WORKSPACE_SCOPE).forEach { inc ->
      val migratedSyncId = "mig_${inc.syncId}"
      if (getOtherIncomeBySyncId(targetPumpScope, migratedSyncId) == null) {
        insertOtherIncome(
          inc.copy(
            id = 0L,
            workspaceScope = targetPumpScope,
            syncId = migratedSyncId,
            syncState = SyncState.PENDING_UPLOAD,
            clientUpdatedAtMillis = now,
            createdByUid = actorUid,
            createdByName = actorName,
            updatedByUid = actorUid,
            updatedByName = actorName,
            syncErrorMessage = null,
          )
        )
        migratedCount++
      }
    }

    val creditRecords = getAllCreditRecordsSync(LOCAL_WORKSPACE_SCOPE)
    val migratedParentMap = mutableMapOf<Long, Pair<Long, String>>()
    creditRecords.forEach { rec ->
      val migratedSyncId = "mig_${rec.syncId}"
      val existingTarget = getCreditRecordBySyncId(targetPumpScope, migratedSyncId)
      if (existingTarget == null) {
        val insertedId =
          insertCreditRecord(
            rec.copy(
              id = 0L,
              workspaceScope = targetPumpScope,
              syncId = migratedSyncId,
              syncState = SyncState.PENDING_UPLOAD,
              clientUpdatedAtMillis = now,
              createdByUid = actorUid,
              createdByName = actorName,
              updatedByUid = actorUid,
              updatedByName = actorName,
              syncErrorMessage = null,
            )
          )
        migratedParentMap[rec.id] = insertedId to migratedSyncId
        migratedCount++
      } else {
        migratedParentMap[rec.id] = existingTarget.id to existingTarget.syncId
      }
    }

    getAllCreditPaymentsSync(LOCAL_WORKSPACE_SCOPE).forEach { pay ->
      val targetParent = migratedParentMap[pay.creditRecordId] ?: return@forEach
      val migratedPaySyncId = "mig_${pay.syncId}"
      if (getCreditPaymentBySyncId(targetPumpScope, migratedPaySyncId) == null) {
        insertCreditPayment(
          pay.copy(
            id = 0L,
            creditRecordId = targetParent.first,
            creditSyncId = targetParent.second,
            workspaceScope = targetPumpScope,
            syncId = migratedPaySyncId,
            syncState = SyncState.PENDING_UPLOAD,
            clientUpdatedAtMillis = now,
            createdByUid = actorUid,
            createdByName = actorName,
            updatedByUid = actorUid,
            updatedByName = actorName,
            syncErrorMessage = null,
          )
        )
        migratedCount++
      }
    }

    recalculateAllTanks(targetPumpScope)

    val existingConfig =
      getWorkspaceConfigSync(targetPumpScope)
        ?: WorkspaceConfigEntity(workspaceScope = targetPumpScope)
    upsertWorkspaceConfig(
      existingConfig.copy(
        setupCompleted = true,
        localMigrationPromptDismissed = true,
        updatedAtMillis = now,
      )
    )
    return migratedCount
  }

  @Transaction
  suspend fun resetAllData(scope: String = LOCAL_WORKSPACE_SCOPE) {
    deleteAllSales(scope)
    deleteAllDeliveries(scope)
    deleteAllAdjustments(scope)
    deleteAllExpenses(scope)
    deleteAllEmployees(scope)
    deleteAllDailyClosings(scope)
    deleteAllMarginConfigs(scope)
    deleteAllOtherIncomes(scope)
    deleteAllCreditPayments(scope)
    deleteAllCreditRecords(scope)

    val now = System.currentTimeMillis()
    if (scope == LOCAL_WORKSPACE_SCOPE) {
      val existingSettings = getSettingsSync()
      upsertSettings(
        AppSettingsEntity(
          id = 1,
          stationName = "My Petrol Pump",
          currencySymbol = "₹",
          themeMode = existingSettings?.themeMode ?: ThemeMode.SYSTEM,
          setupCompleted = false,
        )
      )
      upsertWorkspaceConfig(
        WorkspaceConfigEntity(
          workspaceScope = LOCAL_WORKSPACE_SCOPE,
          stationName = "My Petrol Pump",
          setupCompleted = false,
          updatedAtMillis = now,
        )
      )
    } else {
      val existingConfig = getWorkspaceConfigSync(scope)
      upsertWorkspaceConfig(
        (existingConfig ?: WorkspaceConfigEntity(workspaceScope = scope)).copy(
          setupCompleted = false,
          updatedAtMillis = now,
        )
      )
    }

    getTanksSync(scope).forEach { tank ->
      upsertTank(
        tank.copy(
          openingStockLitres = 0.0,
          currentStockLitres = 0.0,
          lastUpdatedMillis = now,
        )
      )
    }
  }

  @Transaction
  suspend fun restoreBackup(
    settings: AppSettingsEntity,
    tanks: List<FuelTankEntity>,
    sales: List<FuelSaleEntity>,
    deliveries: List<FuelDeliveryEntity>,
    adjustments: List<StockAdjustmentEntity>,
    expenses: List<ExpenseEntity>,
    employees: List<EmployeeEntity>,
    closings: List<DailyClosingEntity>,
    marginConfigs: List<FuelMarginEntity> = emptyList(),
    otherIncomes: List<OtherIncomeEntity> = emptyList(),
    creditRecords: List<CreditRecordEntity> = emptyList(),
    creditPayments: List<CreditPaymentEntity> = emptyList(),
    legacyTankTypesWithoutOpeningStock: Set<FuelType> = emptySet(),
    scope: String = LOCAL_WORKSPACE_SCOPE,
    syncStateForRestored: SyncState =
      if (scope == LOCAL_WORKSPACE_SCOPE) SyncState.LOCAL_ONLY else SyncState.PENDING_UPLOAD,
  ) {
    deleteAllSales(scope)
    deleteAllDeliveries(scope)
    deleteAllAdjustments(scope)
    deleteAllExpenses(scope)
    deleteAllEmployees(scope)
    deleteAllDailyClosings(scope)
    deleteAllMarginConfigs(scope)
    deleteAllOtherIncomes(scope)
    deleteAllCreditPayments(scope)
    deleteAllCreditRecords(scope)

    val existingSettings = getSettingsSync()
    if (scope == LOCAL_WORKSPACE_SCOPE) {
      upsertSettings(settings.copy(id = 1))
    } else if (existingSettings == null) {
      upsertSettings(settings.copy(id = 1))
    }
    upsertWorkspaceConfig(
      (getWorkspaceConfigSync(scope) ?: WorkspaceConfigEntity(workspaceScope = scope)).copy(
        stationName = settings.stationName,
        setupCompleted = settings.setupCompleted,
        updatedAtMillis = System.currentTimeMillis(),
      )
    )

    upsertTanks(
      tanks.map { t ->
        t.copy(
          workspaceScope = scope,
          syncId = tankDocSyncId(scope, t.fuelType),
          syncState = syncStateForRestored,
          isDeleted = false,
        )
      }
    )
    ensureDefaultsInitialized(scope)

    if (sales.isNotEmpty()) {
      insertSales(
        sales.map {
          it.copy(
            id = 0L,
            workspaceScope = scope,
            syncId = newSyncId(),
            syncState = syncStateForRestored,
            isDeleted = false,
          )
        }
      )
    }
    if (deliveries.isNotEmpty()) {
      insertDeliveries(
        deliveries.map {
          it.copy(
            id = 0L,
            workspaceScope = scope,
            syncId = newSyncId(),
            syncState = syncStateForRestored,
            isDeleted = false,
          )
        }
      )
    }
    if (adjustments.isNotEmpty()) {
      insertAdjustments(
        adjustments.map {
          it.copy(
            id = 0L,
            workspaceScope = scope,
            syncId = newSyncId(),
            syncState = syncStateForRestored,
            isDeleted = false,
          )
        }
      )
    }
    if (expenses.isNotEmpty()) {
      insertExpenses(
        expenses.map {
          it.copy(
            id = 0L,
            workspaceScope = scope,
            syncId = newSyncId(),
            syncState = syncStateForRestored,
            isDeleted = false,
          )
        }
      )
    }
    if (employees.isNotEmpty()) {
      insertEmployees(
        employees.map {
          it.copy(
            id = 0L,
            workspaceScope = scope,
            syncId = newSyncId(),
            syncState = syncStateForRestored,
            isDeleted = false,
          )
        }
      )
    }
    if (closings.isNotEmpty()) {
      upsertDailyClosings(
        closings.map {
          it.copy(
            workspaceScope = scope,
            syncId = dailyClosingDocSyncId(scope, it.dateKey),
            syncState = syncStateForRestored,
            isDeleted = false,
          )
        }
      )
    }
    if (marginConfigs.isNotEmpty()) {
      insertMarginConfigs(
        marginConfigs.map {
          it.copy(
            id = 0L,
            workspaceScope = scope,
            syncId = marginDocSyncId(scope, it.effectiveDateKey),
            syncState = syncStateForRestored,
            isDeleted = false,
          )
        }
      )
    }
    if (otherIncomes.isNotEmpty()) {
      insertOtherIncomes(
        otherIncomes.map {
          it.copy(
            id = 0L,
            workspaceScope = scope,
            syncId = newSyncId(),
            syncState = syncStateForRestored,
            isDeleted = false,
          )
        }
      )
    }
    if (creditRecords.isNotEmpty()) {
      val oldIdToNewPair = mutableMapOf<Long, Pair<Long, String>>()
      creditRecords.forEach { rec ->
        val recordSyncId = newSyncId()
        val insertedId =
          insertCreditRecordWithBillId(
            rec.copy(
              id = 0L,
              workspaceScope = scope,
              syncId = recordSyncId,
              syncState = syncStateForRestored,
              isDeleted = false,
            )
          )
        oldIdToNewPair[rec.id] = insertedId to recordSyncId
      }
      val remappedPayments =
        creditPayments.mapNotNull { payment ->
          val parent = oldIdToNewPair[payment.creditRecordId] ?: return@mapNotNull null
          payment.copy(
            id = 0L,
            creditRecordId = parent.first,
            creditSyncId = parent.second,
            workspaceScope = scope,
            syncId = newSyncId(),
            syncState = syncStateForRestored,
            isDeleted = false,
          )
        }
      if (remappedPayments.isNotEmpty()) {
        insertCreditPayments(remappedPayments)
      }
    }

    FuelType.entries.forEach { fuelType ->
      val tank = getTankSync(fuelType, scope) ?: return@forEach
      val totalReceived = getTotalReceivedLitresSync(fuelType, scope)
      val totalSold = getTotalSoldLitresSync(fuelType, scope)
      val totalAdjusted = getTotalAdjustmentDeltaSync(fuelType, scope)
      val effectiveOpening =
        if (fuelType in legacyTankTypesWithoutOpeningStock) {
          (tank.currentStockLitres - totalReceived + totalSold - totalAdjusted).coerceAtLeast(0.0)
        } else {
          tank.openingStockLitres
        }
      upsertTank(
        tank.copy(
          openingStockLitres = effectiveOpening,
          currentStockLitres = effectiveOpening + totalReceived - totalSold + totalAdjusted,
          lastUpdatedMillis = System.currentTimeMillis(),
        )
      )
    }
  }

  // Phase 6: Storage diagnostics & 6-month (180-day) retention queries

  @Query(
    """
    SELECT
      (SELECT COUNT(*) FROM fuel_sales WHERE workspaceScope = :scope AND isDeleted = 0) +
      (SELECT COUNT(*) FROM fuel_deliveries WHERE workspaceScope = :scope AND isDeleted = 0) +
      (SELECT COUNT(*) FROM stock_adjustments WHERE workspaceScope = :scope AND isDeleted = 0) +
      (SELECT COUNT(*) FROM expenses WHERE workspaceScope = :scope AND isDeleted = 0) +
      (SELECT COUNT(*) FROM employees WHERE workspaceScope = :scope AND isDeleted = 0) +
      (SELECT COUNT(*) FROM daily_closings WHERE workspaceScope = :scope AND isDeleted = 0) +
      (SELECT COUNT(*) FROM fuel_margin_configs WHERE workspaceScope = :scope AND isDeleted = 0) +
      (SELECT COUNT(*) FROM other_incomes WHERE workspaceScope = :scope AND isDeleted = 0) +
      (SELECT COUNT(*) FROM credit_records WHERE workspaceScope = :scope AND isDeleted = 0) +
      (SELECT COUNT(*) FROM credit_payments WHERE workspaceScope = :scope AND isDeleted = 0)
    """
  )
  suspend fun countActiveRecordsInScope(scope: String): Int

  @Query(
    """
    SELECT
      (SELECT COUNT(*) FROM fuel_tanks WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM fuel_sales WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM fuel_deliveries WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM stock_adjustments WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM expenses WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM employees WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM daily_closings WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM fuel_margin_configs WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM other_incomes WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM credit_records WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM credit_payments WHERE workspaceScope = :scope AND syncState IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR'))
    """
  )
  suspend fun countPendingAndErrorSyncInScope(scope: String): Int

  @Query(
    """
    SELECT
      (SELECT COUNT(*) FROM fuel_sales WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM fuel_deliveries WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM stock_adjustments WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM expenses WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM employees WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM daily_closings WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM fuel_margin_configs WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM other_incomes WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM credit_records WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR')) +
      (SELECT COUNT(*) FROM credit_payments WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR'))
    """
  )
  suspend fun countSyncedTombstonesInScope(scope: String): Int

  @Query("SELECT COUNT(*) FROM fuel_sales WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun countExpiredSalesTombstones(scope: String, cutoffMillis: Long): Int

  @Query("SELECT COUNT(*) FROM fuel_deliveries WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun countExpiredDeliveriesTombstones(scope: String, cutoffMillis: Long): Int

  @Query("SELECT COUNT(*) FROM stock_adjustments WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun countExpiredAdjustmentsTombstones(scope: String, cutoffMillis: Long): Int

  @Query("SELECT COUNT(*) FROM expenses WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun countExpiredExpensesTombstones(scope: String, cutoffMillis: Long): Int

  @Query("SELECT COUNT(*) FROM employees WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun countExpiredEmployeesTombstones(scope: String, cutoffMillis: Long): Int

  @Query("SELECT COUNT(*) FROM daily_closings WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun countExpiredDailyClosingsTombstones(scope: String, cutoffMillis: Long): Int

  @Query("SELECT COUNT(*) FROM fuel_margin_configs WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun countExpiredMarginConfigsTombstones(scope: String, cutoffMillis: Long): Int

  @Query("SELECT COUNT(*) FROM other_incomes WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun countExpiredOtherIncomesTombstones(scope: String, cutoffMillis: Long): Int

  @Query("SELECT COUNT(*) FROM credit_records WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun countExpiredCreditRecordsTombstones(scope: String, cutoffMillis: Long): Int

  @Query("SELECT COUNT(*) FROM credit_payments WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun countExpiredCreditPaymentsTombstones(scope: String, cutoffMillis: Long): Int

  @Query("DELETE FROM fuel_sales WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun purgeExpiredSalesTombstones(scope: String, cutoffMillis: Long): Int

  @Query("DELETE FROM fuel_deliveries WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun purgeExpiredDeliveriesTombstones(scope: String, cutoffMillis: Long): Int

  @Query("DELETE FROM stock_adjustments WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun purgeExpiredAdjustmentsTombstones(scope: String, cutoffMillis: Long): Int

  @Query("DELETE FROM expenses WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun purgeExpiredExpensesTombstones(scope: String, cutoffMillis: Long): Int

  @Query("DELETE FROM employees WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun purgeExpiredEmployeesTombstones(scope: String, cutoffMillis: Long): Int

  @Query("DELETE FROM daily_closings WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun purgeExpiredDailyClosingsTombstones(scope: String, cutoffMillis: Long): Int

  @Query("DELETE FROM fuel_margin_configs WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun purgeExpiredMarginConfigsTombstones(scope: String, cutoffMillis: Long): Int

  @Query("DELETE FROM other_incomes WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun purgeExpiredOtherIncomesTombstones(scope: String, cutoffMillis: Long): Int

  @Query("DELETE FROM credit_payments WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun purgeExpiredCreditPaymentsTombstones(scope: String, cutoffMillis: Long): Int

  @Query("DELETE FROM credit_records WHERE workspaceScope = :scope AND isDeleted = 1 AND syncState NOT IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'ERROR') AND deletedAtMillis IS NOT NULL AND deletedAtMillis > 0 AND deletedAtMillis < :cutoffMillis")
  suspend fun purgeExpiredCreditRecordsTombstones(scope: String, cutoffMillis: Long): Int

  @Transaction
  suspend fun countExpiredTombstonesInScope(
    scope: String,
    cutoffMillis: Long,
  ): TombstonePurgeCounts =
    TombstonePurgeCounts(
      salesDeleted = countExpiredSalesTombstones(scope, cutoffMillis),
      deliveriesDeleted = countExpiredDeliveriesTombstones(scope, cutoffMillis),
      adjustmentsDeleted = countExpiredAdjustmentsTombstones(scope, cutoffMillis),
      expensesDeleted = countExpiredExpensesTombstones(scope, cutoffMillis),
      employeesDeleted = countExpiredEmployeesTombstones(scope, cutoffMillis),
      dailyClosingsDeleted = countExpiredDailyClosingsTombstones(scope, cutoffMillis),
      marginConfigsDeleted = countExpiredMarginConfigsTombstones(scope, cutoffMillis),
      otherIncomesDeleted = countExpiredOtherIncomesTombstones(scope, cutoffMillis),
      creditRecordsDeleted = countExpiredCreditRecordsTombstones(scope, cutoffMillis),
      creditPaymentsDeleted = countExpiredCreditPaymentsTombstones(scope, cutoffMillis),
    )

  @Transaction
  suspend fun purgeExpiredTombstonesInScope(
    scope: String,
    cutoffMillis: Long,
  ): TombstonePurgeCounts {
    val payments = purgeExpiredCreditPaymentsTombstones(scope, cutoffMillis)
    val credits = purgeExpiredCreditRecordsTombstones(scope, cutoffMillis)
    return TombstonePurgeCounts(
      salesDeleted = purgeExpiredSalesTombstones(scope, cutoffMillis),
      deliveriesDeleted = purgeExpiredDeliveriesTombstones(scope, cutoffMillis),
      adjustmentsDeleted = purgeExpiredAdjustmentsTombstones(scope, cutoffMillis),
      expensesDeleted = purgeExpiredExpensesTombstones(scope, cutoffMillis),
      employeesDeleted = purgeExpiredEmployeesTombstones(scope, cutoffMillis),
      dailyClosingsDeleted = purgeExpiredDailyClosingsTombstones(scope, cutoffMillis),
      marginConfigsDeleted = purgeExpiredMarginConfigsTombstones(scope, cutoffMillis),
      otherIncomesDeleted = purgeExpiredOtherIncomesTombstones(scope, cutoffMillis),
      creditRecordsDeleted = credits,
      creditPaymentsDeleted = payments,
    )
  }
}
