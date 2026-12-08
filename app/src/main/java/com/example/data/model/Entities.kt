package com.example.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

const val LOCAL_WORKSPACE_SCOPE = "LOCAL"

fun newSyncId(): String = UUID.randomUUID().toString()

fun tankDocSyncId(workspaceScope: String, fuelType: FuelType): String =
  "${workspaceScope}_${fuelType.name}"

fun dailyClosingDocSyncId(workspaceScope: String, dateKey: String): String =
  "${workspaceScope}_${dateKey}"

fun marginDocSyncId(workspaceScope: String, effectiveDateKey: String): String =
  "${workspaceScope}_${effectiveDateKey}"

@Entity(
  tableName = "fuel_tanks",
  indices =
    [
      Index(value = ["workspaceScope", "fuelType"], unique = true),
      Index(value = ["workspaceScope", "syncId"], unique = true),
    ],
)
data class FuelTankEntity(
  val fuelType: FuelType,
  val capacityLitres: Double,
  val openingStockLitres: Double = 0.0,
  val currentStockLitres: Double,
  val lowStockLimitLitres: Double,
  val defaultPricePerLitre: Double,
  val lastUpdatedMillis: Long,
  val workspaceScope: String = LOCAL_WORKSPACE_SCOPE,
  @PrimaryKey val syncId: String = tankDocSyncId(workspaceScope, fuelType),
  val syncState: SyncState = SyncState.LOCAL_ONLY,
  val isDeleted: Boolean = false,
  val clientCreatedAtMillis: Long = lastUpdatedMillis,
  val clientUpdatedAtMillis: Long = lastUpdatedMillis,
  val serverUpdatedAtMillis: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val syncErrorMessage: String? = null,
)

@Entity(
  tableName = "fuel_sales",
  indices = [Index(value = ["workspaceScope", "syncId"], unique = true)],
)
data class FuelSaleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val fuelType: FuelType,
  val litresSold: Double,
  val totalAmount: Double,
  val paymentMethod: PaymentMethod,
  val timestampMillis: Long,
  val note: String = "",
  val workspaceScope: String = LOCAL_WORKSPACE_SCOPE,
  val syncId: String = newSyncId(),
  val syncState: SyncState = SyncState.LOCAL_ONLY,
  val isDeleted: Boolean = false,
  val clientCreatedAtMillis: Long = timestampMillis,
  val clientUpdatedAtMillis: Long = timestampMillis,
  val serverUpdatedAtMillis: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val syncErrorMessage: String? = null,
)

@Entity(
  tableName = "fuel_deliveries",
  indices = [Index(value = ["workspaceScope", "syncId"], unique = true)],
)
data class FuelDeliveryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val fuelType: FuelType,
  val litresReceived: Double,
  val purchaseAmount: Double,
  val timestampMillis: Long,
  val note: String = "",
  val workspaceScope: String = LOCAL_WORKSPACE_SCOPE,
  val syncId: String = newSyncId(),
  val syncState: SyncState = SyncState.LOCAL_ONLY,
  val isDeleted: Boolean = false,
  val clientCreatedAtMillis: Long = timestampMillis,
  val clientUpdatedAtMillis: Long = timestampMillis,
  val serverUpdatedAtMillis: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val syncErrorMessage: String? = null,
)

@Entity(
  tableName = "stock_adjustments",
  indices = [Index(value = ["workspaceScope", "syncId"], unique = true)],
)
data class StockAdjustmentEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val fuelType: FuelType,
  val previousStockLitres: Double,
  val newStockLitres: Double,
  val deltaLitres: Double,
  val timestampMillis: Long,
  val reason: String = "",
  val workspaceScope: String = LOCAL_WORKSPACE_SCOPE,
  val syncId: String = newSyncId(),
  val syncState: SyncState = SyncState.LOCAL_ONLY,
  val isDeleted: Boolean = false,
  val clientCreatedAtMillis: Long = timestampMillis,
  val clientUpdatedAtMillis: Long = timestampMillis,
  val serverUpdatedAtMillis: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val syncErrorMessage: String? = null,
)

@Entity(
  tableName = "expenses",
  indices = [Index(value = ["workspaceScope", "syncId"], unique = true)],
)
data class ExpenseEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val category: String,
  val amount: Double,
  val paymentMethod: PaymentMethod,
  val dateMillis: Long,
  val description: String = "",
  val workspaceScope: String = LOCAL_WORKSPACE_SCOPE,
  val syncId: String = newSyncId(),
  val syncState: SyncState = SyncState.LOCAL_ONLY,
  val isDeleted: Boolean = false,
  val clientCreatedAtMillis: Long = dateMillis,
  val clientUpdatedAtMillis: Long = dateMillis,
  val serverUpdatedAtMillis: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val syncErrorMessage: String? = null,
)

@Entity(
  tableName = "employees",
  indices = [Index(value = ["workspaceScope", "syncId"], unique = true)],
)
data class EmployeeEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val phone: String,
  val role: String,
  val salaryAmount: Double,
  val salaryCycle: String = "Monthly",
  val status: EmployeeStatus = EmployeeStatus.ACTIVE,
  val joinedDateMillis: Long = System.currentTimeMillis(),
  val photoPath: String = "",
  val workspaceScope: String = LOCAL_WORKSPACE_SCOPE,
  val syncId: String = newSyncId(),
  val syncState: SyncState = SyncState.LOCAL_ONLY,
  val isDeleted: Boolean = false,
  val clientCreatedAtMillis: Long = joinedDateMillis,
  val clientUpdatedAtMillis: Long = joinedDateMillis,
  val serverUpdatedAtMillis: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val syncErrorMessage: String? = null,
)

