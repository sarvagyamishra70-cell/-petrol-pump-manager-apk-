package com.example.data.repository

import com.example.data.local.FuelDeskDao
import com.example.data.model.AppSettingsEntity
import com.example.data.model.CategoryExpenseTotal
import com.example.data.model.CreditDashboardSummary
import com.example.data.model.CreditPaymentEntity
import com.example.data.model.CreditPaymentHistoryItem
import com.example.data.model.CreditRecordEntity
import com.example.data.model.CreditRecordWithHistory
import com.example.data.model.CreditStatus
import com.example.data.model.DailyClosingEntity
import com.example.data.model.DailyClosingSummary
import com.example.data.model.DailyProfitRow
import com.example.data.model.DashboardSummary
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
import com.example.data.model.PersonCreditSummary
import com.example.data.model.ProfitCalculatorSummary
import com.example.data.model.ProfitPeriodFilter
import com.example.data.model.PumpReportData
import com.example.data.model.ReportPeriod
import com.example.data.model.StockAdjustmentEntity
import com.example.data.model.SyncState
import com.example.data.model.resolveCreditCustomerKey
import com.example.data.model.TankSummary
import com.example.data.model.ThemeMode
import com.example.data.model.WorkspaceConfigEntity
import com.example.data.model.dailyClosingDocSyncId
import com.example.data.model.marginDocSyncId
import com.example.data.model.newSyncId
import com.example.data.remote.RemoteStockSummaryDoc
import com.example.util.BackupJsonSerializer
import com.example.util.BackupPayload
import com.example.util.DateTimeUtils
import com.example.util.FormatUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalCoroutinesApi::class)
class FuelDeskRepository(
  private val dao: FuelDeskDao,
  private val activeScopeFlow: StateFlow<String> = MutableStateFlow(LOCAL_WORKSPACE_SCOPE),
  private val activeActorProvider: () -> Pair<String, String> = { "" to "" },
  private val permissionsProvider: () -> MemberPermissions = { MemberPermissions.allEnabled() },
  private val remoteStockSummariesFlow: StateFlow<Map<FuelType, RemoteStockSummaryDoc>> =
    MutableStateFlow(emptyMap()),
  private val onLocalMutation: () -> Unit = {},
) {

  private fun currentScope(): String = activeScopeFlow.value.ifBlank { LOCAL_WORKSPACE_SCOPE }

  private fun isCloudWorkspace(): Boolean = currentScope() != LOCAL_WORKSPACE_SCOPE

  private fun mutationSyncState(): SyncState =
    if (isCloudWorkspace()) SyncState.PENDING_UPLOAD else SyncState.LOCAL_ONLY

  private fun currentActor(): Pair<String, String> {
    val (uid, name) = activeActorProvider()
    return uid to name.ifBlank { if (uid.isNotBlank()) "Pump Member" else "" }
  }

  private fun requirePermission(allowed: (MemberPermissions) -> Boolean, message: String) {
    if (isCloudWorkspace() && !allowed(permissionsProvider())) {
      throw SecurityException(message)
    }
  }

  private val workspaceConfigFlow: Flow<WorkspaceConfigEntity?> =
    activeScopeFlow.flatMapLatest { scope -> dao.observeWorkspaceConfig(scope) }

  val settingsFlow: Flow<AppSettingsEntity> =
    combine(dao.observeSettings(), activeScopeFlow, workspaceConfigFlow) {
      appSettings,
      scope,
      workspaceConfig ->
      val base = (appSettings ?: AppSettingsEntity(stationName = "My Petrol Pump")).copy(
        currencySymbol = "₹"
      )
      if (scope == LOCAL_WORKSPACE_SCOPE) {
        base.copy(
          stationName = workspaceConfig?.stationName?.ifBlank { base.stationName } ?: base.stationName,
          setupCompleted = workspaceConfig?.setupCompleted ?: base.setupCompleted,
        )
      } else {
        base.copy(
          stationName = workspaceConfig?.stationName?.ifBlank { base.stationName } ?: base.stationName,
          setupCompleted = workspaceConfig?.setupCompleted ?: false,
        )
      }
    }

  val tanksFlow: Flow<List<FuelTankEntity>> =
    activeScopeFlow.flatMapLatest { scope -> dao.observeTanks(scope) }
  val salesFlow: Flow<List<FuelSaleEntity>> =
    activeScopeFlow.flatMapLatest { scope -> dao.observeAllSales(scope) }
  val deliveriesFlow: Flow<List<FuelDeliveryEntity>> =
    activeScopeFlow.flatMapLatest { scope -> dao.observeAllDeliveries(scope) }
  val adjustmentsFlow: Flow<List<StockAdjustmentEntity>> =
    activeScopeFlow.flatMapLatest { scope -> dao.observeStockAdjustments(scope) }
  val expensesFlow: Flow<List<ExpenseEntity>> =
    activeScopeFlow.flatMapLatest { scope -> dao.observeAllExpenses(scope) }
  val employeesFlow: Flow<List<EmployeeEntity>> =
    activeScopeFlow.flatMapLatest { scope -> dao.observeAllEmployees(scope) }
  val dailyClosingsFlow: Flow<List<DailyClosingEntity>> =
    activeScopeFlow.flatMapLatest { scope -> dao.observeDailyClosings(scope) }
  val marginConfigsFlow: Flow<List<FuelMarginEntity>> =
    activeScopeFlow.flatMapLatest { scope -> dao.observeMarginConfigs(scope) }
  val otherIncomesFlow: Flow<List<OtherIncomeEntity>> =
    activeScopeFlow.flatMapLatest { scope -> dao.observeOtherIncomes(scope) }
  val creditRecordsFlow: Flow<List<CreditRecordEntity>> =
    activeScopeFlow.flatMapLatest { scope -> dao.observeCreditRecords(scope) }
  val creditPaymentsFlow: Flow<List<CreditPaymentEntity>> =
    activeScopeFlow.flatMapLatest { scope -> dao.observeCreditPayments(scope) }

  val creditDashboardSummaryFlow: Flow<CreditDashboardSummary> =
    combine(creditRecordsFlow, creditPaymentsFlow) { records, payments ->
      val paymentsByCreditId = payments.groupBy { it.creditRecordId }
      val recordsById = records.associateBy { it.id }

      var totalCreditGiven = 0.0
      var totalPaymentsReceived = 0.0
      var totalRemainingPending = 0.0
      var pendingCount = 0
      var partiallyPaidCount = 0
      var paidCount = 0

      val combinedRecords =
        records.map { record ->
          val creditAmt = record.creditAmount.coerceFiniteNonNegative()
          val recordPayments = paymentsByCreditId[record.id].orEmpty()
          val rawPaid = recordPayments.sumOf { it.amountPaid.coerceFiniteNonNegative() }
          val effectivePaid = rawPaid.coerceAtMost(creditAmt)
          val remainingRaw = (creditAmt - rawPaid).coerceAtLeast(0.0)
          val remaining = if (remainingRaw <= 0.009) 0.0 else remainingRaw
          val status =
            when {
              remaining <= 0.009 -> CreditStatus.PAID
              effectivePaid > 0.009 -> CreditStatus.PARTIALLY_PAID
              else -> CreditStatus.PENDING
            }
          totalCreditGiven += creditAmt
          totalPaymentsReceived += effectivePaid
          totalRemainingPending += remaining
          when (status) {
            CreditStatus.PENDING -> pendingCount++
            CreditStatus.PARTIALLY_PAID -> partiallyPaidCount++
            CreditStatus.PAID -> paidCount++
          }
          CreditRecordWithHistory(
            record = record,
            payments = recordPayments,
            amountPaid = effectivePaid,
            remainingAmount = remaining,
            status = status,
          )
        }

      val allPaymentHistory =
        payments.mapNotNull { payment ->
          val parent = recordsById[payment.creditRecordId] ?: return@mapNotNull null
          CreditPaymentHistoryItem(
            payment = payment,
            personName = parent.personName,
            phoneNumber = parent.phoneNumber,
            originalCreditAmount = parent.creditAmount,
          )
        }

      val personSummaries =
        combinedRecords
          .groupBy { resolveCreditCustomerKey(it.record) }
          .mapValues { (key, bills) ->
            val personTotalCredit = bills.sumOf { it.record.creditAmount.coerceFiniteNonNegative() }
            val personTotalPaid = bills.sumOf { it.amountPaid.coerceFiniteNonNegative() }
            val personTotalRemaining = (personTotalCredit - personTotalPaid).let { if (it <= 0.009) 0.0 else it }
            val latestName = bills.firstOrNull { it.record.personName.isNotBlank() }?.record?.personName ?: "Customer"
            val latestPhone = bills.firstOrNull { it.record.phoneNumber.isNotBlank() }?.record?.phoneNumber ?: ""
            PersonCreditSummary(
              customerKey = key,
              personName = latestName,
              phoneNumber = latestPhone,
              totalCreditAmount = personTotalCredit,
              totalPaidAmount = personTotalPaid,
              totalRemainingAmount = personTotalRemaining,
              bills = bills,
            )
          }

      CreditDashboardSummary(
        totalCreditGiven = totalCreditGiven,
        totalPaymentsReceived = totalPaymentsReceived,
        totalRemainingPending = totalRemainingPending,
        totalRecordsCount = combinedRecords.size,
        pendingCount = pendingCount,
        partiallyPaidCount = partiallyPaidCount,
        paidCount = paidCount,
        records = combinedRecords,
        allPaymentHistory = allPaymentHistory,
        personSummaries = personSummaries,
      )
    }

  suspend fun initializeDefaults() {
    dao.ensureDefaultsInitialized(currentScope())
  }

  val tankSummariesFlow: Flow<Map<FuelType, TankSummary>> =
    combine(
      combine(tanksFlow, salesFlow, deliveriesFlow, adjustmentsFlow) { t, s, d, a ->
        listOf(t, s, d, a)
      },
      activeScopeFlow,
      remoteStockSummariesFlow,
    ) { lists, scope, remoteSummaries ->
      @Suppress("UNCHECKED_CAST")
      val tanks = lists[0] as List<FuelTankEntity>
      @Suppress("UNCHECKED_CAST")
      val sales = lists[1] as List<FuelSaleEntity>
      @Suppress("UNCHECKED_CAST")
      val deliveries = lists[2] as List<FuelDeliveryEntity>
      @Suppress("UNCHECKED_CAST")
      val adjustments = lists[3] as List<StockAdjustmentEntity>

      val now = System.currentTimeMillis()
      val dayStart = DateTimeUtils.startOfDayMillis(now)
      val dayEnd = DateTimeUtils.endOfDayMillis(now)
      val perms = if (scope == LOCAL_WORKSPACE_SCOPE) MemberPermissions.allEnabled() else permissionsProvider()
      val hasStockStream = scope == LOCAL_WORKSPACE_SCOPE || perms.canManageStock || perms.canViewReports
      val hasSalesStream =
        scope == LOCAL_WORKSPACE_SCOPE || perms.canRecordSales || perms.canViewReports || perms.canViewProfit

      FuelType.entries.associateWith { type ->
        val tank = tanks.find { it.fuelType == type } ?: defaultTank(type, scope)
        val base =
          buildTankSummaryForDay(
            tank = tank,
            dayStart = dayStart,
            dayEnd = dayEnd,
            sales = sales,
            deliveries = deliveries,
            adjustments = adjustments,
          )
        val remoteSummary = if (scope != LOCAL_WORKSPACE_SCOPE) remoteSummaries[type] else null
        if (remoteSummary != null && (!hasStockStream || !hasSalesStream)) {
          val effOpening =
            if (tank.openingStockLitres > 0.0 || remoteSummary.openingStockLitres == 0.0) {
              tank.openingStockLitres
            } else {
              remoteSummary.openingStockLitres
            }
          val effReceived =
            if (hasStockStream) base.totalReceivedLitres else remoteSummary.totalReceivedLitres
          val effAdjusted =
            if (hasStockStream) base.totalAdjustedLitres else remoteSummary.totalAdjustedLitres
          val effSold =
            if (hasSalesStream) base.totalSoldLitres else remoteSummary.totalSoldLitres
          val effCurrent = effOpening + effReceived - effSold + effAdjusted
          base.copy(
            baseOpeningStockLitres = effOpening,
            currentStockLitres = effCurrent,
            totalReceivedLitres = effReceived,
            totalSoldLitres = effSold,
            totalAdjustedLitres = effAdjusted,
          )
        } else {
          base
        }
      }
    }

  val dashboardSummaryFlow: Flow<DashboardSummary> =
    combine(settingsFlow, tankSummariesFlow, salesFlow, expensesFlow) {
      settings,
      tankMap,
      sales,
      expenses ->
      val now = System.currentTimeMillis()
      val dayStart = DateTimeUtils.startOfDayMillis(now)
      val dayEnd = DateTimeUtils.endOfDayMillis(now)

      var petrolAmount = 0.0
      var petrolLitres = 0.0
      var dieselAmount = 0.0
      var dieselLitres = 0.0
      var totalAmount = 0.0
      var totalLitres = 0.0
      var cashSales = 0.0
      var upiSales = 0.0
      var cardSales = 0.0
      var creditSales = 0.0

      for (sale in sales) {
        if (sale.timestampMillis in dayStart..dayEnd) {
          val amt = sale.totalAmount
          val lts = sale.litresSold
          totalAmount += amt
          totalLitres += lts
          if (sale.fuelType == FuelType.PETROL) {
            petrolAmount += amt
            petrolLitres += lts
          } else {
            dieselAmount += amt
            dieselLitres += lts
          }
          when (sale.paymentMethod) {
            PaymentMethod.CASH -> cashSales += amt
            PaymentMethod.UPI -> upiSales += amt
            PaymentMethod.CARD -> cardSales += amt
            PaymentMethod.CREDIT -> creditSales += amt
          }
        }
      }

      var todayExpensesAmount = 0.0
      var todayCashExpenses = 0.0
      for (expense in expenses) {
        if (expense.dateMillis in dayStart..dayEnd) {
          todayExpensesAmount += expense.amount
          if (expense.paymentMethod == PaymentMethod.CASH) {
            todayCashExpenses += expense.amount
          }
        }
      }

      val paymentSummary =
        PaymentSummary(
          cashAmount = cashSales,
          upiAmount = upiSales,
          cardAmount = cardSales,
          creditAmount = creditSales,
        )

      val petrolTank = tankMap[FuelType.PETROL] ?: buildEmptyTankSummary(FuelType.PETROL)
      val dieselTank = tankMap[FuelType.DIESEL] ?: buildEmptyTankSummary(FuelType.DIESEL)

      val alerts = buildList {
        if (petrolTank.isLowStock) add(petrolTank)
        if (dieselTank.isLowStock) add(dieselTank)
      }

      DashboardSummary(
        settings = settings,
        petrolTank = petrolTank,
        dieselTank = dieselTank,
        todayPetrolSalesAmount = petrolAmount,
        todayPetrolLitresSold = petrolLitres,
        todayDieselSalesAmount = dieselAmount,
        todayDieselLitresSold = dieselLitres,
        todayTotalSalesAmount = totalAmount,
        todayTotalLitresSold = totalLitres,
        todayExpensesAmount = todayExpensesAmount,
        todayCashSalesAmount = paymentSummary.cashAmount,
        todayCashExpensesAmount = todayCashExpenses,
        todayCashBalance = paymentSummary.cashAmount - todayCashExpenses,
        todayPaymentSummary = paymentSummary,
        lowStockAlerts = alerts,
        recentSales = sales.take(5),
      )
    }

  fun observeDailyClosing(dateMillis: Long): Flow<DailyClosingSummary> {
    val dayStart = DateTimeUtils.startOfDayMillis(dateMillis)
    val dayEnd = DateTimeUtils.endOfDayMillis(dateMillis)
    val key = DateTimeUtils.dateKey(dateMillis)

    return combine(
      tanksFlow,
      salesFlow,
      deliveriesFlow,
      adjustmentsFlow,
      expensesFlow,
    ) { tanks, sales, deliveries, adjustments, expenses ->
      Triple(tanks, sales, Triple(deliveries, adjustments, expenses))
    }.combine(dailyClosingsFlow) { combined, closings ->
      val tanks = combined.first
      val sales = combined.second
      val deliveries = combined.third.first
      val adjustments = combined.third.second
      val expenses = combined.third.third

      val petrolTank = tanks.find { it.fuelType == FuelType.PETROL } ?: defaultTank(FuelType.PETROL)
      val dieselTank = tanks.find { it.fuelType == FuelType.DIESEL } ?: defaultTank(FuelType.DIESEL)

      val petrolSummary =
        buildTankSummaryForDay(petrolTank, dayStart, dayEnd, sales, deliveries, adjustments)
      val dieselSummary =
        buildTankSummaryForDay(dieselTank, dayStart, dayEnd, sales, deliveries, adjustments)

      var petrolSalesAmount = 0.0
      var dieselSalesAmount = 0.0
      var totalSalesAmount = 0.0
      var totalFuelSoldLitres = 0.0
      var cashSales = 0.0
      var upiSales = 0.0
      var cardSales = 0.0
      var creditSales = 0.0

      for (sale in sales) {
        if (sale.timestampMillis in dayStart..dayEnd) {
          val amt = sale.totalAmount
          totalSalesAmount += amt
          totalFuelSoldLitres += sale.litresSold
          if (sale.fuelType == FuelType.PETROL) {
            petrolSalesAmount += amt
          } else {
            dieselSalesAmount += amt
          }
          when (sale.paymentMethod) {
            PaymentMethod.CASH -> cashSales += amt
            PaymentMethod.UPI -> upiSales += amt
            PaymentMethod.CARD -> cardSales += amt
            PaymentMethod.CREDIT -> creditSales += amt
          }
        }
      }

      var totalExpenses = 0.0
      var cashExpenses = 0.0
      for (expense in expenses) {
        if (expense.dateMillis in dayStart..dayEnd) {
          totalExpenses += expense.amount
          if (expense.paymentMethod == PaymentMethod.CASH) {
            cashExpenses += expense.amount
          }
        }
      }

      val paymentSummary =
        PaymentSummary(
          cashAmount = cashSales,
          upiAmount = upiSales,
          cardAmount = cardSales,
          creditAmount = creditSales,
        )

      DailyClosingSummary(
        dateKey = key,
        dateMillis = dayStart,
        petrolOpening = petrolSummary.openingStockToday,
        petrolReceived = petrolSummary.receivedToday,
        petrolSold = petrolSummary.soldToday,
        petrolAdjusted = petrolSummary.adjustmentsToday,
        petrolClosing = petrolSummary.currentStockLitres,
        dieselOpening = dieselSummary.openingStockToday,
        dieselReceived = dieselSummary.receivedToday,
        dieselSold = dieselSummary.soldToday,
        dieselAdjusted = dieselSummary.adjustmentsToday,
        dieselClosing = dieselSummary.currentStockLitres,
        petrolSalesAmount = petrolSalesAmount,
        dieselSalesAmount = dieselSalesAmount,
        totalSalesAmount = totalSalesAmount,
        totalFuelSoldLitres = totalFuelSoldLitres,
        paymentSummary = paymentSummary,
        totalExpenses = totalExpenses,
        cashExpenses = cashExpenses,
        netCashBalance = paymentSummary.cashAmount - cashExpenses,
        savedClosing = closings.find { it.dateKey == key },
      )
    }
  }

  private data class ReportInputs(
    val tanks: List<FuelTankEntity>,
    val tankMap: Map<FuelType, TankSummary>,
    val sales: List<FuelSaleEntity>,
    val deliveries: List<FuelDeliveryEntity>,
    val adjustments: List<StockAdjustmentEntity>,
    val expenses: List<ExpenseEntity>,
  )

  private data class ProfitInputs(
    val tanks: List<FuelTankEntity>,
    val sales: List<FuelSaleEntity>,
    val deliveries: List<FuelDeliveryEntity>,
    val adjustments: List<StockAdjustmentEntity>,
    val expenses: List<ExpenseEntity>,
    val marginConfigs: List<FuelMarginEntity>,
    val otherIncomes: List<OtherIncomeEntity>,
  )

  fun observeReport(
    period: ReportPeriod,
    startMillis: Long,
    endMillis: Long,
  ): Flow<PumpReportData> {
    val normalizedStart = DateTimeUtils.startOfDayMillis(startMillis)
    val normalizedEnd = DateTimeUtils.endOfDayMillis(endMillis)

    val tankInputsFlow =
      combine(tanksFlow, tankSummariesFlow, adjustmentsFlow) { tanks, tankMap, adjustments ->
        Triple(tanks, tankMap, adjustments)
      }
    val ledgerInputsFlow =
      combine(salesFlow, deliveriesFlow, expensesFlow) { sales, deliveries, expenses ->
        Triple(sales, deliveries, expenses)
      }
    val coreInputsFlow =
      combine(tankInputsFlow, ledgerInputsFlow) {
        (tanks, tankMap, adjustments),
        (sales, deliveries, expenses) ->
        ReportInputs(tanks, tankMap, sales, deliveries, adjustments, expenses)
      }
    val profitInputsFlow =
      combine(marginConfigsFlow, otherIncomesFlow) { margins, incomes -> margins to incomes }

    return combine(coreInputsFlow, profitInputsFlow) { inputs, (marginConfigs, otherIncomes) ->
      val tanks = inputs.tanks
      val tankMap = inputs.tankMap
      val sales = inputs.sales
      val deliveries = inputs.deliveries
      val adjustments = inputs.adjustments
      val expenses = inputs.expenses
      var petrolLitresSold = 0.0
      var petrolSalesAmount = 0.0
      var dieselLitresSold = 0.0
      var dieselSalesAmount = 0.0
      var totalLitresSold = 0.0
      var totalSalesAmount = 0.0
      var salesCount = 0
      var cashSales = 0.0
      var upiSales = 0.0
      var cardSales = 0.0
      var creditSales = 0.0

      for (sale in sales) {
        if (sale.timestampMillis in normalizedStart..normalizedEnd) {
          salesCount++
          val lts = sale.litresSold
          val amt = sale.totalAmount
          totalLitresSold += lts
          totalSalesAmount += amt
          if (sale.fuelType == FuelType.PETROL) {
            petrolLitresSold += lts
            petrolSalesAmount += amt
          } else {
            dieselLitresSold += lts
            dieselSalesAmount += amt
          }
          when (sale.paymentMethod) {
            PaymentMethod.CASH -> cashSales += amt
            PaymentMethod.UPI -> upiSales += amt
            PaymentMethod.CARD -> cardSales += amt
            PaymentMethod.CREDIT -> creditSales += amt
          }
        }
      }

      val filteredDeliveries = mutableListOf<FuelDeliveryEntity>()
      var totalDeliveriesLitres = 0.0
      var totalDeliveriesPurchaseAmount = 0.0
      for (delivery in deliveries) {
        if (delivery.timestampMillis in normalizedStart..normalizedEnd) {
          filteredDeliveries.add(delivery)
          totalDeliveriesLitres += delivery.litresReceived
          totalDeliveriesPurchaseAmount += delivery.purchaseAmount
        }
      }

      var totalExpensesAmount = 0.0
      var expensesCount = 0
      val categoryAmounts = mutableMapOf<String, Double>()
      val categoryCounts = mutableMapOf<String, Int>()
      for (expense in expenses) {
        if (expense.dateMillis in normalizedStart..normalizedEnd) {
          expensesCount++
          totalExpensesAmount += expense.amount
          val cat = expense.category.trim().ifEmpty { "General" }
          categoryAmounts[cat] = (categoryAmounts[cat] ?: 0.0) + expense.amount
          categoryCounts[cat] = (categoryCounts[cat] ?: 0) + 1
        }
      }

      val expensesByCategory =
        categoryAmounts.entries
          .map { (cat, amt) ->
            CategoryExpenseTotal(
              category = cat,
              amount = amt,
              count = categoryCounts[cat] ?: 0,
            )
          }
          .sortedByDescending { it.amount }

      val fuelStockSummary =
        computeFuelStockReportSummary(
          tanks = tanks,
          periodStart = normalizedStart,
          periodEnd = normalizedEnd,
          sales = sales,
          deliveries = deliveries,
          adjustments = adjustments,
        )

      val profitFilter =
        when (period) {
          ReportPeriod.DAILY -> ProfitPeriodFilter.TODAY
          ReportPeriod.WEEKLY -> ProfitPeriodFilter.THIS_WEEK
          ReportPeriod.MONTHLY -> ProfitPeriodFilter.THIS_MONTH
          ReportPeriod.CUSTOM -> ProfitPeriodFilter.CUSTOM
        }
      val profitSummary =
        computeProfitSummary(
          filter = profitFilter,
          normalizedStart = normalizedStart,
          normalizedEnd = normalizedEnd,
          sales = sales,
          expenses = expenses,
          marginConfigs = marginConfigs,
          otherIncomes = otherIncomes,
          fuelStockSummary = fuelStockSummary,
        )

      PumpReportData(
        period = period,
        startMillis = normalizedStart,
        endMillis = normalizedEnd,
        petrolLitresSold = petrolLitresSold,
        petrolSalesAmount = petrolSalesAmount,
        dieselLitresSold = dieselLitresSold,
        dieselSalesAmount = dieselSalesAmount,
        totalLitresSold = totalLitresSold,
        totalSalesAmount = totalSalesAmount,
        salesCount = salesCount,
        totalExpensesAmount = totalExpensesAmount,
        expensesCount = expensesCount,
        expensesByCategory = expensesByCategory,
        deliveries = filteredDeliveries,
        totalDeliveriesLitres = totalDeliveriesLitres,
        totalDeliveriesPurchaseAmount = totalDeliveriesPurchaseAmount,
        paymentSummary =
          PaymentSummary(
            cashAmount = cashSales,
            upiAmount = upiSales,
            cardAmount = cardSales,
            creditAmount = creditSales,
          ),
        petrolTank = tankMap[FuelType.PETROL] ?: buildEmptyTankSummary(FuelType.PETROL),
        dieselTank = tankMap[FuelType.DIESEL] ?: buildEmptyTankSummary(FuelType.DIESEL),
        profitSummary = profitSummary,
        fuelStockSummary = fuelStockSummary,
      )
    }
  }

  fun observeProfitSummary(
    filter: ProfitPeriodFilter,
    startMillis: Long,
    endMillis: Long,
  ): Flow<ProfitCalculatorSummary> {
    val normalizedStart = DateTimeUtils.startOfDayMillis(startMillis)
    val normalizedEnd = DateTimeUtils.endOfDayMillis(endMillis)

    val stockFlow =
      combine(tanksFlow, deliveriesFlow, adjustmentsFlow) { tanks, deliveries, adjustments ->
        Triple(tanks, deliveries, adjustments)
      }
    val financeFlow =
      combine(salesFlow, expensesFlow, marginConfigsFlow, otherIncomesFlow) {
        sales,
        expenses,
        marginConfigs,
        otherIncomes ->
        listOf(sales, expenses, marginConfigs, otherIncomes)
      }

    @Suppress("UNCHECKED_CAST")
    return combine(stockFlow, financeFlow) { (tanks, deliveries, adjustments), finance ->
      val sales = finance[0] as List<FuelSaleEntity>
      val expenses = finance[1] as List<ExpenseEntity>
      val marginConfigs = finance[2] as List<FuelMarginEntity>
      val otherIncomes = finance[3] as List<OtherIncomeEntity>
      ProfitInputs(
        tanks = tanks,
        sales = sales,
        deliveries = deliveries,
        adjustments = adjustments,
        expenses = expenses,
        marginConfigs = marginConfigs,
        otherIncomes = otherIncomes,
      )
    }.map { inputs ->
      val fuelStockSummary =
        computeFuelStockReportSummary(
          tanks = inputs.tanks,
          periodStart = normalizedStart,
          periodEnd = normalizedEnd,
          sales = inputs.sales,
          deliveries = inputs.deliveries,
          adjustments = inputs.adjustments,
        )
      computeProfitSummary(
        filter = filter,
        normalizedStart = normalizedStart,
        normalizedEnd = normalizedEnd,
        sales = inputs.sales,
        expenses = inputs.expenses,
        marginConfigs = inputs.marginConfigs,
        otherIncomes = inputs.otherIncomes,
        fuelStockSummary = fuelStockSummary,
      )
    }
  }

  private fun computeProfitSummary(
    filter: ProfitPeriodFilter,
    normalizedStart: Long,
    normalizedEnd: Long,
    sales: List<FuelSaleEntity>,
    expenses: List<ExpenseEntity>,
    marginConfigs: List<FuelMarginEntity>,
    otherIncomes: List<OtherIncomeEntity>,
    fuelStockSummary: FuelStockReportSummary,
  ): ProfitCalculatorSummary {
      val sortedMarginsAsc = marginConfigs.sortedBy { it.effectiveDateKey }
      val filteredSales =
        sales.filter { it.timestampMillis in normalizedStart..normalizedEnd }
      val filteredExpenses =
        expenses.filter { it.dateMillis in normalizedStart..normalizedEnd }
      val filteredOtherIncomes =
        otherIncomes.filter { it.dateMillis in normalizedStart..normalizedEnd }

      val salesByDay = filteredSales.groupBy { DateTimeUtils.dateKey(it.timestampMillis) }
      val expensesByDay = filteredExpenses.groupBy { DateTimeUtils.dateKey(it.dateMillis) }
      val otherByDay = filteredOtherIncomes.groupBy { DateTimeUtils.dateKey(it.dateMillis) }

      val allDateKeys =
        (salesByDay.keys + expensesByDay.keys + otherByDay.keys).distinct().sorted()

      val dailyRows =
        allDateKeys.map { dateKey ->
          val daySales = salesByDay[dateKey].orEmpty()
          val dayExpenses = expensesByDay[dateKey].orEmpty()
          val dayOther = otherByDay[dateKey].orEmpty()
          val dayMillis =
            DateTimeUtils.startOfDayMillis(
              daySales.firstOrNull()?.timestampMillis
                ?: dayExpenses.firstOrNull()?.dateMillis
                ?: dayOther.firstOrNull()?.dateMillis
                ?: normalizedStart
            )

          val margin = sortedMarginsAsc.lastOrNull { it.effectiveDateKey <= dateKey }
          val petrolMargin = (margin?.petrolMarginPerLitre ?: 0.0).coerceFiniteNonNegative()
          val dieselMargin = (margin?.dieselMarginPerLitre ?: 0.0).coerceFiniteNonNegative()

          var petrolLitres = 0.0
          var dieselLitres = 0.0
          for (sale in daySales) {
            if (sale.fuelType == FuelType.PETROL) petrolLitres += sale.litresSold
            else dieselLitres += sale.litresSold
          }

          val petrolEarnings = petrolLitres * petrolMargin
          val dieselEarnings = dieselLitres * dieselMargin
          val totalFuelEarnings = petrolEarnings + dieselEarnings
          val dayOtherAmount = dayOther.sumOf { it.amount }
          val dayExpenseAmount = dayExpenses.sumOf { it.amount }
          val netEarnings = totalFuelEarnings + dayOtherAmount - dayExpenseAmount

          DailyProfitRow(
            dateKey = dateKey,
            dateMillis = dayMillis,
            petrolLitresSold = petrolLitres,
            petrolMarginPerLitre = petrolMargin,
            petrolEarnings = petrolEarnings,
            dieselLitresSold = dieselLitres,
            dieselMarginPerLitre = dieselMargin,
            dieselEarnings = dieselEarnings,
            totalFuelEarnings = totalFuelEarnings,
            otherIncome = dayOtherAmount,
            expenses = dayExpenseAmount,
            estimatedNetEarnings = netEarnings,
          )
        }

      var petrolLitresTotal = 0.0
      var petrolEarningsTotal = 0.0
      var dieselLitresTotal = 0.0
      var dieselEarningsTotal = 0.0
      var otherIncomeTotal = 0.0
      var expensesTotal = 0.0
      val distinctFuelRates = LinkedHashSet<Pair<Double, Double>>()

      for (row in dailyRows) {
        petrolLitresTotal += row.petrolLitresSold
        petrolEarningsTotal += row.petrolEarnings
        dieselLitresTotal += row.dieselLitresSold
        dieselEarningsTotal += row.dieselEarnings
        otherIncomeTotal += row.otherIncome
        expensesTotal += row.expenses
        if (row.petrolLitresSold > 0.0 || row.dieselLitresSold > 0.0) {
          distinctFuelRates.add(row.petrolMarginPerLitre to row.dieselMarginPerLitre)
        }
      }
      val fuelEarningsTotal = petrolEarningsTotal + dieselEarningsTotal
      val netEarningsTotal = fuelEarningsTotal + otherIncomeTotal - expensesTotal

      val todayKey = DateTimeUtils.dateKey(System.currentTimeMillis())
      val activeMargin = sortedMarginsAsc.lastOrNull { it.effectiveDateKey <= todayKey }
      val periodEndKey = DateTimeUtils.dateKey(normalizedEnd)
      val endMargin = sortedMarginsAsc.lastOrNull { it.effectiveDateKey <= periodEndKey }

      val petrolEffectiveAvg =
        if (petrolLitresTotal > 0.0) petrolEarningsTotal / petrolLitresTotal
        else (endMargin?.petrolMarginPerLitre ?: 0.0).coerceFiniteNonNegative()
      val dieselEffectiveAvg =
        if (dieselLitresTotal > 0.0) dieselEarningsTotal / dieselLitresTotal
        else (endMargin?.dieselMarginPerLitre ?: 0.0).coerceFiniteNonNegative()

      return ProfitCalculatorSummary(
        filter = filter,
        startMillis = normalizedStart,
        endMillis = normalizedEnd,
        petrolLitresSold = petrolLitresTotal,
        petrolEarnings = petrolEarningsTotal,
        dieselLitresSold = dieselLitresTotal,
        dieselEarnings = dieselEarningsTotal,
        totalFuelEarnings = fuelEarningsTotal,
        otherIncome = otherIncomeTotal,
        totalExpenses = expensesTotal,
        estimatedNetEarnings = netEarningsTotal,
        activePetrolMarginPerLitre = (activeMargin?.petrolMarginPerLitre ?: 0.0).coerceAtLeast(0.0),
        activeDieselMarginPerLitre = (activeMargin?.dieselMarginPerLitre ?: 0.0).coerceAtLeast(0.0),
        activeMarginEffectiveDateKey = activeMargin?.effectiveDateKey,
        petrolEffectiveAverageMargin = petrolEffectiveAvg,
        dieselEffectiveAverageMargin = dieselEffectiveAvg,
        hasMultipleMarginRatesInPeriod = distinctFuelRates.size > 1,
        hasAnyConfiguredMargin = marginConfigs.isNotEmpty(),
        dailyRows = dailyRows,
        otherIncomeEntries = filteredOtherIncomes,
        marginHistory = marginConfigs,
        fuelStockSummary = fuelStockSummary,
      )
  }

  // Sales CRUD
  suspend fun recordSale(sale: FuelSaleEntity) {
    requirePermission(MemberPermissions::canRecordSales, "You do not have permission to record sales.")
    val scope = currentScope()
    val (uid, name) = currentActor()
    val now = System.currentTimeMillis()
    dao.recordSaleAndDeductStock(
      sale.sanitized().copy(
        workspaceScope = scope,
        syncId = newSyncId(),
        syncState = mutationSyncState(),
        isDeleted = false,
        clientCreatedAtMillis = now,
        clientUpdatedAtMillis = now,
        createdByUid = uid,
        createdByName = name,
        updatedByUid = uid,
        updatedByName = name,
        syncErrorMessage = null,
      )
    )
    onLocalMutation()
  }

  suspend fun updateSale(sale: FuelSaleEntity) {
    requirePermission(MemberPermissions::canRecordSales, "You do not have permission to edit sales.")
    val existing = dao.getSaleById(sale.id) ?: return
    val (uid, name) = currentActor()
    val now = System.currentTimeMillis()
    val nextSyncState =
      if (existing.workspaceScope == LOCAL_WORKSPACE_SCOPE) SyncState.LOCAL_ONLY
      else SyncState.PENDING_UPLOAD
    dao.updateSaleAndAdjustStock(
      sale.sanitized().copy(
        workspaceScope = existing.workspaceScope,
        syncId = existing.syncId,
        syncState = nextSyncState,
        isDeleted = false,
        clientCreatedAtMillis =
          if (existing.clientCreatedAtMillis > 0L) existing.clientCreatedAtMillis else now,
        clientUpdatedAtMillis = now,
        createdByUid = existing.createdByUid.ifBlank { uid },
        createdByName = existing.createdByName.ifBlank { name },
        updatedByUid = uid.ifBlank { existing.updatedByUid },
        updatedByName = name.ifBlank { existing.updatedByName },
        syncErrorMessage = null,
      )
    )
    onLocalMutation()
  }

  suspend fun deleteSale(sale: FuelSaleEntity) {
    requirePermission(MemberPermissions::canRecordSales, "You do not have permission to delete sales.")
    val (uid, _) = currentActor()
    dao.deleteSaleAndRestoreStock(
      sale = sale,
      softDelete = isCloudWorkspace(),
      deletedByUid = uid,
    )
    onLocalMutation()
  }

  // Deliveries CRUD
  suspend fun recordDelivery(delivery: FuelDeliveryEntity) {
    requirePermission(MemberPermissions::canManageStock, "You do not have permission to manage fuel stock.")
    val scope = currentScope()
    val (uid, name) = currentActor()
    val now = System.currentTimeMillis()
    dao.recordDeliveryAndAddStock(
      delivery.sanitized().copy(
        workspaceScope = scope,
        syncId = newSyncId(),
        syncState = mutationSyncState(),
        isDeleted = false,
        clientCreatedAtMillis = now,
        clientUpdatedAtMillis = now,
        createdByUid = uid,
        createdByName = name,
        updatedByUid = uid,
        updatedByName = name,
        syncErrorMessage = null,
      )
    )
    onLocalMutation()
  }

  suspend fun updateDelivery(delivery: FuelDeliveryEntity) {
    requirePermission(MemberPermissions::canManageStock, "You do not have permission to manage fuel stock.")
    val existing = dao.getDeliveryById(delivery.id) ?: return
    val (uid, name) = currentActor()
    val now = System.currentTimeMillis()
    val nextSyncState =
      if (existing.workspaceScope == LOCAL_WORKSPACE_SCOPE) SyncState.LOCAL_ONLY
      else SyncState.PENDING_UPLOAD
    dao.updateDeliveryAndAdjustStock(
      delivery.sanitized().copy(
        workspaceScope = existing.workspaceScope,
        syncId = existing.syncId,
        syncState = nextSyncState,
        isDeleted = false,
        clientCreatedAtMillis =
          if (existing.clientCreatedAtMillis > 0L) existing.clientCreatedAtMillis else now,
        clientUpdatedAtMillis = now,
        createdByUid = existing.createdByUid.ifBlank { uid },
        createdByName = existing.createdByName.ifBlank { name },
        updatedByUid = uid.ifBlank { existing.updatedByUid },
        updatedByName = name.ifBlank { existing.updatedByName },
        syncErrorMessage = null,
      )
    )
    onLocalMutation()
  }

  suspend fun deleteDelivery(delivery: FuelDeliveryEntity) {
    requirePermission(MemberPermissions::canManageStock, "You do not have permission to manage fuel stock.")
    val (uid, _) = currentActor()
    dao.deleteDeliveryAndRevertStock(
      delivery = delivery,
      softDelete = isCloudWorkspace(),
      deletedByUid = uid,
    )
    onLocalMutation()
  }

  // Manual Stock Dip Update
  suspend fun updateManualStock(fuelType: FuelType, newStockLitres: Double, reason: String) {
    requirePermission(MemberPermissions::canManageStock, "You do not have permission to update dip stock.")
    val scope = currentScope()
    val (uid, name) = currentActor()
    dao.updateManualStock(
      fuelType = fuelType,
      newStockLitres = newStockLitres.coerceFiniteNonNegative(),
      reason = reason,
      scope = scope,
      syncState = mutationSyncState(),
      actorUid = uid,
      actorName = name,
    )
    onLocalMutation()
  }

  // Expenses CRUD
  suspend fun addExpense(expense: ExpenseEntity): Long {
    requirePermission(MemberPermissions::canManageExpenses, "You do not have permission to manage expenses.")
    val scope = currentScope()
    val (uid, name) = currentActor()
    val now = System.currentTimeMillis()
    val id =
      dao.insertExpense(
        expense.sanitized().copy(
          workspaceScope = scope,
          syncId = newSyncId(),
          syncState = mutationSyncState(),
          isDeleted = false,
          clientCreatedAtMillis = now,
          clientUpdatedAtMillis = now,
          createdByUid = uid,
          createdByName = name,
          updatedByUid = uid,
          updatedByName = name,
          syncErrorMessage = null,
        )
      )
    onLocalMutation()
    return id
  }

  suspend fun updateExpense(expense: ExpenseEntity) {
    requirePermission(MemberPermissions::canManageExpenses, "You do not have permission to manage expenses.")
    val existing = dao.getExpenseById(expense.id) ?: return
    val (uid, name) = currentActor()
    val now = System.currentTimeMillis()
    val nextSyncState =
      if (existing.workspaceScope == LOCAL_WORKSPACE_SCOPE) SyncState.LOCAL_ONLY
      else SyncState.PENDING_UPLOAD
    dao.updateExpense(
      expense.sanitized().copy(
        workspaceScope = existing.workspaceScope,
        syncId = existing.syncId,
        syncState = nextSyncState,
        isDeleted = false,
        clientCreatedAtMillis =
          if (existing.clientCreatedAtMillis > 0L) existing.clientCreatedAtMillis else now,
        clientUpdatedAtMillis = now,
        createdByUid = existing.createdByUid.ifBlank { uid },
        createdByName = existing.createdByName.ifBlank { name },
        updatedByUid = uid.ifBlank { existing.updatedByUid },
        updatedByName = name.ifBlank { existing.updatedByName },
        syncErrorMessage = null,
      )
    )
    onLocalMutation()
  }

  suspend fun deleteExpense(expense: ExpenseEntity) {
    requirePermission(MemberPermissions::canManageExpenses, "You do not have permission to manage expenses.")
    val existing = dao.getExpenseById(expense.id) ?: return
    if (existing.workspaceScope != LOCAL_WORKSPACE_SCOPE) {
      val (uid, name) = currentActor()
      val now = System.currentTimeMillis()
      dao.updateExpense(
        existing.copy(
          isDeleted = true,
          syncState = SyncState.PENDING_DELETE,
          deletedAtMillis = now,
          deletedByUid = uid,
          clientUpdatedAtMillis = now,
          updatedByUid = uid,
          updatedByName = name,
          syncErrorMessage = null,
        )
      )
    } else {
      dao.deleteExpense(existing)
    }
    onLocalMutation()
  }

  // Employees CRUD (photoPath stays strictly device-local!)
  suspend fun addEmployee(employee: EmployeeEntity): Long {
    requirePermission(MemberPermissions::canManageEmployees, "You do not have permission to manage employees.")
    val scope = currentScope()
    val (uid, name) = currentActor()
    val now = System.currentTimeMillis()
    val id =
      dao.insertEmployee(
        employee.sanitized().copy(
          workspaceScope = scope,
          syncId = newSyncId(),
          syncState = mutationSyncState(),
          isDeleted = false,
          clientCreatedAtMillis = now,
          clientUpdatedAtMillis = now,
          createdByUid = uid,
          createdByName = name,
          updatedByUid = uid,
          updatedByName = name,
          syncErrorMessage = null,
        )
      )
    onLocalMutation()
    return id
  }

  suspend fun updateEmployee(employee: EmployeeEntity) {
    requirePermission(MemberPermissions::canManageEmployees, "You do not have permission to manage employees.")
    val existing = dao.getEmployeeById(employee.id) ?: return
    val (uid, name) = currentActor()
    val now = System.currentTimeMillis()
    val nextSyncState =
      if (existing.workspaceScope == LOCAL_WORKSPACE_SCOPE) SyncState.LOCAL_ONLY
      else SyncState.PENDING_UPLOAD
    dao.updateEmployee(
      employee.sanitized().copy(
        workspaceScope = existing.workspaceScope,
        syncId = existing.syncId,
        syncState = nextSyncState,
        isDeleted = false,
        clientCreatedAtMillis =
          if (existing.clientCreatedAtMillis > 0L) existing.clientCreatedAtMillis else now,
        clientUpdatedAtMillis = now,
        createdByUid = existing.createdByUid.ifBlank { uid },
        createdByName = existing.createdByName.ifBlank { name },
        updatedByUid = uid.ifBlank { existing.updatedByUid },
        updatedByName = name.ifBlank { existing.updatedByName },
        syncErrorMessage = null,
      )
    )
    onLocalMutation()
  }

  suspend fun deleteEmployee(employee: EmployeeEntity) {
    requirePermission(MemberPermissions::canManageEmployees, "You do not have permission to manage employees.")
    val existing = dao.getEmployeeById(employee.id) ?: return
    if (existing.workspaceScope != LOCAL_WORKSPACE_SCOPE) {
      val (uid, name) = currentActor()
      val now = System.currentTimeMillis()
      dao.updateEmployee(
        existing.copy(
          isDeleted = true,
          syncState = SyncState.PENDING_DELETE,
          deletedAtMillis = now,
          deletedByUid = uid,
          clientUpdatedAtMillis = now,
          updatedByUid = uid,
          updatedByName = name,
          syncErrorMessage = null,
        )
      )
    } else {
      dao.deleteEmployee(existing)
    }
    onLocalMutation()
  }

  // Dealer Margins (effective from selected date; preserves historical entries)
  suspend fun saveMarginConfig(
    effectiveDateMillis: Long,
    petrolMarginPerLitre: Double,
    dieselMarginPerLitre: Double,
    note: String = "",
  ) {
    requirePermission(
      { it.canViewProfit || it.canViewReports },
      "You do not have permission to configure fuel margins.",
    )
    val scope = currentScope()
    val (uid, name) = currentActor()
    val normalizedDay = DateTimeUtils.startOfDayMillis(effectiveDateMillis)
    val dateKey = DateTimeUtils.dateKey(normalizedDay)
    val existing = dao.getMarginConfigByDateKey(dateKey, scope)
    val now = System.currentTimeMillis()
    dao.upsertMarginForEffectiveDate(
      FuelMarginEntity(
        effectiveDateKey = dateKey,
        effectiveFromMillis = normalizedDay,
        petrolMarginPerLitre = petrolMarginPerLitre.coerceFiniteNonNegative(),
        dieselMarginPerLitre = dieselMarginPerLitre.coerceFiniteNonNegative(),
        updatedAtMillis = now,
        note = note.trim(),
        workspaceScope = scope,
        syncId = marginDocSyncId(scope, dateKey),
        syncState = mutationSyncState(),
        isDeleted = false,
        clientCreatedAtMillis = existing?.clientCreatedAtMillis ?: now,
        clientUpdatedAtMillis = now,
        createdByUid = existing?.createdByUid?.ifBlank { uid } ?: uid,
        createdByName = existing?.createdByName?.ifBlank { name } ?: name,
        updatedByUid = uid,
        updatedByName = name,
        syncErrorMessage = null,
      )
    )
    onLocalMutation()
  }

  suspend fun deleteMarginConfig(config: FuelMarginEntity) {
    requirePermission(
      { it.canViewProfit || it.canViewReports },
      "You do not have permission to delete fuel margins.",
    )
    val scope = currentScope()
    val existing = dao.getMarginConfigBySyncId(scope, config.syncId) ?: config
    if (existing.workspaceScope != LOCAL_WORKSPACE_SCOPE) {
      val (uid, name) = currentActor()
      val now = System.currentTimeMillis()
      dao.updateMarginConfig(
        existing.copy(
          isDeleted = true,
          syncState = SyncState.PENDING_DELETE,
          deletedAtMillis = now,
          deletedByUid = uid,
          clientUpdatedAtMillis = now,
          updatedByUid = uid,
          updatedByName = name,
          syncErrorMessage = null,
        )
      )
    } else {
      dao.deleteMarginConfig(existing)
    }
    onLocalMutation()
  }

  // Other Income CRUD
  suspend fun addOtherIncome(income: OtherIncomeEntity): Long {
    requirePermission(
      { it.canViewProfit || it.canViewReports },
      "You do not have permission to manage other income.",
    )
    val scope = currentScope()
    val (uid, name) = currentActor()
    val now = System.currentTimeMillis()
    val id =
      dao.insertOtherIncome(
        income.sanitized().copy(
          workspaceScope = scope,
          syncId = newSyncId(),
          syncState = mutationSyncState(),
          isDeleted = false,
          clientCreatedAtMillis = now,
          clientUpdatedAtMillis = now,
          createdByUid = uid,
          createdByName = name,
          updatedByUid = uid,
          updatedByName = name,
          syncErrorMessage = null,
        )
      )
    onLocalMutation()
    return id
  }

  suspend fun updateOtherIncome(income: OtherIncomeEntity) {
    requirePermission(
      { it.canViewProfit || it.canViewReports },
      "You do not have permission to manage other income.",
    )
    val existing = dao.getOtherIncomeById(income.id) ?: return
    val (uid, name) = currentActor()
    val now = System.currentTimeMillis()
    val nextSyncState =
      if (existing.workspaceScope == LOCAL_WORKSPACE_SCOPE) SyncState.LOCAL_ONLY
      else SyncState.PENDING_UPLOAD
    dao.updateOtherIncome(
      income.sanitized().copy(
        workspaceScope = existing.workspaceScope,
        syncId = existing.syncId,
        syncState = nextSyncState,
        isDeleted = false,
        clientCreatedAtMillis =
          if (existing.clientCreatedAtMillis > 0L) existing.clientCreatedAtMillis else now,
        clientUpdatedAtMillis = now,
        createdByUid = existing.createdByUid.ifBlank { uid },
        createdByName = existing.createdByName.ifBlank { name },
        updatedByUid = uid.ifBlank { existing.updatedByUid },
        updatedByName = name.ifBlank { existing.updatedByName },
        syncErrorMessage = null,
      )
    )
    onLocalMutation()
  }

  suspend fun deleteOtherIncome(income: OtherIncomeEntity) {
    requirePermission(
      { it.canViewProfit || it.canViewReports },
      "You do not have permission to manage other income.",
    )
    val existing = dao.getOtherIncomeById(income.id) ?: return
    if (existing.workspaceScope != LOCAL_WORKSPACE_SCOPE) {
      val (uid, name) = currentActor()
      val now = System.currentTimeMillis()
      dao.updateOtherIncome(
        existing.copy(
          isDeleted = true,
          syncState = SyncState.PENDING_DELETE,
          deletedAtMillis = now,
          deletedByUid = uid,
          clientUpdatedAtMillis = now,
          updatedByUid = uid,
          updatedByName = name,
          syncErrorMessage = null,
        )
      )
    } else {
      dao.deleteOtherIncome(existing)
    }
    onLocalMutation()
  }

  // Credit Management CRUD
  suspend fun addCreditRecord(record: CreditRecordEntity): Long {
    requirePermission(MemberPermissions::canManageCredit, "You do not have permission to manage credit records.")
    val scope = currentScope()
    val (uid, name) = currentActor()
    val now = System.currentTimeMillis()
    val cleanRecord = record.sanitized()
    val resolvedCustomerKey =
      if (cleanRecord.customerKey.isNotBlank()) {
        cleanRecord.customerKey
      } else {
        val existingRecords = dao.getAllCreditRecordsSync(scope)
        val inputPhoneDigits = cleanRecord.phoneNumber.filter { it.isDigit() }
        val inputNameNorm = cleanRecord.personName.trim().lowercase().replace(Regex("\\s+"), " ")
        val matched =
          when {
            inputPhoneDigits.length >= 10 -> {
              val last10 = inputPhoneDigits.takeLast(10)
              existingRecords.firstOrNull { existing ->
                val existingDigits = existing.phoneNumber.filter { it.isDigit() }
                existingDigits.length >= 10 && existingDigits.takeLast(10) == last10
              }
            }
            else ->
              existingRecords.firstOrNull { existing ->
                existing.personName.trim().lowercase().replace(Regex("\\s+"), " ") == inputNameNorm &&
                  existing.phoneNumber.isBlank()
              }
          }
        matched?.let { resolveCreditCustomerKey(it) } ?: "cust_${newSyncId()}"
      }
    val id =
      dao.insertCreditRecordWithBillId(
        cleanRecord.copy(
          customerKey = resolvedCustomerKey,
          workspaceScope = scope,
          syncId = newSyncId(),
          syncState = mutationSyncState(),
          isDeleted = false,
          clientCreatedAtMillis = now,
          clientUpdatedAtMillis = now,
          createdByUid = uid,
          createdByName = name,
          updatedByUid = uid,
          updatedByName = name,
          syncErrorMessage = null,
        )
      )
    onLocalMutation()
    return id
  }

  suspend fun updateCreditRecord(record: CreditRecordEntity) {
    requirePermission(MemberPermissions::canManageCredit, "You do not have permission to edit credit records.")
    val existing = dao.getCreditRecordById(record.id) ?: return
    val (uid, name) = currentActor()
    val now = System.currentTimeMillis()
    val nextSyncState =
      if (existing.workspaceScope == LOCAL_WORKSPACE_SCOPE) SyncState.LOCAL_ONLY
      else SyncState.PENDING_UPLOAD
    val cleanRecord = record.sanitized()
    dao.updateCreditRecord(
      cleanRecord.copy(
        customerKey =
          cleanRecord.customerKey.ifBlank {
            existing.customerKey.ifBlank { resolveCreditCustomerKey(existing) }
          },
        billNumber = cleanRecord.billNumber.ifBlank { existing.displayBillId() },
        workspaceScope = existing.workspaceScope,
        syncId = existing.syncId,
        syncState = nextSyncState,
        isDeleted = false,
        clientCreatedAtMillis =
          if (existing.clientCreatedAtMillis > 0L) existing.clientCreatedAtMillis else now,
        clientUpdatedAtMillis = now,
        createdByUid = existing.createdByUid.ifBlank { uid },
        createdByName = existing.createdByName.ifBlank { name },
        updatedByUid = uid.ifBlank { existing.updatedByUid },
        updatedByName = name.ifBlank { existing.updatedByName },
        syncErrorMessage = null,
      )
    )
    onLocalMutation()
  }

  suspend fun deleteCreditRecord(record: CreditRecordEntity) {
    requirePermission(MemberPermissions::canManageCredit, "You do not have permission to delete credit records.")
    val existing = dao.getCreditRecordById(record.id) ?: return
    if (existing.workspaceScope != LOCAL_WORKSPACE_SCOPE) {
      val (uid, name) = currentActor()
      dao.softDeleteCreditRecordCascade(
        recordId = existing.id,
        deletedByUid = uid,
        actorName = name,
      )
    } else {
      dao.deleteCreditRecord(existing)
    }
    onLocalMutation()
  }

  suspend fun recordCreditPayment(
    creditRecordId: Long,
    amountPaid: Double,
    paymentDateMillis: Long,
    note: String = "",
  ): Double {
    requirePermission(MemberPermissions::canManageCredit, "You do not have permission to record credit payments.")
    val (uid, name) = currentActor()
    val inserted =
      dao.recordCreditPaymentVerified(
        creditRecordId = creditRecordId,
        amountPaid = amountPaid.coerceFiniteNonNegative(),
        paymentDateMillis = paymentDateMillis,
        note = note,
        syncState = mutationSyncState(),
        actorUid = uid,
        actorName = name,
      )
    onLocalMutation()
    return inserted.amountPaid
  }

  suspend fun deleteCreditPayment(payment: CreditPaymentEntity) {
    requirePermission(MemberPermissions::canManageCredit, "You do not have permission to delete credit payments.")
    val existing = dao.getCreditPaymentById(payment.id) ?: return
    if (existing.workspaceScope != LOCAL_WORKSPACE_SCOPE) {
      val (uid, name) = currentActor()
      val now = System.currentTimeMillis()
      dao.updateCreditPayment(
        existing.copy(
          isDeleted = true,
          syncState = SyncState.PENDING_DELETE,
          deletedAtMillis = now,
          deletedByUid = uid,
          clientUpdatedAtMillis = now,
          updatedByUid = uid,
          updatedByName = name,
          syncErrorMessage = null,
        )
      )
    } else {
      dao.deleteCreditPayment(existing)
    }
    onLocalMutation()
  }

  // Daily Closing
  suspend fun saveDailyClosing(summary: DailyClosingSummary, note: String) {
    requirePermission(MemberPermissions::canViewReports, "You do not have permission to save daily closings.")
    val scope = currentScope()
    val (uid, name) = currentActor()
    val syncId = dailyClosingDocSyncId(scope, summary.dateKey)
    val existing = dao.getDailyClosingBySyncId(scope, syncId)
    val now = System.currentTimeMillis()
    dao.upsertDailyClosing(
      DailyClosingEntity(
        dateKey = summary.dateKey,
        dateMillis = summary.dateMillis,
        petrolOpening = summary.petrolOpening,
        petrolReceived = summary.petrolReceived,
        petrolSold = summary.petrolSold,
        petrolClosing = summary.petrolClosing,
        dieselOpening = summary.dieselOpening,
        dieselReceived = summary.dieselReceived,
        dieselSold = summary.dieselSold,
        dieselClosing = summary.dieselClosing,
        totalSalesAmount = summary.totalSalesAmount,
        cashSales = summary.paymentSummary.cashAmount,
        upiSales = summary.paymentSummary.upiAmount,
        cardSales = summary.paymentSummary.cardAmount,
        creditSales = summary.paymentSummary.creditAmount,
        totalExpenses = summary.totalExpenses,
        closedAtMillis = now,
        note = note,
        workspaceScope = scope,
        syncId = syncId,
        syncState = mutationSyncState(),
        isDeleted = false,
        clientCreatedAtMillis = existing?.clientCreatedAtMillis ?: now,
        clientUpdatedAtMillis = now,
        createdByUid = existing?.createdByUid?.ifBlank { uid } ?: uid,
        createdByName = existing?.createdByName?.ifBlank { name } ?: name,
        updatedByUid = uid,
        updatedByName = name,
        syncErrorMessage = null,
      )
    )
    onLocalMutation()
  }

  // Settings & First-Time Setup
  suspend fun completeFirstTimeSetup(
    stationName: String,
    petrolOpeningStock: Double,
    dieselOpeningStock: Double,
    petrolCapacity: Double,
    dieselCapacity: Double,
    petrolLowLimit: Double,
    dieselLowLimit: Double,
  ) {
    requirePermission(MemberPermissions::canManageSettings, "Only authorized admins can complete station setup.")
    val scope = currentScope()
    val (uid, name) = currentActor()
    val now = System.currentTimeMillis()
    val cleanStation = stationName.trim().ifEmpty { "My Petrol Pump" }
    val existingSettings = dao.getSettingsSync()
    val existingPetrolPrice = dao.getTankSync(FuelType.PETROL, scope)?.defaultPricePerLitre ?: 0.0
    val existingDieselPrice = dao.getTankSync(FuelType.DIESEL, scope)?.defaultPricePerLitre ?: 0.0
    if (scope == LOCAL_WORKSPACE_SCOPE) {
      dao.upsertSettings(
        AppSettingsEntity(
          id = 1,
          stationName = cleanStation,
          currencySymbol = "₹",
          themeMode = existingSettings?.themeMode ?: ThemeMode.SYSTEM,
          setupCompleted = true,
        )
      )
    }
    val existingWsCfg = dao.getWorkspaceConfigSync(scope) ?: WorkspaceConfigEntity(workspaceScope = scope)
    dao.upsertWorkspaceConfig(
      existingWsCfg.copy(
        stationName = cleanStation,
        setupCompleted = true,
        updatedAtMillis = now,
      )
    )
    dao.updateTankConfigAndRecalculate(
      fuelType = FuelType.PETROL,
      capacityLitres = petrolCapacity.coerceFiniteAtLeast(1.0),
      openingStockLitres = petrolOpeningStock.coerceFiniteNonNegative(),
      lowStockLimitLitres = petrolLowLimit.coerceFiniteNonNegative(),
      defaultPricePerLitre = existingPetrolPrice,
      fallbackTank = defaultTank(FuelType.PETROL, scope),
      scope = scope,
      syncState = mutationSyncState(),
      actorUid = uid,
      actorName = name,
    )
    dao.updateTankConfigAndRecalculate(
      fuelType = FuelType.DIESEL,
      capacityLitres = dieselCapacity.coerceFiniteAtLeast(1.0),
      openingStockLitres = dieselOpeningStock.coerceFiniteNonNegative(),
      lowStockLimitLitres = dieselLowLimit.coerceFiniteNonNegative(),
      defaultPricePerLitre = existingDieselPrice,
      fallbackTank = defaultTank(FuelType.DIESEL, scope),
      scope = scope,
      syncState = mutationSyncState(),
      actorUid = uid,
      actorName = name,
    )
    onLocalMutation()
  }

  suspend fun saveStationSettings(
    stationName: String,
    currencySymbol: String,
    themeMode: ThemeMode,
  ) {
    requirePermission(MemberPermissions::canManageSettings, "You do not have permission to edit station settings.")
    val scope = currentScope()
    val cleanName = stationName.trim().ifEmpty { "My Petrol Pump" }
    val existingSettings = dao.getSettingsSync()
    if (scope == LOCAL_WORKSPACE_SCOPE) {
      dao.upsertSettings(
        AppSettingsEntity(
          id = 1,
          stationName = cleanName,
          currencySymbol = if (currencySymbol.isBlank()) "₹" else currencySymbol,
          themeMode = themeMode,
          setupCompleted = existingSettings?.setupCompleted ?: true,
        )
      )
    } else {
      dao.upsertSettings(
        (existingSettings ?: AppSettingsEntity()).copy(
          id = 1,
          currencySymbol = if (currencySymbol.isBlank()) "₹" else currencySymbol,
          themeMode = themeMode,
        )
      )
    }
    val existingWsCfg = dao.getWorkspaceConfigSync(scope) ?: WorkspaceConfigEntity(workspaceScope = scope)
    dao.upsertWorkspaceConfig(
      existingWsCfg.copy(
        stationName = cleanName,
        setupCompleted = existingWsCfg.setupCompleted || (scope == LOCAL_WORKSPACE_SCOPE),
        updatedAtMillis = System.currentTimeMillis(),
      )
    )
  }

  suspend fun saveTankConfiguration(
    petrolOpeningStock: Double,
    dieselOpeningStock: Double,
    petrolCapacity: Double,
    dieselCapacity: Double,
    petrolLowLimit: Double,
    dieselLowLimit: Double,
    petrolPricePerLitre: Double,
    dieselPricePerLitre: Double,
  ) {
    requirePermission(MemberPermissions::canManageSettings, "You do not have permission to change tank configuration.")
    val scope = currentScope()
    val (uid, name) = currentActor()
    dao.updateTankConfigAndRecalculate(
      fuelType = FuelType.PETROL,
      capacityLitres = petrolCapacity.coerceFiniteAtLeast(1.0),
      openingStockLitres = petrolOpeningStock.coerceFiniteNonNegative(),
      lowStockLimitLitres = petrolLowLimit.coerceFiniteNonNegative(),
      defaultPricePerLitre = petrolPricePerLitre.coerceFiniteNonNegative(),
      fallbackTank = defaultTank(FuelType.PETROL, scope),
      scope = scope,
      syncState = mutationSyncState(),
      actorUid = uid,
      actorName = name,
    )
    dao.updateTankConfigAndRecalculate(
      fuelType = FuelType.DIESEL,
      capacityLitres = dieselCapacity.coerceFiniteAtLeast(1.0),
      openingStockLitres = dieselOpeningStock.coerceFiniteNonNegative(),
      lowStockLimitLitres = dieselLowLimit.coerceFiniteNonNegative(),
      defaultPricePerLitre = dieselPricePerLitre.coerceFiniteNonNegative(),
      fallbackTank = defaultTank(FuelType.DIESEL, scope),
      scope = scope,
      syncState = mutationSyncState(),
      actorUid = uid,
      actorName = name,
    )
    onLocalMutation()
  }

  suspend fun saveSettings(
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
    saveStationSettings(
      stationName = stationName,
      currencySymbol = currencySymbol,
      themeMode = themeMode,
    )
    saveTankConfiguration(
      petrolOpeningStock = petrolOpeningStock,
      dieselOpeningStock = dieselOpeningStock,
      petrolCapacity = petrolCapacity,
      dieselCapacity = dieselCapacity,
      petrolLowLimit = petrolLowLimit,
      dieselLowLimit = dieselLowLimit,
      petrolPricePerLitre = petrolPricePerLitre,
      dieselPricePerLitre = dieselPricePerLitre,
    )
  }

  suspend fun updateOpeningStock(fuelType: FuelType, openingStockLitres: Double) {
    requirePermission(MemberPermissions::canManageSettings, "You do not have permission to update opening stock.")
    val scope = currentScope()
    val (uid, name) = currentActor()
    dao.updateOpeningStockAndRecalculate(
      fuelType = fuelType,
      openingStockLitres = openingStockLitres.coerceFiniteNonNegative(),
      fallbackTank = defaultTank(fuelType, scope),
      scope = scope,
      syncState = mutationSyncState(),
      actorUid = uid,
      actorName = name,
    )
    onLocalMutation()
  }

  suspend fun updateThemeMode(themeMode: ThemeMode) {
    // Device-local UI preference ONLY — never triggers cloud sync!
    val current = dao.getSettingsSync() ?: AppSettingsEntity()
    if (current.themeMode != themeMode) {
      dao.upsertSettings(current.copy(id = 1, themeMode = themeMode))
    }
  }

  suspend fun exportBackupJson(): String {
    val scope = currentScope()
    dao.ensureDefaultsInitialized(scope)
    val localSettings =
      dao.getSettingsSync() ?: AppSettingsEntity(stationName = "My Petrol Pump", currencySymbol = "₹")
    val wsConfig = dao.getWorkspaceConfigSync(scope)
    val effectiveSettings =
      localSettings.copy(
        stationName = wsConfig?.stationName?.ifBlank { localSettings.stationName } ?: localSettings.stationName,
        setupCompleted = wsConfig?.setupCompleted ?: localSettings.setupCompleted,
      )
    val payload =
      BackupPayload(
        settings = effectiveSettings,
        tanks = dao.getTanksSync(scope),
        sales = dao.getAllSalesSync(scope),
        deliveries = dao.getAllDeliveriesSync(scope),
        adjustments = dao.getAllAdjustmentsSync(scope),
        expenses = dao.getAllExpensesSync(scope),
        employees = dao.getAllEmployeesSync(scope),
        closings = dao.getAllDailyClosingsSync(scope),
        marginConfigs = dao.getAllMarginConfigsSync(scope),
        otherIncomes = dao.getAllOtherIncomesSync(scope),
        creditRecords = dao.getAllCreditRecordsSync(scope),
        creditPayments = dao.getAllCreditPaymentsSync(scope),
      )
    return BackupJsonSerializer.serialize(payload)
  }

  suspend fun restoreBackupJson(jsonString: String) {
    requirePermission(MemberPermissions::canManageSettings, "You do not have permission to restore backups.")
    val scope = currentScope()
    val payload = BackupJsonSerializer.deserialize(jsonString)
    dao.restoreBackup(
      settings = payload.settings,
      tanks = payload.tanks,
      sales = payload.sales,
      deliveries = payload.deliveries,
      adjustments = payload.adjustments,
      expenses = payload.expenses,
      employees = payload.employees,
      closings = payload.closings,
      marginConfigs = payload.marginConfigs,
      otherIncomes = payload.otherIncomes,
      creditRecords = payload.creditRecords,
      creditPayments = payload.creditPayments,
      legacyTankTypesWithoutOpeningStock = payload.legacyTankTypesWithoutOpeningStock,
      scope = scope,
    )
    onLocalMutation()
  }

  suspend fun resetAllData() {
    requirePermission(MemberPermissions::canManageSettings, "You do not have permission to reset data.")
    val scope = currentScope()
    if (scope == LOCAL_WORKSPACE_SCOPE) {
      dao.resetAllData(LOCAL_WORKSPACE_SCOPE)
    } else {
      val (uid, name) = currentActor()
      val now = System.currentTimeMillis()
      dao.getAllSalesSync(scope).forEach {
        dao.deleteSaleAndRestoreStock(it, softDelete = true, deletedByUid = uid)
      }
      dao.getAllDeliveriesSync(scope).forEach {
        dao.deleteDeliveryAndRevertStock(it, softDelete = true, deletedByUid = uid)
      }
      dao.getAllAdjustmentsSync(scope).forEach {
        dao.updateAdjustmentRow(
          it.copy(
            isDeleted = true,
            syncState = SyncState.PENDING_DELETE,
            deletedAtMillis = now,
            deletedByUid = uid,
            clientUpdatedAtMillis = now,
            updatedByUid = uid,
            updatedByName = name,
          )
        )
      }
      dao.getAllExpensesSync(scope).forEach {
        dao.updateExpense(
          it.copy(
            isDeleted = true,
            syncState = SyncState.PENDING_DELETE,
            deletedAtMillis = now,
            deletedByUid = uid,
            clientUpdatedAtMillis = now,
            updatedByUid = uid,
            updatedByName = name,
          )
        )
      }
      dao.getAllEmployeesSync(scope).forEach {
        dao.updateEmployee(
          it.copy(
            isDeleted = true,
            syncState = SyncState.PENDING_DELETE,
            deletedAtMillis = now,
            deletedByUid = uid,
            clientUpdatedAtMillis = now,
            updatedByUid = uid,
            updatedByName = name,
          )
        )
      }
      dao.getAllDailyClosingsSync(scope).forEach {
        dao.upsertDailyClosing(
          it.copy(
            isDeleted = true,
            syncState = SyncState.PENDING_DELETE,
            deletedAtMillis = now,
            deletedByUid = uid,
            clientUpdatedAtMillis = now,
            updatedByUid = uid,
            updatedByName = name,
          )
        )
      }
      dao.getAllMarginConfigsSync(scope).forEach {
        dao.updateMarginConfig(
          it.copy(
            isDeleted = true,
            syncState = SyncState.PENDING_DELETE,
            deletedAtMillis = now,
            deletedByUid = uid,
            clientUpdatedAtMillis = now,
            updatedByUid = uid,
            updatedByName = name,
          )
        )
      }
      dao.getAllOtherIncomesSync(scope).forEach {
        dao.updateOtherIncome(
          it.copy(
            isDeleted = true,
            syncState = SyncState.PENDING_DELETE,
            deletedAtMillis = now,
            deletedByUid = uid,
            clientUpdatedAtMillis = now,
            updatedByUid = uid,
            updatedByName = name,
          )
        )
      }
      dao.getAllCreditRecordsSync(scope).forEach {
        dao.softDeleteCreditRecordCascade(it.id, deletedByUid = uid, actorName = name)
      }
      FuelType.entries.forEach { ft ->
        val existingTank = dao.getTankSync(ft, scope) ?: defaultTank(ft, scope)
        dao.updateTankConfigAndRecalculate(
          fuelType = ft,
          capacityLitres = existingTank.capacityLitres,
          openingStockLitres = 0.0,
          lowStockLimitLitres = existingTank.lowStockLimitLitres,
          defaultPricePerLitre = existingTank.defaultPricePerLitre,
          fallbackTank = defaultTank(ft, scope),
          scope = scope,
          syncState = SyncState.PENDING_UPLOAD,
          actorUid = uid,
          actorName = name,
        )
      }
      onLocalMutation()
    }
  }

  fun buildReportCsv(report: PumpReportData, settings: AppSettingsEntity): String {
    val c = FormatUtils.INR_SYMBOL
    val profit = report.profitSummary
    val sb = StringBuilder()
    sb.appendLine("Section,Metric,Value,Formatted / Details")
    sb.appendLine("Station,Name,${FormatUtils.csvEscape(settings.stationName)},")
    sb.appendLine("Report,Period,${FormatUtils.csvEscape(report.period.displayName)},")
    sb.appendLine(
      "Report,Range,${FormatUtils.csvEscape("${DateTimeUtils.formatDate(report.startMillis)} to ${DateTimeUtils.formatDate(report.endMillis)}")},"
    )
    sb.appendLine(
      "Sales,Petrol Sold (L),${FormatUtils.formatLitresNumber(report.petrolLitresSold)},${FormatUtils.csvEscape(FormatUtils.formatLitres(report.petrolLitresSold))}"
    )
    sb.appendLine(
      "Sales,Petrol Amount ($c),${report.petrolSalesAmount},${FormatUtils.csvEscape(FormatUtils.formatCurrency(report.petrolSalesAmount, c))}"
    )
    sb.appendLine(
      "Sales,Diesel Sold (L),${FormatUtils.formatLitresNumber(report.dieselLitresSold)},${FormatUtils.csvEscape(FormatUtils.formatLitres(report.dieselLitresSold))}"
    )
    sb.appendLine(
      "Sales,Diesel Amount ($c),${report.dieselSalesAmount},${FormatUtils.csvEscape(FormatUtils.formatCurrency(report.dieselSalesAmount, c))}"
    )
    sb.appendLine(
      "Sales,Total Fuel Sold (L),${FormatUtils.formatLitresNumber(report.totalLitresSold)},${FormatUtils.csvEscape(FormatUtils.formatLitres(report.totalLitresSold))}"
    )
    sb.appendLine(
      "Sales,Total Sales Amount ($c),${report.totalSalesAmount},${FormatUtils.csvEscape(FormatUtils.formatCurrency(report.totalSalesAmount, c))}"
    )
    sb.appendLine(
      "Payments,Cash ($c),${report.paymentSummary.cashAmount},${FormatUtils.csvEscape(FormatUtils.formatCurrency(report.paymentSummary.cashAmount, c))}"
    )
    sb.appendLine(
      "Payments,UPI ($c),${report.paymentSummary.upiAmount},${FormatUtils.csvEscape(FormatUtils.formatCurrency(report.paymentSummary.upiAmount, c))}"
    )
    sb.appendLine(
      "Payments,Card ($c),${report.paymentSummary.cardAmount},${FormatUtils.csvEscape(FormatUtils.formatCurrency(report.paymentSummary.cardAmount, c))}"
    )
    sb.appendLine(
      "Payments,Credit ($c),${report.paymentSummary.creditAmount},${FormatUtils.csvEscape(FormatUtils.formatCurrency(report.paymentSummary.creditAmount, c))}"
    )
    sb.appendLine(
      "Expenses,Total Expenses ($c),${report.totalExpensesAmount},${FormatUtils.csvEscape(FormatUtils.formatCurrency(report.totalExpensesAmount, c))}"
    )
    report.expensesByCategory.forEach { cat ->
      sb.appendLine(
        "Expense Category,${FormatUtils.csvEscape(cat.category)},${cat.amount},${FormatUtils.csvEscape("${FormatUtils.formatCurrency(cat.amount, c)} (${cat.count} entries)")}"
      )
    }
    sb.appendLine(
      "Deliveries,Total Received (L),${FormatUtils.formatLitresNumber(report.totalDeliveriesLitres)},${FormatUtils.csvEscape(FormatUtils.formatLitres(report.totalDeliveriesLitres))}"
    )
    sb.appendLine(
      "Deliveries,Total Purchase ($c),${report.totalDeliveriesPurchaseAmount},${FormatUtils.csvEscape(FormatUtils.formatCurrency(report.totalDeliveriesPurchaseAmount, c))}"
    )
    sb.appendLine(
      "Stock,Petrol Remaining (L),${FormatUtils.formatLitresNumber(report.petrolTank.currentStockLitres)},${FormatUtils.csvEscape(FormatUtils.formatLitres(report.petrolTank.currentStockLitres))}"
    )
    sb.appendLine(
      "Stock,Diesel Remaining (L),${FormatUtils.formatLitresNumber(report.dieselTank.currentStockLitres)},${FormatUtils.csvEscape(FormatUtils.formatLitres(report.dieselTank.currentStockLitres))}"
    )

    val petrolStock = report.fuelStockSummary.petrol
    val dieselStock = report.fuelStockSummary.diesel
    listOf(
        "Opening Stock (L)" to (petrolStock.openingStockLitres to dieselStock.openingStockLitres),
        "Total Received (L)" to (petrolStock.totalReceivedLitres to dieselStock.totalReceivedLitres),
        "Total Sold (L)" to (petrolStock.totalSoldLitres to dieselStock.totalSoldLitres),
      )
      .forEach { (metricLabel, pair) ->
        sb.appendLine(
          "Fuel Stock Summary,Petrol $metricLabel,${FormatUtils.formatLitresNumber(pair.first)},${FormatUtils.csvEscape(FormatUtils.formatLitres(pair.first))}"
        )
        sb.appendLine(
          "Fuel Stock Summary,Diesel $metricLabel,${FormatUtils.formatLitresNumber(pair.second)},${FormatUtils.csvEscape(FormatUtils.formatLitres(pair.second))}"
        )
      }
    if (
      kotlin.math.abs(petrolStock.adjustmentsLitres) > 0.001 ||
        kotlin.math.abs(dieselStock.adjustmentsLitres) > 0.001
    ) {
      sb.appendLine(
        "Fuel Stock Summary,Petrol Dip Adjustments (L),${FormatUtils.formatLitresNumber(petrolStock.adjustmentsLitres)},${FormatUtils.csvEscape(FormatUtils.formatLitres(petrolStock.adjustmentsLitres))}"
      )
      sb.appendLine(
        "Fuel Stock Summary,Diesel Dip Adjustments (L),${FormatUtils.formatLitresNumber(dieselStock.adjustmentsLitres)},${FormatUtils.csvEscape(FormatUtils.formatLitres(dieselStock.adjustmentsLitres))}"
      )
    }
    sb.appendLine(
      "Fuel Stock Summary,Petrol Closing Stock (L),${FormatUtils.formatLitresNumber(petrolStock.closingStockLitres)},${FormatUtils.csvEscape("${FormatUtils.formatLitres(petrolStock.closingStockLitres)} (Opening + Received - Sold)")}"
    )
    sb.appendLine(
      "Fuel Stock Summary,Diesel Closing Stock (L),${FormatUtils.formatLitresNumber(dieselStock.closingStockLitres)},${FormatUtils.csvEscape("${FormatUtils.formatLitres(dieselStock.closingStockLitres)} (Opening + Received - Sold)")}"
    )

    // Estimated Profit Summary (always included even when ₹0)
    sb.appendLine(
      "Estimated Profit Summary,Petrol Litres Sold (L),${FormatUtils.formatLitresNumber(profit.petrolLitresSold)},${FormatUtils.csvEscape("Avg Margin ${FormatUtils.formatMarginRate(profit.petrolEffectiveAverageMargin)}")}"
    )
    sb.appendLine(
      "Estimated Profit Summary,Petrol Margin ($c/L),${profit.petrolEffectiveAverageMargin},${FormatUtils.csvEscape(FormatUtils.formatMarginRate(profit.petrolEffectiveAverageMargin))}"
    )
    sb.appendLine(
      "Estimated Profit Summary,Petrol Earnings ($c),${profit.petrolEarnings},${FormatUtils.csvEscape(FormatUtils.formatCurrency(profit.petrolEarnings, c))}"
    )
    sb.appendLine(
      "Estimated Profit Summary,Diesel Litres Sold (L),${FormatUtils.formatLitresNumber(profit.dieselLitresSold)},${FormatUtils.csvEscape("Avg Margin ${FormatUtils.formatMarginRate(profit.dieselEffectiveAverageMargin)}")}"
    )
    sb.appendLine(
      "Estimated Profit Summary,Diesel Margin ($c/L),${profit.dieselEffectiveAverageMargin},${FormatUtils.csvEscape(FormatUtils.formatMarginRate(profit.dieselEffectiveAverageMargin))}"
    )
    sb.appendLine(
      "Estimated Profit Summary,Diesel Earnings ($c),${profit.dieselEarnings},${FormatUtils.csvEscape(FormatUtils.formatCurrency(profit.dieselEarnings, c))}"
    )
    sb.appendLine(
      "Estimated Profit Summary,Total Fuel Earnings ($c),${profit.totalFuelEarnings},${FormatUtils.csvEscape("${FormatUtils.formatCurrency(profit.totalFuelEarnings, c)} (Petrol + Diesel Earnings)")}"
    )
    sb.appendLine(
      "Estimated Profit Summary,Other Income ($c),${profit.otherIncome},${FormatUtils.csvEscape("${FormatUtils.formatCurrency(profit.otherIncome, c)} (${profit.otherIncomeEntries.size} entries)")}"
    )
    sb.appendLine(
      "Estimated Profit Summary,Total Expenses ($c),${profit.totalExpenses},${FormatUtils.csvEscape(FormatUtils.formatCurrency(profit.totalExpenses, c))}"
    )
    sb.appendLine(
      "Estimated Profit Summary,Estimated Net Earnings ($c),${profit.estimatedNetEarnings},${FormatUtils.csvEscape("${FormatUtils.formatCurrency(profit.estimatedNetEarnings, c)} (Fuel Earnings + Other Income - Expenses)")}"
    )

    profit.otherIncomeEntries.forEach { entry ->
      sb.appendLine(
        "Other Income Breakdown,${FormatUtils.csvEscape("${DateTimeUtils.formatDate(entry.dateMillis)} - ${entry.source}")},${entry.amount},${FormatUtils.csvEscape(FormatUtils.formatCurrency(entry.amount, c) + if (entry.note.isNotBlank()) " | ${entry.note}" else "")}"
      )
    }

    profit.marginHistory.forEach { cfg ->
      sb.appendLine(
        "Dealer Margin Schedule,${FormatUtils.csvEscape("Effective ${DateTimeUtils.formatDate(cfg.effectiveFromMillis)}")},${FormatUtils.csvEscape("Petrol ${FormatUtils.formatMarginRate(cfg.petrolMarginPerLitre)} | Diesel ${FormatUtils.formatMarginRate(cfg.dieselMarginPerLitre)}")},${FormatUtils.csvEscape(cfg.note.ifBlank { "—" })}"
      )
    }

    if (profit.dailyRows.isNotEmpty()) {
      sb.appendLine("")
      sb.appendLine(
        "Daily Profit Breakdown,Date,Petrol Litres (L),Petrol Margin ($c/L),Petrol Earnings ($c),Diesel Litres (L),Diesel Margin ($c/L),Diesel Earnings ($c),Total Fuel Earnings ($c),Other Income ($c),Expenses ($c),Estimated Net Earnings ($c)"
      )
      profit.dailyRows.forEach { row ->
        sb.appendLine(
          listOf(
              "Daily Profit",
              FormatUtils.csvEscape(DateTimeUtils.formatDate(row.dateMillis)),
              FormatUtils.formatLitresNumber(row.petrolLitresSold),
              row.petrolMarginPerLitre.toString(),
              row.petrolEarnings.toString(),
              FormatUtils.formatLitresNumber(row.dieselLitresSold),
              row.dieselMarginPerLitre.toString(),
              row.dieselEarnings.toString(),
              row.totalFuelEarnings.toString(),
              row.otherIncome.toString(),
              row.expenses.toString(),
              row.estimatedNetEarnings.toString(),
            )
            .joinToString(",")
        )
      }
      sb.appendLine(
        listOf(
            "Daily Profit Total",
            "TOTAL",
            FormatUtils.formatLitresNumber(profit.petrolLitresSold),
            FormatUtils.csvEscape(FormatUtils.formatMarginRate(profit.petrolEffectiveAverageMargin)),
            profit.petrolEarnings.toString(),
            FormatUtils.formatLitresNumber(profit.dieselLitresSold),
            FormatUtils.csvEscape(FormatUtils.formatMarginRate(profit.dieselEffectiveAverageMargin)),
            profit.dieselEarnings.toString(),
            profit.totalFuelEarnings.toString(),
            profit.otherIncome.toString(),
            profit.totalExpenses.toString(),
            profit.estimatedNetEarnings.toString(),
          )
          .joinToString(",")
      )
    }

    return sb.toString()
  }

  fun buildReportShareText(report: PumpReportData, settings: AppSettingsEntity): String {
    val c = FormatUtils.INR_SYMBOL
    val profit = report.profitSummary
    return buildString {
      appendLine("${settings.stationName} - ${report.period.displayName} Report")
      appendLine(
        "Period: ${DateTimeUtils.formatDate(report.startMillis)} - ${DateTimeUtils.formatDate(report.endMillis)}"
      )
      appendLine("--------------------------------")
      appendLine(
        "Petrol Sales: ${FormatUtils.formatLitres(report.petrolLitresSold)} | ${FormatUtils.formatCurrency(report.petrolSalesAmount, c)}"
      )
      appendLine(
        "Diesel Sales: ${FormatUtils.formatLitres(report.dieselLitresSold)} | ${FormatUtils.formatCurrency(report.dieselSalesAmount, c)}"
      )
      appendLine(
        "Total Fuel Sold: ${FormatUtils.formatLitres(report.totalLitresSold)}"
      )
      appendLine(
        "Total Sales: ${FormatUtils.formatCurrency(report.totalSalesAmount, c)} (${report.salesCount} entries)"
      )
      appendLine("--------------------------------")
      appendLine("Estimated Profit Summary:")
      appendLine("  Petrol Earnings: ${FormatUtils.formatCurrency(profit.petrolEarnings, c)}")
      appendLine("  Diesel Earnings: ${FormatUtils.formatCurrency(profit.dieselEarnings, c)}")
      appendLine("  Total Fuel Earnings: ${FormatUtils.formatCurrency(profit.totalFuelEarnings, c)}")
      appendLine("  Other Income: ${FormatUtils.formatCurrency(profit.otherIncome, c)}")
      appendLine("  Total Expenses: ${FormatUtils.formatCurrency(profit.totalExpenses, c)}")
      appendLine(
        "  Estimated Net Earnings: ${FormatUtils.formatCurrency(profit.estimatedNetEarnings, c)}"
      )
      appendLine("--------------------------------")
      appendLine("Payment Mix:")
      appendLine("  Cash: ${FormatUtils.formatCurrency(report.paymentSummary.cashAmount, c)}")
      appendLine("  UPI: ${FormatUtils.formatCurrency(report.paymentSummary.upiAmount, c)}")
      appendLine("  Card: ${FormatUtils.formatCurrency(report.paymentSummary.cardAmount, c)}")
      appendLine("  Credit: ${FormatUtils.formatCurrency(report.paymentSummary.creditAmount, c)}")
      appendLine("--------------------------------")
      appendLine(
        "Total Expenses: ${FormatUtils.formatCurrency(report.totalExpensesAmount, c)} (${report.expensesCount} entries)"
      )
      appendLine(
        "Fuel Deliveries: ${FormatUtils.formatLitres(report.totalDeliveriesLitres)} | ${FormatUtils.formatCurrency(report.totalDeliveriesPurchaseAmount, c)}"
      )
      appendLine("--------------------------------")
      val petrolStock = report.fuelStockSummary.petrol
      val dieselStock = report.fuelStockSummary.diesel
      appendLine("Fuel Stock Summary:")
      appendLine(
        "  Petrol -> Opening: ${FormatUtils.formatLitres(petrolStock.openingStockLitres)} | Received: +${FormatUtils.formatLitres(petrolStock.totalReceivedLitres)} | Sold: -${FormatUtils.formatLitres(petrolStock.totalSoldLitres)} | Closing: ${FormatUtils.formatLitres(petrolStock.closingStockLitres)}"
      )
      appendLine(
        "  Diesel -> Opening: ${FormatUtils.formatLitres(dieselStock.openingStockLitres)} | Received: +${FormatUtils.formatLitres(dieselStock.totalReceivedLitres)} | Sold: -${FormatUtils.formatLitres(dieselStock.totalSoldLitres)} | Closing: ${FormatUtils.formatLitres(dieselStock.closingStockLitres)}"
      )
    }
  }

  fun buildDailyClosingShareText(
    summary: DailyClosingSummary,
    settings: AppSettingsEntity,
  ): String {
    val c = FormatUtils.INR_SYMBOL
    return buildString {
      appendLine("${settings.stationName} - Daily Closing (${DateTimeUtils.formatDate(summary.dateMillis)})")
      appendLine("--------------------------------")
      appendLine("PETROL STOCK:")
      appendLine(
        "  Opening: ${FormatUtils.formatLitres(summary.petrolOpening)} | Received: +${FormatUtils.formatLitres(summary.petrolReceived)} | Sold: -${FormatUtils.formatLitres(summary.petrolSold)} | Closing: ${FormatUtils.formatLitres(summary.petrolClosing)}"
      )
      appendLine("DIESEL STOCK:")
      appendLine(
        "  Opening: ${FormatUtils.formatLitres(summary.dieselOpening)} | Received: +${FormatUtils.formatLitres(summary.dieselReceived)} | Sold: -${FormatUtils.formatLitres(summary.dieselSold)} | Closing: ${FormatUtils.formatLitres(summary.dieselClosing)}"
      )
      appendLine("--------------------------------")
      appendLine("Total Sales: ${FormatUtils.formatCurrency(summary.totalSalesAmount, c)}")
      appendLine("  Cash: ${FormatUtils.formatCurrency(summary.paymentSummary.cashAmount, c)}")
      appendLine("  UPI: ${FormatUtils.formatCurrency(summary.paymentSummary.upiAmount, c)}")
      appendLine("  Card: ${FormatUtils.formatCurrency(summary.paymentSummary.cardAmount, c)}")
      appendLine("  Credit: ${FormatUtils.formatCurrency(summary.paymentSummary.creditAmount, c)}")
      appendLine("Total Expenses: ${FormatUtils.formatCurrency(summary.totalExpenses, c)}")
      appendLine("Cash Balance: ${FormatUtils.formatCurrency(summary.netCashBalance, c)}")
    }
  }

  private data class UnifiedPeriodStock(
    val openingAtPeriodStart: Double,
    val receivedInPeriod: Double,
    val soldInPeriod: Double,
    val adjustedInPeriod: Double,
    val closingAtPeriodEnd: Double,
    val totalReceivedAll: Double,
    val totalSoldAll: Double,
    val totalAdjustedAll: Double,
  )

  /**
   * Single unified stock calculation source used across Dashboard, Stock, Daily Closing,
   * Reports, CSV, Excel, and PDF exports:
   * - Opening Stock for any period = Day-1 setup Opening Stock + net prior movements
   *   (equals previous day/period Closing Stock automatically).
   * - Closing Stock = Opening Stock + Total Received − Total Sold (+ Dip Adjustments).
   */
  private fun calculateUnifiedPeriodStock(
    tank: FuelTankEntity,
    periodStart: Long,
    periodEnd: Long,
    sales: List<FuelSaleEntity>,
    deliveries: List<FuelDeliveryEntity>,
    adjustments: List<StockAdjustmentEntity>,
  ): UnifiedPeriodStock {
    val type = tank.fuelType

    var receivedBefore = 0.0
    var receivedInPeriod = 0.0
    var totalReceivedAll = 0.0
    for (delivery in deliveries) {
      if (delivery.fuelType == type) {
        totalReceivedAll += delivery.litresReceived
        when {
          delivery.timestampMillis < periodStart -> receivedBefore += delivery.litresReceived
          delivery.timestampMillis <= periodEnd -> receivedInPeriod += delivery.litresReceived
        }
      }
    }

    var soldBefore = 0.0
    var soldInPeriod = 0.0
    var totalSoldAll = 0.0
    for (sale in sales) {
      if (sale.fuelType == type) {
        totalSoldAll += sale.litresSold
        when {
          sale.timestampMillis < periodStart -> soldBefore += sale.litresSold
          sale.timestampMillis <= periodEnd -> soldInPeriod += sale.litresSold
        }
      }
    }

    var adjustedBefore = 0.0
    var adjustedInPeriod = 0.0
    var totalAdjustedAll = 0.0
    for (adj in adjustments) {
      if (adj.fuelType == type) {
        totalAdjustedAll += adj.deltaLitres
        when {
          adj.timestampMillis < periodStart -> adjustedBefore += adj.deltaLitres
          adj.timestampMillis <= periodEnd -> adjustedInPeriod += adj.deltaLitres
        }
      }
    }

    val openingAtPeriodStart = tank.openingStockLitres + receivedBefore - soldBefore + adjustedBefore
    val closingAtPeriodEnd =
      openingAtPeriodStart + receivedInPeriod - soldInPeriod + adjustedInPeriod

    return UnifiedPeriodStock(
      openingAtPeriodStart = openingAtPeriodStart,
      receivedInPeriod = receivedInPeriod,
      soldInPeriod = soldInPeriod,
      adjustedInPeriod = adjustedInPeriod,
      closingAtPeriodEnd = closingAtPeriodEnd,
      totalReceivedAll = totalReceivedAll,
      totalSoldAll = totalSoldAll,
      totalAdjustedAll = totalAdjustedAll,
    )
  }

  private fun buildTankSummaryForDay(
    tank: FuelTankEntity,
    dayStart: Long,
    dayEnd: Long,
    sales: List<FuelSaleEntity>,
    deliveries: List<FuelDeliveryEntity>,
    adjustments: List<StockAdjustmentEntity>,
  ): TankSummary {
    val calc =
      calculateUnifiedPeriodStock(
        tank = tank,
        periodStart = dayStart,
        periodEnd = dayEnd,
        sales = sales,
        deliveries = deliveries,
        adjustments = adjustments,
      )

    return TankSummary(
      fuelType = tank.fuelType,
      capacityLitres = tank.capacityLitres,
      baseOpeningStockLitres = tank.openingStockLitres,
      currentStockLitres = calc.closingAtPeriodEnd,
      totalReceivedLitres = calc.totalReceivedAll,
      totalSoldLitres = calc.totalSoldAll,
      totalAdjustedLitres = calc.totalAdjustedAll,
      openingStockToday = calc.openingAtPeriodStart,
      receivedToday = calc.receivedInPeriod,
      soldToday = calc.soldInPeriod,
      adjustmentsToday = calc.adjustedInPeriod,
      lowStockLimitLitres = tank.lowStockLimitLitres,
      defaultPricePerLitre = tank.defaultPricePerLitre,
    )
  }

  private fun computeFuelStockReportSummary(
    tanks: List<FuelTankEntity>,
    periodStart: Long,
    periodEnd: Long,
    sales: List<FuelSaleEntity>,
    deliveries: List<FuelDeliveryEntity>,
    adjustments: List<StockAdjustmentEntity>,
  ): FuelStockReportSummary {
    val petrolTank = tanks.find { it.fuelType == FuelType.PETROL } ?: defaultTank(FuelType.PETROL)
    val dieselTank = tanks.find { it.fuelType == FuelType.DIESEL } ?: defaultTank(FuelType.DIESEL)
    return FuelStockReportSummary(
      petrol =
        computePeriodStockDetail(
          tank = petrolTank,
          periodStart = periodStart,
          periodEnd = periodEnd,
          sales = sales,
          deliveries = deliveries,
          adjustments = adjustments,
        ),
      diesel =
        computePeriodStockDetail(
          tank = dieselTank,
          periodStart = periodStart,
          periodEnd = periodEnd,
          sales = sales,
          deliveries = deliveries,
          adjustments = adjustments,
        ),
    )
  }

  private fun computePeriodStockDetail(
    tank: FuelTankEntity,
    periodStart: Long,
    periodEnd: Long,
    sales: List<FuelSaleEntity>,
    deliveries: List<FuelDeliveryEntity>,
    adjustments: List<StockAdjustmentEntity>,
  ): FuelPeriodStockDetail {
    val calc =
      calculateUnifiedPeriodStock(
        tank = tank,
        periodStart = periodStart,
        periodEnd = periodEnd,
        sales = sales,
        deliveries = deliveries,
        adjustments = adjustments,
      )

    return FuelPeriodStockDetail(
      fuelType = tank.fuelType,
      openingStockLitres = calc.openingAtPeriodStart,
      totalReceivedLitres = calc.receivedInPeriod,
      totalSoldLitres = calc.soldInPeriod,
      adjustmentsLitres = calc.adjustedInPeriod,
      closingStockLitres = calc.closingAtPeriodEnd,
    )
  }

  private fun Double.coerceFiniteNonNegative(): Double = if (isFinite()) coerceAtLeast(0.0) else 0.0

  private fun Double.coerceFiniteAtLeast(min: Double): Double =
    if (isFinite()) coerceAtLeast(min) else min

  private fun FuelSaleEntity.sanitized(): FuelSaleEntity =
    copy(
      litresSold = litresSold.coerceFiniteNonNegative(),
      totalAmount = totalAmount.coerceFiniteNonNegative(),
      note = note.trim(),
    )

  private fun FuelDeliveryEntity.sanitized(): FuelDeliveryEntity =
    copy(
      litresReceived = litresReceived.coerceFiniteNonNegative(),
      purchaseAmount = purchaseAmount.coerceFiniteNonNegative(),
      note = note.trim(),
    )

  private fun ExpenseEntity.sanitized(): ExpenseEntity =
    copy(
      category = category.trim(),
      amount = amount.coerceFiniteNonNegative(),
      description = description.trim(),
    )

  private fun EmployeeEntity.sanitized(): EmployeeEntity =
    copy(
      name = name.trim(),
      phone = phone.trim(),
      role = role.trim(),
      salaryAmount = salaryAmount.coerceFiniteNonNegative(),
    )

  private fun OtherIncomeEntity.sanitized(): OtherIncomeEntity =
    copy(
      source = source.trim(),
      amount = amount.coerceFiniteNonNegative(),
      note = note.trim(),
    )

  private fun CreditRecordEntity.sanitized(): CreditRecordEntity =
    copy(
      personName = personName.trim(),
      phoneNumber = phoneNumber.trim(),
      creditAmount = creditAmount.coerceFiniteNonNegative(),
      description = description.trim(),
      customerKey = customerKey.trim(),
      billNumber = billNumber.trim(),
      fuelType = fuelType.trim().uppercase(),
      quantityLitres = quantityLitres.coerceFiniteNonNegative(),
      vehicleNumber = vehicleNumber.trim(),
      notes = notes.trim(),
    )

  private fun defaultTank(
    fuelType: FuelType,
    scope: String = LOCAL_WORKSPACE_SCOPE,
  ): FuelTankEntity {
    return if (fuelType == FuelType.PETROL) {
      FuelTankEntity(
        fuelType = FuelType.PETROL,
        capacityLitres = 20000.0,
        openingStockLitres = 0.0,
        currentStockLitres = 0.0,
        lowStockLimitLitres = 2000.0,
        defaultPricePerLitre = 0.0,
        lastUpdatedMillis = System.currentTimeMillis(),
        workspaceScope = scope,
      )
    } else {
      FuelTankEntity(
        fuelType = FuelType.DIESEL,
        capacityLitres = 30000.0,
        openingStockLitres = 0.0,
        currentStockLitres = 0.0,
        lowStockLimitLitres = 3000.0,
        defaultPricePerLitre = 0.0,
        lastUpdatedMillis = System.currentTimeMillis(),
        workspaceScope = scope,
      )
    }
  }

  private fun buildEmptyTankSummary(fuelType: FuelType): TankSummary {
    val tank = defaultTank(fuelType)
    return TankSummary(
      fuelType = fuelType,
      capacityLitres = tank.capacityLitres,
      baseOpeningStockLitres = 0.0,
      currentStockLitres = 0.0,
      totalReceivedLitres = 0.0,
      totalSoldLitres = 0.0,
      totalAdjustedLitres = 0.0,
      openingStockToday = 0.0,
      receivedToday = 0.0,
      soldToday = 0.0,
      adjustmentsToday = 0.0,
      lowStockLimitLitres = tank.lowStockLimitLitres,
      defaultPricePerLitre = 0.0,
    )
  }
}
