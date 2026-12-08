package com.example.data.model

enum class FuelType(val displayName: String, val shortCode: String) {
  PETROL("Petrol", "PTR"),
  DIESEL("Diesel", "DSL"),
}

enum class PaymentMethod(val displayName: String) {
  CASH("Cash"),
  UPI("UPI"),
  CARD("Card"),
  CREDIT("Credit"),
}

enum class EmployeeStatus(val displayName: String) {
  ACTIVE("Active"),
  ON_LEAVE("On Leave"),
  INACTIVE("Inactive"),
}

enum class ThemeMode(val displayName: String) {
  SYSTEM("System Default"),
  LIGHT("Light"),
  DARK("Dark"),
}

enum class ReportPeriod(val displayName: String) {
  DAILY("Daily"),
  WEEKLY("Weekly"),
  MONTHLY("Monthly"),
  CUSTOM("Custom"),
}

enum class ProfitPeriodFilter(val displayName: String) {
  TODAY("Today"),
  YESTERDAY("Yesterday"),
  THIS_WEEK("This Week"),
  THIS_MONTH("This Month"),
  CUSTOM("Custom"),
}

enum class CreditStatus(val displayName: String) {
  PENDING("Pending"),
  PARTIALLY_PAID("Partially Paid"),
  PAID("Paid"),
}

enum class SyncState(val displayName: String) {
  LOCAL_ONLY("Local Only"),
  PENDING_UPLOAD("Pending Sync"),
  PENDING_DELETE("Pending Delete"),
  SYNCED("Synced"),
  ERROR("Sync Error"),
}