@Entity(
  tableName = "daily_closings",
  indices =
    [
      Index(value = ["workspaceScope", "dateKey"], unique = true),
      Index(value = ["workspaceScope", "syncId"], unique = true),
    ],
)
data class DailyClosingEntity(
  val dateKey: String,
  val dateMillis: Long,
  val petrolOpening: Double,
  val petrolReceived: Double,
  val petrolSold: Double,
  val petrolClosing: Double,
  val dieselOpening: Double,
  val dieselReceived: Double,
  val dieselSold: Double,
  val dieselClosing: Double,
  val totalSalesAmount: Double,
  val cashSales: Double,
  val upiSales: Double,
  val cardSales: Double,
  val creditSales: Double,
  val totalExpenses: Double,
  val closedAtMillis: Long,
  val note: String = "",
  val workspaceScope: String = LOCAL_WORKSPACE_SCOPE,
  @PrimaryKey val syncId: String = dailyClosingDocSyncId(workspaceScope, dateKey),
  val syncState: SyncState = SyncState.LOCAL_ONLY,
  val isDeleted: Boolean = false,
  val clientCreatedAtMillis: Long = closedAtMillis,
  val clientUpdatedAtMillis: Long = closedAtMillis,
  val serverUpdatedAtMillis: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val syncErrorMessage: String? = null,
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
  @PrimaryKey val id: Int = 1,
  val stationName: String = "My Petrol Pump",
  val currencySymbol: String = "₹",
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val setupCompleted: Boolean = false,
)

@Entity(tableName = "workspace_configs")
data class WorkspaceConfigEntity(
  @PrimaryKey val workspaceScope: String,
  val stationName: String = "My Petrol Pump",
  val setupCompleted: Boolean = false,
  val lastSyncAtMillis: Long = 0L,
  val initialSyncCompleted: Boolean = false,
  val localMigrationPromptDismissed: Boolean = false,
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "fuel_margin_configs",
  indices =
    [
      Index(value = ["workspaceScope", "effectiveDateKey"], unique = true),
      Index(value = ["workspaceScope", "syncId"], unique = true),
    ],
)
data class FuelMarginEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val effectiveDateKey: String,
  val effectiveFromMillis: Long,
  val petrolMarginPerLitre: Double,
  val dieselMarginPerLitre: Double,
  val updatedAtMillis: Long = System.currentTimeMillis(),
  val note: String = "",
  val workspaceScope: String = LOCAL_WORKSPACE_SCOPE,
  val syncId: String = marginDocSyncId(workspaceScope, effectiveDateKey),
  val syncState: SyncState = SyncState.LOCAL_ONLY,
  val isDeleted: Boolean = false,
  val clientCreatedAtMillis: Long = updatedAtMillis,
  val clientUpdatedAtMillis: Long = updatedAtMillis,
  val serverUpdatedAtMillis: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val syncErrorMessage: String? = null,
)

@Entity(
  tableName = "other_incomes",
  indices = [Index(value = ["workspaceScope", "syncId"], unique = true)],
)
data class OtherIncomeEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val source: String,
  val amount: Double,
  val dateMillis: Long,
  val note: String = "",
  val workspaceScope: String = LOCAL_WORKSPACE_SCOPE,
  val syncId: String = newSyncId(),
  val syncState: SyncState = SyncState.LOCAL_ONLY,
  val isDeleted: Boolean = false,
  val clientCreatedAtMillis: Long = dateMillis,
  val clientUpdatedAtMillis: Long = dateMillis,
  val serverUpdatedAtMillis: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val syncErrorMessage: String? = null,
)

@Entity(
  tableName = "credit_records",
  indices = [Index(value = ["workspaceScope", "syncId"], unique = true)],
)
data class CreditRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val personName: String,
  val phoneNumber: String = "",
  val creditAmount: Double,
  val creditDateMillis: Long,
  val description: String = "",
  val customerKey: String = "",
  val billNumber: String = "",
  val fuelType: String = "",
  val quantityLitres: Double = 0.0,
  val vehicleNumber: String = "",
  val notes: String = "",
  val createdAtMillis: Long = System.currentTimeMillis(),
  val workspaceScope: String = LOCAL_WORKSPACE_SCOPE,
  val syncId: String = newSyncId(),
  val syncState: SyncState = SyncState.LOCAL_ONLY,
  val isDeleted: Boolean = false,
  val clientCreatedAtMillis: Long = createdAtMillis,
  val clientUpdatedAtMillis: Long = createdAtMillis,
  val serverUpdatedAtMillis: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val syncErrorMessage: String? = null,
) {
  fun displayBillId(): String =
    billNumber.ifBlank {
      if (id > 0L) "CR-${id.toString().padStart(4, '0')}"
      else "CR-${syncId.take(6).uppercase()}"
    }
}

@Entity(
  tableName = "credit_payments",
  foreignKeys =
    [
      ForeignKey(
        entity = CreditRecordEntity::class,
        parentColumns = ["id"],
        childColumns = ["creditRecordId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices =
    [
      Index(value = ["creditRecordId"]),
      Index(value = ["workspaceScope", "syncId"], unique = true),
    ],
)
data class CreditPaymentEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val creditRecordId: Long,
  val amountPaid: Double,
  val paymentDateMillis: Long,
  val note: String = "",
  val creditSyncId: String = "",
  val workspaceScope: String = LOCAL_WORKSPACE_SCOPE,
  val syncId: String = newSyncId(),
  val syncState: SyncState = SyncState.LOCAL_ONLY,
  val isDeleted: Boolean = false,
  val clientCreatedAtMillis: Long = paymentDateMillis,
  val clientUpdatedAtMillis: Long = paymentDateMillis,
  val serverUpdatedAtMillis: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val syncErrorMessage: String? = null,
)
