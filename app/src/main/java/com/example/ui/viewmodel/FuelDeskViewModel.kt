package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.CleanupPreview
import com.example.data.local.DataRetentionManager
import com.example.data.local.FuelDeskDao
import com.example.data.model.AppSettingsEntity
import com.example.data.model.CreditDashboardSummary
import com.example.data.model.CreditPaymentEntity
import com.example.data.model.CreditRecordEntity
import com.example.data.model.DailyClosingEntity
import com.example.data.model.DailyClosingSummary
import com.example.data.model.DashboardSummary
import com.example.data.model.EmployeeEntity
import com.example.data.model.EmployeeStatus
import com.example.data.model.ExpenseEntity
import com.example.data.model.FuelDeliveryEntity
import com.example.data.model.FuelMarginEntity
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelType
import com.example.data.model.LOCAL_WORKSPACE_SCOPE
import com.example.data.model.OtherIncomeEntity
import com.example.data.model.PaymentMethod
import com.example.data.model.ProfitCalculatorSummary
import com.example.data.model.ProfitPeriodFilter
import com.example.data.model.PumpReportData
import com.example.data.model.ReportPeriod
import com.example.data.model.StockAdjustmentEntity
import com.example.data.model.TankSummary
import com.example.data.model.ThemeMode
import com.example.data.remote.FirebaseUsageSnapshot
import com.example.data.remote.FirebaseUsageTracker
import com.example.data.remote.PumpSyncCoordinator
import com.example.data.remote.SyncStatusUiState
import com.example.data.repository.FuelDeskRepository
import com.example.util.DateTimeUtils
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ReportFilterState(
  val period: ReportPeriod = ReportPeriod.DAILY,
  val startMillis: Long = DateTimeUtils.startOfDayMillis(System.currentTimeMillis()),
  val endMillis: Long = DateTimeUtils.endOfDayMillis(System.currentTimeMillis()),
)

data class ProfitFilterState(
  val filter: ProfitPeriodFilter = ProfitPeriodFilter.TODAY,
  val startMillis: Long = DateTimeUtils.startOfDayMillis(System.currentTimeMillis()),
  val endMillis: Long = DateTimeUtils.endOfDayMillis(System.currentTimeMillis()),
)

