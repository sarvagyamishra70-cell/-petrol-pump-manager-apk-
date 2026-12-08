package com.example.data.model

data class TankSummary(
  val fuelType: FuelType,
  val capacityLitres: Double,
  val baseOpeningStockLitres: Double = 0.0,
  val currentStockLitres: Double,
  val totalReceivedLitres: Double = 0.0,
  val totalSoldLitres: Double = 0.0,
  val totalAdjustedLitres: Double = 0.0,
  val openingStockToday: Double = 0.0,
  val receivedToday: Double = 0.0,
  val soldToday: Double = 0.0,
  val adjustmentsToday: Double = 0.0,
  val lowStockLimitLitres: Double,
  val defaultPricePerLitre: Double,
) {
  val remainingLitres: Double
    get() = currentStockLitres

  val stockPercentage: Float
    get() =
      if (capacityLitres > 0.0) {
        (currentStockLitres / capacityLitres).toFloat().coerceIn(0f, 1f)
      } else {
        0f
      }

  val isLowStock: Boolean
    get() = currentStockLitres <= lowStockLimitLitres
}

data class PaymentSummary(
  val cashAmount: Double = 0.0,
  val upiAmount: Double = 0.0,
  val cardAmount: Double = 0.0,
  val creditAmount: Double = 0.0,
) {
  val totalAmount: Double
    get() = cashAmount + upiAmount + cardAmount + creditAmount
}

data class DashboardSummary(
  val settings: AppSettingsEntity,
  val petrolTank: TankSummary,
  val dieselTank: TankSummary,
  val todayPetrolSalesAmount: Double,
  val todayPetrolLitresSold: Double,
  val todayDieselSalesAmount: Double,
  val todayDieselLitresSold: Double,
  val todayTotalSalesAmount: Double,
  val todayTotalLitresSold: Double,
  val todayExpensesAmount: Double,
  val todayCashSalesAmount: Double,
  val todayCashExpensesAmount: Double,
  val todayCashBalance: Double,
  val todayPaymentSummary: PaymentSummary,
  val lowStockAlerts: List<TankSummary>,
  val recentSales: List<FuelSaleEntity>,
)

data class DailyClosingSummary(
  val dateKey: String,
  val dateMillis: Long,
  val petrolOpening: Double,
  val petrolReceived: Double,
  val petrolSold: Double,
  val petrolAdjusted: Double,
  val petrolClosing: Double,
  val dieselOpening: Double,
  val dieselReceived: Double,
  val dieselSold: Double,
  val dieselAdjusted: Double,
  val dieselClosing: Double,
  val petrolSalesAmount: Double,
  val dieselSalesAmount: Double,
  val totalSalesAmount: Double,
  val totalFuelSoldLitres: Double,
  val paymentSummary: PaymentSummary,
  val totalExpenses: Double,
  val cashExpenses: Double,
  val netCashBalance: Double,
  val savedClosing: DailyClosingEntity?,
)

data class CategoryExpenseTotal(
  val category: String,
  val amount: Double,
  val count: Int,
)

data class FuelPeriodStockDetail(
  val fuelType: FuelType,
  val openingStockLitres: Double = 0.0,
  val totalReceivedLitres: Double = 0.0,
  val totalSoldLitres: Double = 0.0,
  val adjustmentsLitres: Double = 0.0,
  val closingStockLitres: Double = 0.0,
)

data class FuelStockReportSummary(
  val petrol: FuelPeriodStockDetail = FuelPeriodStockDetail(FuelType.PETROL),
  val diesel: FuelPeriodStockDetail = FuelPeriodStockDetail(FuelType.DIESEL),
)

data class PumpReportData(
  val period: ReportPeriod,
  val startMillis: Long,
  val endMillis: Long,
  val petrolLitresSold: Double,
  val petrolSalesAmount: Double,
  val dieselLitresSold: Double,
  val dieselSalesAmount: Double,
  val totalLitresSold: Double,
  val totalSalesAmount: Double,
  val salesCount: Int,
  val totalExpensesAmount: Double,
  val expensesCount: Int,
  val expensesByCategory: List<CategoryExpenseTotal>,
  val deliveries: List<FuelDeliveryEntity>,
  val totalDeliveriesLitres: Double,
  val totalDeliveriesPurchaseAmount: Double,
  val paymentSummary: PaymentSummary,
  val petrolTank: TankSummary,
  val dieselTank: TankSummary,
  val profitSummary: ProfitCalculatorSummary,
  val fuelStockSummary: FuelStockReportSummary = FuelStockReportSummary(),
)

data class DailyProfitRow(
  val dateKey: String,
  val dateMillis: Long,
  val petrolLitresSold: Double,
  val petrolMarginPerLitre: Double,
  val petrolEarnings: Double,
  val dieselLitresSold: Double,
  val dieselMarginPerLitre: Double,
  val dieselEarnings: Double,
  val totalFuelEarnings: Double,
  val otherIncome: Double,
  val expenses: Double,
  val estimatedNetEarnings: Double,
)

data class ProfitCalculatorSummary(
  val filter: ProfitPeriodFilter,
  val startMillis: Long,
  val endMillis: Long,
  val petrolLitresSold: Double,
  val petrolEarnings: Double,
  val dieselLitresSold: Double,
  val dieselEarnings: Double,
  val totalFuelEarnings: Double,
  val otherIncome: Double,
  val totalExpenses: Double,
  val estimatedNetEarnings: Double,
  val activePetrolMarginPerLitre: Double,
  val activeDieselMarginPerLitre: Double,
  val activeMarginEffectiveDateKey: String?,
  val petrolEffectiveAverageMargin: Double,
  val dieselEffectiveAverageMargin: Double,
  val hasMultipleMarginRatesInPeriod: Boolean,
  val hasAnyConfiguredMargin: Boolean,
  val dailyRows: List<DailyProfitRow>,
  val otherIncomeEntries: List<OtherIncomeEntity>,
  val marginHistory: List<FuelMarginEntity>,
  val fuelStockSummary: FuelStockReportSummary = FuelStockReportSummary(),
)

data class CreditRecordWithHistory(
  val record: CreditRecordEntity,
  val payments: List<CreditPaymentEntity>,
  val amountPaid: Double,
  val remainingAmount: Double,
  val status: CreditStatus,
)

data class CreditPaymentHistoryItem(
  val payment: CreditPaymentEntity,
  val personName: String,
  val phoneNumber: String,
  val originalCreditAmount: Double,
)

data class PersonCreditSummary(
  val customerKey: String,
  val personName: String,
  val phoneNumber: String,
  val totalCreditAmount: Double,
  val totalPaidAmount: Double,
  val totalRemainingAmount: Double,
  val bills: List<CreditRecordWithHistory>,
)

fun resolveCreditCustomerKey(record: CreditRecordEntity): String {
  val explicit = record.customerKey.trim()
  if (explicit.isNotEmpty()) return explicit
  val phoneDigits = record.phoneNumber.filter { it.isDigit() }
  if (phoneDigits.length >= 10) {
    return "phone_${phoneDigits.takeLast(10)}"
  }
  val normalizedName = record.personName.trim().lowercase().replace(Regex("\\s+"), " ")
  return if (normalizedName.isNotEmpty()) "name_$normalizedName" else "rec_${record.id}"
}

data class CreditDashboardSummary(
  val totalCreditGiven: Double = 0.0,
  val totalPaymentsReceived: Double = 0.0,
  val totalRemainingPending: Double = 0.0,
  val totalRecordsCount: Int = 0,
  val pendingCount: Int = 0,
  val partiallyPaidCount: Int = 0,
  val paidCount: Int = 0,
  val records: List<CreditRecordWithHistory> = emptyList(),
  val allPaymentHistory: List<CreditPaymentHistoryItem> = emptyList(),
  val personSummaries: Map<String, PersonCreditSummary> = emptyMap(),
)