@OptIn(ExperimentalCoroutinesApi::class)
class FuelDeskViewModel(
  private val repository: FuelDeskRepository,
  private val syncCoordinator: PumpSyncCoordinator? = null,
  private val usageTracker: FirebaseUsageTracker? = null,
  private val dataRetentionManager: DataRetentionManager? = null,
  private val dao: FuelDeskDao? = null,
) : ViewModel() {

  init {
    viewModelScope.launch {
      try {
        repository.initializeDefaults()
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiMessages.tryEmit("Startup warning: ${t.message ?: "Using local defaults"}")
      }
    }
  }

  private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val uiMessages: SharedFlow<String> = _uiMessages.asSharedFlow()

  val syncStatus: StateFlow<SyncStatusUiState> =
    syncCoordinator?.syncStatus ?: MutableStateFlow(SyncStatusUiState()).asStateFlow()

  val usageSummary: StateFlow<FirebaseUsageSnapshot> =
    usageTracker?.snapshot ?: MutableStateFlow(FirebaseUsageSnapshot()).asStateFlow()

  private val _cleanupPreview = MutableStateFlow<CleanupPreview?>(null)
  val cleanupPreview: StateFlow<CleanupPreview?> = _cleanupPreview.asStateFlow()

  private val _isRunningCleanup = MutableStateFlow(false)
  val isRunningCleanup: StateFlow<Boolean> = _isRunningCleanup.asStateFlow()

  fun retrySyncNow() {
    syncCoordinator?.retrySyncNow()
  }

  fun refreshDiagnostics() {
    val tracker = usageTracker ?: return
    val localDao = dao ?: return
    val activeScope = syncCoordinator?.activeWorkspaceScope?.value ?: LOCAL_WORKSPACE_SCOPE
    viewModelScope.launch {
      runCatching { tracker.refreshStorageDiagnostics(dao = localDao, activeScope = activeScope) }
    }
  }

  fun resetUsageCounters() {
    usageTracker?.resetSessionCounters()
    refreshDiagnostics()
    _uiMessages.tryEmit("Session Firebase telemetry counters reset")
  }

  fun loadCleanupPreview(isOwner: Boolean, isOnline: Boolean) {
    val manager = dataRetentionManager ?: return
    val activeScope = syncCoordinator?.activeWorkspaceScope?.value ?: LOCAL_WORKSPACE_SCOPE
    viewModelScope.launch {
      runGuardedAction("Could not calculate 6-month cleanup summary") {
        _cleanupPreview.value =
          manager.previewCleanup(
            activeScope = activeScope,
            isOwner = isOwner,
            isOnline = isOnline,
          )
      }
    }
  }

  fun dismissCleanupPreview() {
    _cleanupPreview.value = null
  }

  fun executeConfirmedCleanup(
    ownerUid: String,
    isOwner: Boolean,
    isOnline: Boolean,
    includeCloudPurge: Boolean,
  ) {
    val manager = dataRetentionManager ?: return
    if (_isRunningCleanup.value) return
    val activeScope = syncCoordinator?.activeWorkspaceScope?.value ?: LOCAL_WORKSPACE_SCOPE
    viewModelScope.launch {
      _isRunningCleanup.value = true
      try {
        val result =
          manager.executeConfirmedCleanup(
            activeScope = activeScope,
            ownerUid = ownerUid,
            isOwner = isOwner,
            isOnline = isOnline,
            includeCloudPurge = includeCloudPurge,
          )
        _cleanupPreview.value = null
        refreshDiagnostics()
        val freedLabel =
          if (result.estimatedBytesFreed >= 1024L) {
            String.format(Locale.US, "%.1f KB", result.estimatedBytesFreed / 1024.0)
          } else {
            "${result.estimatedBytesFreed} B"
          }
        val baseMsg =
          if (result.totalItemsCleaned > 0) {
            "Cleaned ${result.totalItemsCleaned} expired items (~$freedLabel freed). Active records preserved."
          } else {
            "No >6-month expired temporary records found. Active business records untouched."
          }
        val fullMsg =
          if (!result.cloudCleanupError.isNullOrBlank()) {
            "$baseMsg Cloud note: ${result.cloudCleanupError}"
          } else {
            baseMsg
          }
        _uiMessages.tryEmit(fullMsg)
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiMessages.tryEmit(t.message ?: "6-month cleanup could not be completed")
      } finally {
        _isRunningCleanup.value = false
      }
    }
  }

  fun importLocalRecordsToPump() {
    val coordinator = syncCoordinator ?: return
    viewModelScope.launch {
      runCatching { coordinator.importLocalRecordsToPump().getOrThrow() }
        .onSuccess { count ->
          _uiMessages.tryEmit(
            if (count > 0) "Imported $count local record(s) into pump workspace & queued sync"
            else "No unlinked local records found to import"
          )
        }
        .onFailure {
          _uiMessages.tryEmit(it.message ?: "Failed to import local records")
        }
    }
  }

  fun keepLocalRecordsSeparate() {
    syncCoordinator?.keepLocalRecordsSeparate()
    _uiMessages.tryEmit("Local offline records kept separate on this device")
  }

  private suspend inline fun runGuardedAction(
    fallbackError: String = "Action could not be completed",
    crossinline block: suspend () -> Unit,
  ) {
    try {
      block()
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      _uiMessages.tryEmit(t.message ?: fallbackError)
    }
  }

  val settings: StateFlow<AppSettingsEntity> =
    repository.settingsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = AppSettingsEntity(),
    )

  val dashboardSummary: StateFlow<DashboardSummary?> =
    repository.dashboardSummaryFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = null,
    )

  val tankSummaries: StateFlow<Map<FuelType, TankSummary>> =
    repository.tankSummariesFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyMap(),
    )

  val sales: StateFlow<List<FuelSaleEntity>> =
    repository.salesFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val deliveries: StateFlow<List<FuelDeliveryEntity>> =
    repository.deliveriesFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val stockAdjustments: StateFlow<List<StockAdjustmentEntity>> =
    repository.adjustmentsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val expenses: StateFlow<List<ExpenseEntity>> =
    repository.expensesFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val employees: StateFlow<List<EmployeeEntity>> =
    repository.employeesFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val dailyClosingsHistory: StateFlow<List<DailyClosingEntity>> =
    repository.dailyClosingsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val creditDashboardSummary: StateFlow<CreditDashboardSummary> =
    repository.creditDashboardSummaryFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = CreditDashboardSummary(),
    )

  private val _selectedClosingDateMillis =
    MutableStateFlow(DateTimeUtils.startOfDayMillis(System.currentTimeMillis()))
  val selectedClosingDateMillis: StateFlow<Long> = _selectedClosingDateMillis.asStateFlow()

  val dailyClosingSummary: StateFlow<DailyClosingSummary?> =
    _selectedClosingDateMillis
      .flatMapLatest { dateMillis -> repository.observeDailyClosing(dateMillis) }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null,
      )

  private val _reportFilter = MutableStateFlow(ReportFilterState())
  val reportFilter: StateFlow<ReportFilterState> = _reportFilter.asStateFlow()

  val reportData: StateFlow<PumpReportData?> =
    _reportFilter
      .flatMapLatest { filter ->
        repository.observeReport(filter.period, filter.startMillis, filter.endMillis)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null,
      )

  fun selectClosingDate(dateMillis: Long) {
    _selectedClosingDateMillis.value = DateTimeUtils.startOfDayMillis(dateMillis)
  }

  fun shiftClosingDate(days: Int) {
    _selectedClosingDateMillis.value =
      DateTimeUtils.startOfDayMillis(DateTimeUtils.addDays(_selectedClosingDateMillis.value, days))
  }

  fun selectReportPeriod(period: ReportPeriod) {
    val now = System.currentTimeMillis()
    val (start, end) =
      when (period) {
        ReportPeriod.DAILY ->
          DateTimeUtils.startOfDayMillis(now) to DateTimeUtils.endOfDayMillis(now)
        ReportPeriod.WEEKLY ->
          DateTimeUtils.startOfWeekMillis(now) to DateTimeUtils.endOfDayMillis(now)
        ReportPeriod.MONTHLY ->
          DateTimeUtils.startOfMonthMillis(now) to DateTimeUtils.endOfDayMillis(now)
        ReportPeriod.CUSTOM -> _reportFilter.value.startMillis to _reportFilter.value.endMillis
      }
    _reportFilter.value = ReportFilterState(period = period, startMillis = start, endMillis = end)
  }

  fun setCustomReportRange(startMillis: Long, endMillis: Long) {
    val start = DateTimeUtils.startOfDayMillis(minOf(startMillis, endMillis))
    val end = DateTimeUtils.endOfDayMillis(maxOf(startMillis, endMillis))
    _reportFilter.value =
      ReportFilterState(period = ReportPeriod.CUSTOM, startMillis = start, endMillis = end)
  }

  fun setDailyReportDate(dateMillis: Long) {
    _reportFilter.value =
      ReportFilterState(
        period = ReportPeriod.DAILY,
        startMillis = DateTimeUtils.startOfDayMillis(dateMillis),
        endMillis = DateTimeUtils.endOfDayMillis(dateMillis),
      )
  }

  // Fuel Earnings & Profit Calculator
  private val _profitFilter = MutableStateFlow(ProfitFilterState())
  val profitFilter: StateFlow<ProfitFilterState> = _profitFilter.asStateFlow()

  val profitSummary: StateFlow<ProfitCalculatorSummary?> =
    _profitFilter
      .flatMapLatest { state ->
        repository.observeProfitSummary(state.filter, state.startMillis, state.endMillis)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null,
      )

  fun selectProfitFilter(filter: ProfitPeriodFilter) {
    val now = System.currentTimeMillis()
    val (start, end) =
      when (filter) {
        ProfitPeriodFilter.TODAY ->
          DateTimeUtils.startOfDayMillis(now) to DateTimeUtils.endOfDayMillis(now)
        ProfitPeriodFilter.YESTERDAY -> {
          val yesterday = DateTimeUtils.addDays(now, -1)
          DateTimeUtils.startOfDayMillis(yesterday) to DateTimeUtils.endOfDayMillis(yesterday)
        }
        ProfitPeriodFilter.THIS_WEEK ->
          DateTimeUtils.startOfWeekMillis(now) to DateTimeUtils.endOfDayMillis(now)
        ProfitPeriodFilter.THIS_MONTH ->
          DateTimeUtils.startOfMonthMillis(now) to DateTimeUtils.endOfDayMillis(now)
        ProfitPeriodFilter.CUSTOM ->
          _profitFilter.value.startMillis to _profitFilter.value.endMillis
      }
    _profitFilter.value = ProfitFilterState(filter = filter, startMillis = start, endMillis = end)
  }

  fun setCustomProfitRange(startMillis: Long, endMillis: Long) {
    val start = DateTimeUtils.startOfDayMillis(minOf(startMillis, endMillis))
    val end = DateTimeUtils.endOfDayMillis(maxOf(startMillis, endMillis))
    _profitFilter.value =
      ProfitFilterState(filter = ProfitPeriodFilter.CUSTOM, startMillis = start, endMillis = end)
  }

  fun saveMarginConfig(
    effectiveDateMillis: Long,
    petrolMarginPerLitre: Double,
    dieselMarginPerLitre: Double,
    note: String,
  ) {
    viewModelScope.launch {
      runGuardedAction {
        repository.saveMarginConfig(
          effectiveDateMillis = effectiveDateMillis,
          petrolMarginPerLitre = petrolMarginPerLitre,
          dieselMarginPerLitre = dieselMarginPerLitre,
          note = note,
        )
        val dateText = DateTimeUtils.formatDate(DateTimeUtils.startOfDayMillis(effectiveDateMillis))
        _uiMessages.tryEmit("Dealer margin saved (effective $dateText)")
      }
    }
  }

  fun deleteMarginConfig(config: FuelMarginEntity) {
    viewModelScope.launch {
      runGuardedAction {
        repository.deleteMarginConfig(config)
        _uiMessages.tryEmit("Margin entry removed")
      }
    }
  }

  fun saveOtherIncome(
    existingId: Long?,
    source: String,
    amount: Double,
    dateMillis: Long,
    note: String,
  ) {
    viewModelScope.launch {
      runGuardedAction {
        val entry =
          OtherIncomeEntity(
            id = existingId ?: 0L,
            source = source.trim(),
            amount = amount,
            dateMillis = dateMillis,
            note = note.trim(),
          )
        if (existingId == null || existingId == 0L) {
          repository.addOtherIncome(entry)
          _uiMessages.tryEmit("Other income added")
        } else {
          repository.updateOtherIncome(entry)
          _uiMessages.tryEmit("Other income updated")
        }
      }
    }
  }

  fun deleteOtherIncome(income: OtherIncomeEntity) {
    viewModelScope.launch {
      runGuardedAction {
        repository.deleteOtherIncome(income)
        _uiMessages.tryEmit("Other income removed")
      }
    }
  }

  // Sales Actions
  fun saveSale(
    existingId: Long?,
    fuelType: FuelType,
    litresSold: Double,
    totalAmount: Double,
    paymentMethod: PaymentMethod,
    timestampMillis: Long,
    note: String,
  ) {
    viewModelScope.launch {
      runGuardedAction {
        val sale =
          FuelSaleEntity(
            id = existingId ?: 0L,
            fuelType = fuelType,
            litresSold = litresSold,
            totalAmount = totalAmount,
            paymentMethod = paymentMethod,
            timestampMillis = timestampMillis,
            note = note.trim(),
          )
        if (existingId == null || existingId == 0L) {
          repository.recordSale(sale)
          _uiMessages.tryEmit("Sale recorded & ${fuelType.displayName} stock updated")
        } else {
          repository.updateSale(sale)
          _uiMessages.tryEmit("Sale updated & stock recalculated")
        }
      }
    }
  }

  fun deleteSale(sale: FuelSaleEntity) {
    viewModelScope.launch {
      runGuardedAction {
        repository.deleteSale(sale)
        _uiMessages.tryEmit("Sale deleted & stock restored")
      }
    }
  }

  // Delivery Actions
  fun saveDelivery(
    existingId: Long?,
    fuelType: FuelType,
    litresReceived: Double,
    purchaseAmount: Double,
    timestampMillis: Long,
    note: String,
  ) {
    viewModelScope.launch {
      runGuardedAction {
        val delivery =
          FuelDeliveryEntity(
            id = existingId ?: 0L,
            fuelType = fuelType,
            litresReceived = litresReceived,
            purchaseAmount = purchaseAmount,
            timestampMillis = timestampMillis,
            note = note.trim(),
          )
        if (existingId == null || existingId == 0L) {
          repository.recordDelivery(delivery)
          _uiMessages.tryEmit("Delivery saved & added to ${fuelType.displayName} tank")
        } else {
          repository.updateDelivery(delivery)
          _uiMessages.tryEmit("Delivery updated & tank stock adjusted")
        }
      }
    }
  }

  fun deleteDelivery(delivery: FuelDeliveryEntity) {
    viewModelScope.launch {
      runGuardedAction {
        repository.deleteDelivery(delivery)
        _uiMessages.tryEmit("Delivery removed & tank stock adjusted")
      }
    }
  }

  // Manual Stock Dip Update
  fun updateManualStock(fuelType: FuelType, newStockLitres: Double, reason: String) {
    viewModelScope.launch {
      runGuardedAction {
        repository.updateManualStock(fuelType, newStockLitres, reason.trim())
        _uiMessages.tryEmit("${fuelType.displayName} stock reading updated")
      }
    }
  }

  // Expense Actions
  fun saveExpense(
    existingId: Long?,
    category: String,
    amount: Double,
    paymentMethod: PaymentMethod,
    dateMillis: Long,
    description: String,
  ) {
    viewModelScope.launch {
      runGuardedAction {
        val expense =
          ExpenseEntity(
            id = existingId ?: 0L,
            category = category.trim(),
            amount = amount,
            paymentMethod = paymentMethod,
            dateMillis = dateMillis,
            description = description.trim(),
          )
        if (existingId == null || existingId == 0L) {
          repository.addExpense(expense)
          _uiMessages.tryEmit("Expense added")
        } else {
          repository.updateExpense(expense)
          _uiMessages.tryEmit("Expense updated")
        }
      }
    }
  }

  fun deleteExpense(expense: ExpenseEntity) {
    viewModelScope.launch {
      runGuardedAction {
        repository.deleteExpense(expense)
        _uiMessages.tryEmit("Expense deleted")
      }
    }
  }

  // Employee Actions
  fun saveEmployee(
    existingId: Long?,
    name: String,
    phone: String,
    role: String,
    salaryAmount: Double,
    salaryCycle: String,
    status: EmployeeStatus,
    photoPath: String = "",
    joinedDateMillis: Long? = null,
  ) {
    viewModelScope.launch {
      runGuardedAction {
        val employee =
          EmployeeEntity(
            id = existingId ?: 0L,
            name = name.trim(),
            phone = phone.trim(),
            role = role.trim(),
            salaryAmount = salaryAmount,
            salaryCycle = salaryCycle.trim().ifEmpty { "Monthly" },
            status = status,
            joinedDateMillis = joinedDateMillis ?: System.currentTimeMillis(),
            photoPath = photoPath,
          )
        if (existingId == null || existingId == 0L) {
          repository.addEmployee(employee)
          _uiMessages.tryEmit("Employee added")
        } else {
          repository.updateEmployee(employee)
          _uiMessages.tryEmit("Employee updated")
        }
      }
    }
  }

  fun deleteEmployee(employee: EmployeeEntity) {
    viewModelScope.launch {
      runGuardedAction {
        repository.deleteEmployee(employee)
        _uiMessages.tryEmit("Employee removed")
      }
    }
  }

  // Credit Management Actions
  fun saveCreditRecord(
    existingRecord: CreditRecordEntity?,
    personName: String,
    phoneNumber: String,
    creditAmount: Double,
    creditDateMillis: Long,
    description: String,
    customerKey: String = "",
    fuelType: String = "",
    quantityLitres: Double = 0.0,
    vehicleNumber: String = "",
    notes: String = "",
  ) {
    viewModelScope.launch {
      val cleanName = personName.trim()
      if (cleanName.isBlank()) {
        _uiMessages.tryEmit("Please enter the person's name")
        return@launch
      }
      if (!creditAmount.isFinite() || creditAmount <= 0.0) {
        _uiMessages.tryEmit("Please enter a valid credit amount")
        return@launch
      }
      runGuardedAction {
        val cleanVehicleOrDesc = vehicleNumber.trim().ifBlank { description.trim() }
        val cleanDesc = description.trim().ifBlank { cleanVehicleOrDesc }
        if (existingRecord == null) {
          repository.addCreditRecord(
            CreditRecordEntity(
              personName = cleanName,
              phoneNumber = phoneNumber.trim(),
              creditAmount = creditAmount,
              creditDateMillis = creditDateMillis,
              description = cleanDesc,
              customerKey = customerKey.trim(),
              fuelType = fuelType.trim().uppercase(),
              quantityLitres = if (quantityLitres.isFinite() && quantityLitres > 0.0) quantityLitres else 0.0,
              vehicleNumber = cleanVehicleOrDesc,
              notes = notes.trim(),
              createdAtMillis = System.currentTimeMillis(),
            )
          )
          _uiMessages.tryEmit("Credit record added for $cleanName")
        } else {
          repository.updateCreditRecord(
            existingRecord.copy(
              personName = cleanName,
              phoneNumber = phoneNumber.trim(),
              creditAmount = creditAmount,
              creditDateMillis = creditDateMillis,
              description = cleanDesc,
              customerKey = customerKey.trim().ifBlank { existingRecord.customerKey },
              fuelType = fuelType.trim().uppercase(),
              quantityLitres = if (quantityLitres.isFinite() && quantityLitres > 0.0) quantityLitres else 0.0,
              vehicleNumber = cleanVehicleOrDesc,
              notes = notes.trim(),
            )
          )
          _uiMessages.tryEmit("Credit record updated for $cleanName")
        }
      }
    }
  }

  fun deleteCreditRecord(record: CreditRecordEntity) {
    viewModelScope.launch {
      runGuardedAction {
        repository.deleteCreditRecord(record)
        _uiMessages.tryEmit("Credit record deleted")
      }
    }
  }

  fun recordCreditPayment(
    creditRecordId: Long,
    amountPaid: Double,
    paymentDateMillis: Long,
    note: String,
  ) {
    viewModelScope.launch {
      runCatching {
          repository.recordCreditPayment(
            creditRecordId = creditRecordId,
            amountPaid = amountPaid,
            paymentDateMillis = paymentDateMillis,
            note = note,
          )
        }
        .onSuccess {
          _uiMessages.tryEmit("Payment recorded & balance updated")
        }
        .onFailure {
          _uiMessages.tryEmit(it.message ?: "Failed to record payment")
        }
    }
  }

  fun deleteCreditPayment(payment: CreditPaymentEntity) {
    viewModelScope.launch {
      runGuardedAction {
        repository.deleteCreditPayment(payment)
        _uiMessages.tryEmit("Payment entry removed & balance updated")
      }
    }
  }

  // Daily Closing
  fun saveDailyClosing(summary: DailyClosingSummary, note: String) {
    viewModelScope.launch {
      runGuardedAction {
        repository.saveDailyClosing(summary, note.trim())
        _uiMessages.tryEmit("Daily closing saved for ${summary.dateKey}")
      }
    }
  }

  fun buildDailyClosingShareText(summary: DailyClosingSummary): String {
    return repository.buildDailyClosingShareText(summary, settings.value)
  }

  fun buildReportCsv(report: PumpReportData): String {
    return repository.buildReportCsv(report, settings.value)
  }

  fun buildReportShareText(report: PumpReportData): String {
    return repository.buildReportShareText(report, settings.value)
  }

  // Settings & First-Time Setup
  fun completeFirstTimeSetup(
    stationName: String,
    petrolOpeningStock: Double,
    dieselOpeningStock: Double,
    petrolCapacity: Double,
    dieselCapacity: Double,
    petrolLowLimit: Double,
    dieselLowLimit: Double,
  ) {
    viewModelScope.launch {
      runGuardedAction {
        repository.completeFirstTimeSetup(
          stationName = stationName,
          petrolOpeningStock = petrolOpeningStock,
          dieselOpeningStock = dieselOpeningStock,
          petrolCapacity = petrolCapacity,
          dieselCapacity = dieselCapacity,
          petrolLowLimit = petrolLowLimit,
          dieselLowLimit = dieselLowLimit,
        )
      }
    }
  }

  fun saveStationSettings(
    stationName: String,
    currencySymbol: String,
    themeMode: ThemeMode,
  ) {
    viewModelScope.launch {
      runGuardedAction {
        repository.saveStationSettings(
          stationName = stationName,
          currencySymbol = currencySymbol,
          themeMode = themeMode,
        )
        _uiMessages.tryEmit("Settings saved")
      }
    }
  }

  fun saveTankConfiguration(
    petrolOpeningStock: Double,
    dieselOpeningStock: Double,
    petrolCapacity: Double,
    dieselCapacity: Double,
    petrolLowLimit: Double,
    dieselLowLimit: Double,
    petrolPricePerLitre: Double,
    dieselPricePerLitre: Double,
  ) {
    viewModelScope.launch {
      runGuardedAction {
        repository.saveTankConfiguration(
          petrolOpeningStock = petrolOpeningStock,
          dieselOpeningStock = dieselOpeningStock,
          petrolCapacity = petrolCapacity,
          dieselCapacity = dieselCapacity,
          petrolLowLimit = petrolLowLimit,
          dieselLowLimit = dieselLowLimit,
          petrolPricePerLitre = petrolPricePerLitre,
          dieselPricePerLitre = dieselPricePerLitre,
        )
        _uiMessages.tryEmit("Tank & stock configuration saved")
      }
    }
  }

  fun saveSettings(
    stationName: String,
    currencySymbol: String,
    themeMode: ThemeMode,
    petrolOpeningStock: Double,
    dieselOpeningStock: Double,
    petrolCapacity: Double,
    dieselCapacity: Double,
    petrolLowLimit: Double,
    dieselLowLimit: Double,
    petrolPricePerLitre: Double,
    dieselPricePerLitre: Double,
  ) {
    viewModelScope.launch {
      runGuardedAction {
        repository.saveSettings(
          stationName = stationName,
          currencySymbol = currencySymbol,
          themeMode = themeMode,
          petrolOpeningStock = petrolOpeningStock,
          dieselOpeningStock = dieselOpeningStock,
          petrolCapacity = petrolCapacity,
          dieselCapacity = dieselCapacity,
          petrolLowLimit = petrolLowLimit,
          dieselLowLimit = dieselLowLimit,
          petrolPricePerLitre = petrolPricePerLitre,
          dieselPricePerLitre = dieselPricePerLitre,
        )
        _uiMessages.tryEmit("Settings saved")
      }
    }
  }

  fun updateThemeMode(themeMode: ThemeMode) {
    viewModelScope.launch { repository.updateThemeMode(themeMode) }
  }

  suspend fun generateBackupJson(): String = repository.exportBackupJson()

  fun restoreBackupJson(jsonString: String) {
    viewModelScope.launch {
      runCatching { repository.restoreBackupJson(jsonString) }
        .onSuccess { _uiMessages.tryEmit("Local backup restored successfully") }
        .onFailure {
          _uiMessages.tryEmit("Restore failed: ${it.message ?: "Invalid backup file"}")
        }
    }
  }

  fun resetAllData() {
    viewModelScope.launch {
      runGuardedAction {
        repository.resetAllData()
        _uiMessages.tryEmit("All local records reset to zero")
      }
    }
  }

  fun showMessage(message: String) {
    _uiMessages.tryEmit(message)
  }

  class Factory(
    private val repository: FuelDeskRepository,
    private val syncCoordinator: PumpSyncCoordinator? = null,
    private val usageTracker: FirebaseUsageTracker? = null,
    private val dataRetentionManager: DataRetentionManager? = null,
    private val dao: FuelDeskDao? = null,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return FuelDeskViewModel(
        repository = repository,
        syncCoordinator = syncCoordinator,
        usageTracker = usageTracker,
        dataRetentionManager = dataRetentionManager,
        dao = dao,
      ) as T
    }
  }
}
