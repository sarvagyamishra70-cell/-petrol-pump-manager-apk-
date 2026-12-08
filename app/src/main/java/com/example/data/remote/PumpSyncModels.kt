package com.example.data.remote

import androidx.annotation.Keep
import com.example.data.model.CreditPaymentEntity
import com.example.data.model.CreditRecordEntity
import com.example.data.model.DailyClosingEntity
import com.example.data.model.EmployeeEntity
import com.example.data.model.EmployeeStatus
import com.example.data.model.ExpenseEntity
import com.example.data.model.FuelDeliveryEntity
import com.example.data.model.FuelMarginEntity
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelTankEntity
import com.example.data.model.FuelType
import com.example.data.model.OtherIncomeEntity
import com.example.data.model.PaymentMethod
import com.example.data.model.StockAdjustmentEntity
import com.example.data.model.SyncState
import com.example.data.model.dailyClosingDocSyncId
import com.example.data.model.marginDocSyncId
import com.example.data.model.tankDocSyncId
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SyncHealth(val displayName: String) {
  OFFLINE_LOCAL("Offline Local Mode"),
  SYNCED("Synced"),
  SYNCING("Syncing…"),
  PENDING("Pending Sync"),
  OFFLINE("Offline"),
  ERROR("Sync Attention Needed"),
}

data class SyncStatusUiState(
  val isCloudWorkspace: Boolean = false,
  val pumpId: String? = null,
  val pumpName: String? = null,
  val health: SyncHealth = SyncHealth.OFFLINE_LOCAL,
  val pendingCount: Int = 0,
  val errorCount: Int = 0,
  val lastSyncAtMillis: Long = 0L,
  val isInitialSyncInProgress: Boolean = false,
  val isOnline: Boolean = true,
  val isFromCache: Boolean = false,
  val statusMessage: String? = null,
  val lastErrorMessage: String? = null,
  val unlinkedLocalRecordCount: Int = 0,
  val showLocalMigrationPrompt: Boolean = false,
  val isMigratingLocalData: Boolean = false,
)

@Keep
@IgnoreExtraProperties
data class RemoteTankConfigDoc(
  val syncId: String = "",
  val pumpId: String = "",
  val fuelType: String = FuelType.PETROL.name,
  val capacityLitres: Double = 20000.0,
  val openingStockLitres: Double = 0.0,
  val lowStockLimitLitres: Double = 2000.0,
  val defaultPricePerLitre: Double = 0.0,
  val lastUpdatedMillis: Long = 0L,
  val deleted: Boolean = false,
  val clientCreatedAt: Long = 0L,
  val clientUpdatedAt: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toEntity(pumpScope: String): FuelTankEntity {
    val parsedFuel = FuelType.entries.firstOrNull { it.name == fuelType } ?: FuelType.PETROL
    val serverMs = updatedAt?.toDate()?.time ?: lastUpdatedMillis
    return FuelTankEntity(
      fuelType = parsedFuel,
      capacityLitres = capacityLitres.coerceAtLeast(1.0),
      openingStockLitres = openingStockLitres.coerceAtLeast(0.0),
      currentStockLitres = openingStockLitres.coerceAtLeast(0.0),
      lowStockLimitLitres = lowStockLimitLitres.coerceAtLeast(0.0),
      defaultPricePerLitre = defaultPricePerLitre.coerceAtLeast(0.0),
      lastUpdatedMillis = if (lastUpdatedMillis > 0L) lastUpdatedMillis else serverMs,
      workspaceScope = pumpScope,
      syncId = syncId.ifBlank { tankDocSyncId(pumpScope, parsedFuel) },
      syncState = SyncState.SYNCED,
      isDeleted = deleted,
      clientCreatedAtMillis = clientCreatedAt,
      clientUpdatedAtMillis = clientUpdatedAt,
      serverUpdatedAtMillis = serverMs,
      createdByUid = createdByUid,
      createdByName = createdByName,
      updatedByUid = updatedByUid,
      updatedByName = updatedByName,
    )
  }
}

@Keep
@IgnoreExtraProperties
data class RemoteStockSummaryDoc(
  val pumpId: String = "",
  val fuelType: String = FuelType.PETROL.name,
  val openingStockLitres: Double = 0.0,
  val totalReceivedLitres: Double = 0.0,
  val totalSoldLitres: Double = 0.0,
  val totalAdjustedLitres: Double = 0.0,
  val currentStockLitres: Double = 0.0,
  val lastEventSyncId: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RemoteFuelSaleDoc(
  val syncId: String = "",
  val pumpId: String = "",
  val fuelType: String = FuelType.PETROL.name,
  val litresSold: Double = 0.0,
  val totalAmount: Double = 0.0,
  val paymentMethod: String = PaymentMethod.CASH.name,
  val timestampMillis: Long = 0L,
  val note: String = "",
  val deleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val clientCreatedAt: Long = 0L,
  val clientUpdatedAt: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toEntity(pumpScope: String): FuelSaleEntity {
    val parsedFuel = FuelType.entries.firstOrNull { it.name == fuelType } ?: FuelType.PETROL
    val parsedPay = PaymentMethod.entries.firstOrNull { it.name == paymentMethod } ?: PaymentMethod.CASH
    val serverMs = updatedAt?.toDate()?.time ?: clientUpdatedAt
    return FuelSaleEntity(
      id = 0L,
      fuelType = parsedFuel,
      litresSold = litresSold.coerceAtLeast(0.0),
      totalAmount = totalAmount.coerceAtLeast(0.0),
      paymentMethod = parsedPay,
      timestampMillis = timestampMillis,
      note = note,
      workspaceScope = pumpScope,
      syncId = syncId,
      syncState = SyncState.SYNCED,
      isDeleted = deleted,
      clientCreatedAtMillis = clientCreatedAt,
      clientUpdatedAtMillis = clientUpdatedAt,
      serverUpdatedAtMillis = serverMs,
      createdByUid = createdByUid,
      createdByName = createdByName,
      updatedByUid = updatedByUid,
      updatedByName = updatedByName,
      deletedAtMillis = deletedAtMillis,
      deletedByUid = deletedByUid,
    )
  }
}

@Keep
@IgnoreExtraProperties
data class RemoteFuelDeliveryDoc(
  val syncId: String = "",
  val pumpId: String = "",
  val fuelType: String = FuelType.PETROL.name,
  val litresReceived: Double = 0.0,
  val purchaseAmount: Double = 0.0,
  val timestampMillis: Long = 0L,
  val note: String = "",
  val deleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val clientCreatedAt: Long = 0L,
  val clientUpdatedAt: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toEntity(pumpScope: String): FuelDeliveryEntity {
    val parsedFuel = FuelType.entries.firstOrNull { it.name == fuelType } ?: FuelType.PETROL
    val serverMs = updatedAt?.toDate()?.time ?: clientUpdatedAt
    return FuelDeliveryEntity(
      id = 0L,
      fuelType = parsedFuel,
      litresReceived = litresReceived.coerceAtLeast(0.0),
      purchaseAmount = purchaseAmount.coerceAtLeast(0.0),
      timestampMillis = timestampMillis,
      note = note,
      workspaceScope = pumpScope,
      syncId = syncId,
      syncState = SyncState.SYNCED,
      isDeleted = deleted,
      clientCreatedAtMillis = clientCreatedAt,
      clientUpdatedAtMillis = clientUpdatedAt,
      serverUpdatedAtMillis = serverMs,
      createdByUid = createdByUid,
      createdByName = createdByName,
      updatedByUid = updatedByUid,
      updatedByName = updatedByName,
      deletedAtMillis = deletedAtMillis,
      deletedByUid = deletedByUid,
    )
  }
}

@Keep
@IgnoreExtraProperties
data class RemoteStockAdjustmentDoc(
  val syncId: String = "",
  val pumpId: String = "",
  val fuelType: String = FuelType.PETROL.name,
  val previousStockLitres: Double = 0.0,
  val newStockLitres: Double = 0.0,
  val deltaLitres: Double = 0.0,
  val timestampMillis: Long = 0L,
  val reason: String = "",
  val deleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val clientCreatedAt: Long = 0L,
  val clientUpdatedAt: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toEntity(pumpScope: String): StockAdjustmentEntity {
    val parsedFuel = FuelType.entries.firstOrNull { it.name == fuelType } ?: FuelType.PETROL
    val serverMs = updatedAt?.toDate()?.time ?: clientUpdatedAt
    return StockAdjustmentEntity(
      id = 0L,
      fuelType = parsedFuel,
      previousStockLitres = previousStockLitres,
      newStockLitres = newStockLitres.coerceAtLeast(0.0),
      deltaLitres = deltaLitres,
      timestampMillis = timestampMillis,
      reason = reason,
      workspaceScope = pumpScope,
      syncId = syncId,
      syncState = SyncState.SYNCED,
      isDeleted = deleted,
      clientCreatedAtMillis = clientCreatedAt,
      clientUpdatedAtMillis = clientUpdatedAt,
      serverUpdatedAtMillis = serverMs,
      createdByUid = createdByUid,
      createdByName = createdByName,
      updatedByUid = updatedByUid,
      updatedByName = updatedByName,
      deletedAtMillis = deletedAtMillis,
      deletedByUid = deletedByUid,
    )
  }
}

@Keep
@IgnoreExtraProperties
data class RemoteExpenseDoc(
  val syncId: String = "",
  val pumpId: String = "",
  val category: String = "",
  val amount: Double = 0.0,
  val paymentMethod: String = PaymentMethod.CASH.name,
  val dateMillis: Long = 0L,
  val description: String = "",
  val deleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val clientCreatedAt: Long = 0L,
  val clientUpdatedAt: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toEntity(pumpScope: String): ExpenseEntity {
    val parsedPay = PaymentMethod.entries.firstOrNull { it.name == paymentMethod } ?: PaymentMethod.CASH
    val serverMs = updatedAt?.toDate()?.time ?: clientUpdatedAt
    return ExpenseEntity(
      id = 0L,
      category = category,
      amount = amount.coerceAtLeast(0.0),
      paymentMethod = parsedPay,
      dateMillis = dateMillis,
      description = description,
      workspaceScope = pumpScope,
      syncId = syncId,
      syncState = SyncState.SYNCED,
      isDeleted = deleted,
      clientCreatedAtMillis = clientCreatedAt,
      clientUpdatedAtMillis = clientUpdatedAt,
      serverUpdatedAtMillis = serverMs,
      createdByUid = createdByUid,
      createdByName = createdByName,
      updatedByUid = updatedByUid,
      updatedByName = updatedByName,
      deletedAtMillis = deletedAtMillis,
      deletedByUid = deletedByUid,
    )
  }
}

@Keep
@IgnoreExtraProperties
data class RemoteCreditRecordDoc(
  val syncId: String = "",
  val pumpId: String = "",
  val personName: String = "",
  val phoneNumber: String = "",
  val creditAmount: Double = 0.0,
  val creditDateMillis: Long = 0L,
  val description: String = "",
  val customerKey: String = "",
  val billNumber: String = "",
  val fuelType: String = "",
  val quantityLitres: Double = 0.0,
  val vehicleNumber: String = "",
  val notes: String = "",
  val createdAtMillis: Long = 0L,
  val deleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val clientCreatedAt: Long = 0L,
  val clientUpdatedAt: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toEntity(pumpScope: String): CreditRecordEntity {
    val serverMs = updatedAt?.toDate()?.time ?: clientUpdatedAt
    return CreditRecordEntity(
      id = 0L,
      personName = personName,
      phoneNumber = phoneNumber,
      creditAmount = creditAmount.coerceAtLeast(0.0),
      creditDateMillis = creditDateMillis,
      description = description,
      customerKey = customerKey,
      billNumber = billNumber,
      fuelType = fuelType,
      quantityLitres = quantityLitres.coerceAtLeast(0.0),
      vehicleNumber = vehicleNumber,
      notes = notes,
      createdAtMillis = createdAtMillis,
      workspaceScope = pumpScope,
      syncId = syncId,
      syncState = SyncState.SYNCED,
      isDeleted = deleted,
      clientCreatedAtMillis = clientCreatedAt,
      clientUpdatedAtMillis = clientUpdatedAt,
      serverUpdatedAtMillis = serverMs,
      createdByUid = createdByUid,
      createdByName = createdByName,
      updatedByUid = updatedByUid,
      updatedByName = updatedByName,
      deletedAtMillis = deletedAtMillis,
      deletedByUid = deletedByUid,
    )
  }
}

@Keep
@IgnoreExtraProperties
data class RemoteCreditPaymentDoc(
  val syncId: String = "",
  val pumpId: String = "",
  val creditSyncId: String = "",
  val amountPaid: Double = 0.0,
  val paymentDateMillis: Long = 0L,
  val note: String = "",
  val deleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val clientCreatedAt: Long = 0L,
  val clientUpdatedAt: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toEntity(pumpScope: String): CreditPaymentEntity {
    val serverMs = updatedAt?.toDate()?.time ?: clientUpdatedAt
    return CreditPaymentEntity(
      id = 0L,
      creditRecordId = 0L,
      amountPaid = amountPaid.coerceAtLeast(0.0),
      paymentDateMillis = paymentDateMillis,
      note = note,
      creditSyncId = creditSyncId,
      workspaceScope = pumpScope,
      syncId = syncId,
      syncState = SyncState.SYNCED,
      isDeleted = deleted,
      clientCreatedAtMillis = clientCreatedAt,
      clientUpdatedAtMillis = clientUpdatedAt,
      serverUpdatedAtMillis = serverMs,
      createdByUid = createdByUid,
      createdByName = createdByName,
      updatedByUid = updatedByUid,
      updatedByName = updatedByName,
      deletedAtMillis = deletedAtMillis,
      deletedByUid = deletedByUid,
    )
  }
}

@Keep
@IgnoreExtraProperties
data class RemoteEmployeeDoc(
  val syncId: String = "",
  val pumpId: String = "",
  val name: String = "",
  val phone: String = "",
  val role: String = "",
  val salaryAmount: Double = 0.0,
  val salaryCycle: String = "Monthly",
  val status: String = EmployeeStatus.ACTIVE.name,
  val joinedDateMillis: Long = 0L,
  val deleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val clientCreatedAt: Long = 0L,
  val clientUpdatedAt: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toEntity(pumpScope: String): EmployeeEntity {
    val parsedStatus =
      EmployeeStatus.entries.firstOrNull { it.name == status } ?: EmployeeStatus.ACTIVE
    val serverMs = updatedAt?.toDate()?.time ?: clientUpdatedAt
    return EmployeeEntity(
      id = 0L,
      name = name,
      phone = phone,
      role = role,
      salaryAmount = salaryAmount.coerceAtLeast(0.0),
      salaryCycle = salaryCycle.ifBlank { "Monthly" },
      status = parsedStatus,
      joinedDateMillis = joinedDateMillis,
      photoPath = "", // Local-only photo path is preserved by FuelDeskDao.applyRemoteEmployee
      workspaceScope = pumpScope,
      syncId = syncId,
      syncState = SyncState.SYNCED,
      isDeleted = deleted,
      clientCreatedAtMillis = clientCreatedAt,
      clientUpdatedAtMillis = clientUpdatedAt,
      serverUpdatedAtMillis = serverMs,
      createdByUid = createdByUid,
      createdByName = createdByName,
      updatedByUid = updatedByUid,
      updatedByName = updatedByName,
      deletedAtMillis = deletedAtMillis,
      deletedByUid = deletedByUid,
    )
  }
}

@Keep
@IgnoreExtraProperties
data class RemoteDailyClosingDoc(
  val syncId: String = "",
  val pumpId: String = "",
  val dateKey: String = "",
  val dateMillis: Long = 0L,
  val petrolOpening: Double = 0.0,
  val petrolReceived: Double = 0.0,
  val petrolSold: Double = 0.0,
  val petrolClosing: Double = 0.0,
  val dieselOpening: Double = 0.0,
  val dieselReceived: Double = 0.0,
  val dieselSold: Double = 0.0,
  val dieselClosing: Double = 0.0,
  val totalSalesAmount: Double = 0.0,
  val cashSales: Double = 0.0,
  val upiSales: Double = 0.0,
  val cardSales: Double = 0.0,
  val creditSales: Double = 0.0,
  val totalExpenses: Double = 0.0,
  val closedAtMillis: Long = 0L,
  val note: String = "",
  val deleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val clientCreatedAt: Long = 0L,
  val clientUpdatedAt: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toEntity(pumpScope: String): DailyClosingEntity {
    val serverMs = updatedAt?.toDate()?.time ?: clientUpdatedAt
    return DailyClosingEntity(
      dateKey = dateKey,
      dateMillis = dateMillis,
      petrolOpening = petrolOpening,
      petrolReceived = petrolReceived,
      petrolSold = petrolSold,
      petrolClosing = petrolClosing,
      dieselOpening = dieselOpening,
      dieselReceived = dieselReceived,
      dieselSold = dieselSold,
      dieselClosing = dieselClosing,
      totalSalesAmount = totalSalesAmount.coerceAtLeast(0.0),
      cashSales = cashSales.coerceAtLeast(0.0),
      upiSales = upiSales.coerceAtLeast(0.0),
      cardSales = cardSales.coerceAtLeast(0.0),
      creditSales = creditSales.coerceAtLeast(0.0),
      totalExpenses = totalExpenses.coerceAtLeast(0.0),
      closedAtMillis = closedAtMillis,
      note = note,
      workspaceScope = pumpScope,
      syncId = syncId.ifBlank { dailyClosingDocSyncId(pumpScope, dateKey) },
      syncState = SyncState.SYNCED,
      isDeleted = deleted,
      clientCreatedAtMillis = clientCreatedAt,
      clientUpdatedAtMillis = clientUpdatedAt,
      serverUpdatedAtMillis = serverMs,
      createdByUid = createdByUid,
      createdByName = createdByName,
      updatedByUid = updatedByUid,
      updatedByName = updatedByName,
      deletedAtMillis = deletedAtMillis,
      deletedByUid = deletedByUid,
    )
  }
}

@Keep
@IgnoreExtraProperties
data class RemoteMarginConfigDoc(
  val syncId: String = "",
  val pumpId: String = "",
  val effectiveDateKey: String = "",
  val effectiveFromMillis: Long = 0L,
  val petrolMarginPerLitre: Double = 0.0,
  val dieselMarginPerLitre: Double = 0.0,
  val updatedAtMillis: Long = 0L,
  val note: String = "",
  val deleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val clientCreatedAt: Long = 0L,
  val clientUpdatedAt: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toEntity(pumpScope: String): FuelMarginEntity {
    val serverMs = updatedAt?.toDate()?.time ?: clientUpdatedAt
    return FuelMarginEntity(
      id = 0L,
      effectiveDateKey = effectiveDateKey,
      effectiveFromMillis = effectiveFromMillis,
      petrolMarginPerLitre = petrolMarginPerLitre.coerceAtLeast(0.0),
      dieselMarginPerLitre = dieselMarginPerLitre.coerceAtLeast(0.0),
      updatedAtMillis = updatedAtMillis,
      note = note,
      workspaceScope = pumpScope,
      syncId = syncId.ifBlank { marginDocSyncId(pumpScope, effectiveDateKey) },
      syncState = SyncState.SYNCED,
      isDeleted = deleted,
      clientCreatedAtMillis = clientCreatedAt,
      clientUpdatedAtMillis = clientUpdatedAt,
      serverUpdatedAtMillis = serverMs,
      createdByUid = createdByUid,
      createdByName = createdByName,
      updatedByUid = updatedByUid,
      updatedByName = updatedByName,
      deletedAtMillis = deletedAtMillis,
      deletedByUid = deletedByUid,
    )
  }
}

@Keep
@IgnoreExtraProperties
data class RemoteOtherIncomeDoc(
  val syncId: String = "",
  val pumpId: String = "",
  val source: String = "",
  val amount: Double = 0.0,
  val dateMillis: Long = 0L,
  val note: String = "",
  val deleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  val deletedByUid: String? = null,
  val clientCreatedAt: Long = 0L,
  val clientUpdatedAt: Long = 0L,
  val createdByUid: String = "",
  val createdByName: String = "",
  val updatedByUid: String = "",
  val updatedByName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun toEntity(pumpScope: String): OtherIncomeEntity {
    val serverMs = updatedAt?.toDate()?.time ?: clientUpdatedAt
    return OtherIncomeEntity(
      id = 0L,
      source = source,
      amount = amount.coerceAtLeast(0.0),
      dateMillis = dateMillis,
      note = note,
      workspaceScope = pumpScope,
      syncId = syncId,
      syncState = SyncState.SYNCED,
      isDeleted = deleted,
      clientCreatedAtMillis = clientCreatedAt,
      clientUpdatedAtMillis = clientUpdatedAt,
      serverUpdatedAtMillis = serverMs,
      createdByUid = createdByUid,
      createdByName = createdByName,
      updatedByUid = updatedByUid,
      updatedByName = updatedByName,
      deletedAtMillis = deletedAtMillis,
      deletedByUid = deletedByUid,
    )
  }
}

data class RemotePumpSnapshotBatch(
  val fromCache: Boolean = false,
  val tankConfigs: List<RemoteTankConfigDoc>? = null,
  val stockSummaries: List<RemoteStockSummaryDoc>? = null,
  val sales: List<RemoteFuelSaleDoc>? = null,
  val deliveries: List<RemoteFuelDeliveryDoc>? = null,
  val adjustments: List<RemoteStockAdjustmentDoc>? = null,
  val expenses: List<RemoteExpenseDoc>? = null,
  val creditRecords: List<RemoteCreditRecordDoc>? = null,
  val creditPayments: List<RemoteCreditPaymentDoc>? = null,
  val employees: List<RemoteEmployeeDoc>? = null,
  val dailyClosings: List<RemoteDailyClosingDoc>? = null,
  val marginConfigs: List<RemoteMarginConfigDoc>? = null,
  val otherIncomes: List<RemoteOtherIncomeDoc>? = null,
  val error: Throwable? = null,
)

data class RemotePumpFullDownload(
  val tankConfigs: List<RemoteTankConfigDoc> = emptyList(),
  val stockSummaries: List<RemoteStockSummaryDoc> = emptyList(),
  val sales: List<RemoteFuelSaleDoc> = emptyList(),
  val deliveries: List<RemoteFuelDeliveryDoc> = emptyList(),
  val adjustments: List<RemoteStockAdjustmentDoc> = emptyList(),
  val expenses: List<RemoteExpenseDoc> = emptyList(),
  val creditRecords: List<RemoteCreditRecordDoc> = emptyList(),
  val creditPayments: List<RemoteCreditPaymentDoc> = emptyList(),
  val employees: List<RemoteEmployeeDoc> = emptyList(),
  val dailyClosings: List<RemoteDailyClosingDoc> = emptyList(),
  val marginConfigs: List<RemoteMarginConfigDoc> = emptyList(),
  val otherIncomes: List<RemoteOtherIncomeDoc> = emptyList(),
)

object PumpSyncPayloads {
  private fun safeName(rawName: String): String =
    rawName.trim().ifEmpty { "Pump Member" }.take(120)

  private fun safeNote(rawNote: String): String = rawNote.trim().take(500)

  private fun appendEnvelope(
    map: MutableMap<String, Any>,
    syncId: String,
    pumpId: String,
    deleted: Boolean,
    deletedAtMillis: Long?,
    deletedByUid: String?,
    clientCreatedAt: Long,
    clientUpdatedAt: Long,
    createdByUid: String,
    createdByName: String,
    updatedByUid: String,
    updatedByName: String,
    existingCreatedAt: Timestamp?,
  ) {
    map["syncId"] = syncId
    map["pumpId"] = pumpId
    map["deleted"] = deleted
    if (deleted) {
      map["deletedAtMillis"] = deletedAtMillis ?: clientUpdatedAt
      map["deletedByUid"] = (deletedByUid ?: updatedByUid).ifBlank { updatedByUid }
    }
    map["clientCreatedAt"] = clientCreatedAt.coerceAtLeast(0L)
    map["clientUpdatedAt"] = clientUpdatedAt.coerceAtLeast(0L)
    map["createdByUid"] = createdByUid
    map["createdByName"] = safeName(createdByName)
    map["updatedByUid"] = updatedByUid
    map["updatedByName"] = safeName(updatedByName)
    map["createdAt"] = existingCreatedAt ?: FieldValue.serverTimestamp()
    map["updatedAt"] = FieldValue.serverTimestamp()
  }

  fun tankConfigMap(
    pumpId: String,
    tank: FuelTankEntity,
    actorUid: String,
    actorName: String,
    existingCreatedByUid: String?,
    existingCreatedByName: String?,
    existingCreatedAt: Timestamp?,
    existingClientCreatedAt: Long?,
  ): Map<String, Any> = buildMap {
    put("fuelType", tank.fuelType.name)
    put("capacityLitres", tank.capacityLitres.coerceAtLeast(1.0))
    put("openingStockLitres", tank.openingStockLitres.coerceAtLeast(0.0))
    put("lowStockLimitLitres", tank.lowStockLimitLitres.coerceAtLeast(0.0))
    put("defaultPricePerLitre", tank.defaultPricePerLitre.coerceAtLeast(0.0))
    put("lastUpdatedMillis", tank.lastUpdatedMillis)
    appendEnvelope(
      map = this,
      syncId = "${pumpId}_${tank.fuelType.name}",
      pumpId = pumpId,
      deleted = false,
      deletedAtMillis = null,
      deletedByUid = null,
      clientCreatedAt = existingClientCreatedAt ?: tank.clientCreatedAtMillis.coerceAtLeast(0L),
      clientUpdatedAt = tank.clientUpdatedAtMillis.coerceAtLeast(0L),
      createdByUid = existingCreatedByUid?.ifBlank { null } ?: actorUid,
      createdByName = existingCreatedByName?.ifBlank { null } ?: actorName,
      updatedByUid = actorUid,
      updatedByName = actorName,
      existingCreatedAt = existingCreatedAt,
    )
  }

  fun stockSummaryMap(
    pumpId: String,
    fuelType: FuelType,
    openingStockLitres: Double,
    totalReceivedLitres: Double,
    totalSoldLitres: Double,
    totalAdjustedLitres: Double,
    lastEventSyncId: String,
    actorUid: String,
    actorName: String,
  ): Map<String, Any> {
    val cleanOpening = openingStockLitres.coerceAtLeast(0.0)
    val cleanReceived = totalReceivedLitres.coerceAtLeast(0.0)
    val cleanSold = totalSoldLitres.coerceAtLeast(0.0)
    val current = cleanOpening + cleanReceived - cleanSold + totalAdjustedLitres
    return mapOf(
      "pumpId" to pumpId,
      "fuelType" to fuelType.name,
      "openingStockLitres" to cleanOpening,
      "totalReceivedLitres" to cleanReceived,
      "totalSoldLitres" to cleanSold,
      "totalAdjustedLitres" to totalAdjustedLitres,
      "currentStockLitres" to current,
      "lastEventSyncId" to lastEventSyncId.take(128),
      "updatedByUid" to actorUid,
      "updatedByName" to safeName(actorName),
      "updatedAt" to FieldValue.serverTimestamp(),
    )
  }

  fun saleMap(
    pumpId: String,
    sale: FuelSaleEntity,
    actorUid: String,
    actorName: String,
    existingCreatedByUid: String?,
    existingCreatedByName: String?,
    existingCreatedAt: Timestamp?,
    existingClientCreatedAt: Long?,
  ): Map<String, Any> = buildMap {
    put("fuelType", sale.fuelType.name)
    put("litresSold", sale.litresSold.coerceAtLeast(0.0))
    put("totalAmount", sale.totalAmount.coerceAtLeast(0.0))
    put("paymentMethod", sale.paymentMethod.name)
    put("timestampMillis", sale.timestampMillis)
    put("note", safeNote(sale.note))
    appendEnvelope(
      map = this,
      syncId = sale.syncId,
      pumpId = pumpId,
      deleted = sale.isDeleted,
      deletedAtMillis = sale.deletedAtMillis,
      deletedByUid = sale.deletedByUid,
      clientCreatedAt = existingClientCreatedAt ?: sale.clientCreatedAtMillis,
      clientUpdatedAt = sale.clientUpdatedAtMillis,
      createdByUid = existingCreatedByUid?.ifBlank { null } ?: actorUid,
      createdByName = existingCreatedByName?.ifBlank { null } ?: actorName,
      updatedByUid = actorUid,
      updatedByName = actorName,
      existingCreatedAt = existingCreatedAt,
    )
  }

  fun deliveryMap(
    pumpId: String,
    delivery: FuelDeliveryEntity,
    actorUid: String,
    actorName: String,
    existingCreatedByUid: String?,
    existingCreatedByName: String?,
    existingCreatedAt: Timestamp?,
    existingClientCreatedAt: Long?,
  ): Map<String, Any> = buildMap {
    put("fuelType", delivery.fuelType.name)
    put("litresReceived", delivery.litresReceived.coerceAtLeast(0.0))
    put("purchaseAmount", delivery.purchaseAmount.coerceAtLeast(0.0))
    put("timestampMillis", delivery.timestampMillis)
    put("note", safeNote(delivery.note))
    appendEnvelope(
      map = this,
      syncId = delivery.syncId,
      pumpId = pumpId,
      deleted = delivery.isDeleted,
      deletedAtMillis = delivery.deletedAtMillis,
      deletedByUid = delivery.deletedByUid,
      clientCreatedAt = existingClientCreatedAt ?: delivery.clientCreatedAtMillis,
      clientUpdatedAt = delivery.clientUpdatedAtMillis,
      createdByUid = existingCreatedByUid?.ifBlank { null } ?: actorUid,
      createdByName = existingCreatedByName?.ifBlank { null } ?: actorName,
      updatedByUid = actorUid,
      updatedByName = actorName,
      existingCreatedAt = existingCreatedAt,
    )
  }

  fun adjustmentMap(
    pumpId: String,
    adjustment: StockAdjustmentEntity,
    actorUid: String,
    actorName: String,
    existingCreatedByUid: String?,
    existingCreatedByName: String?,
    existingCreatedAt: Timestamp?,
    existingClientCreatedAt: Long?,
  ): Map<String, Any> = buildMap {
    put("fuelType", adjustment.fuelType.name)
    put("previousStockLitres", adjustment.previousStockLitres)
    put("newStockLitres", adjustment.newStockLitres.coerceAtLeast(0.0))
    put("deltaLitres", adjustment.deltaLitres)
    put("timestampMillis", adjustment.timestampMillis)
    put("reason", safeNote(adjustment.reason))
    appendEnvelope(
      map = this,
      syncId = adjustment.syncId,
      pumpId = pumpId,
      deleted = adjustment.isDeleted,
      deletedAtMillis = adjustment.deletedAtMillis,
      deletedByUid = adjustment.deletedByUid,
      clientCreatedAt = existingClientCreatedAt ?: adjustment.clientCreatedAtMillis,
      clientUpdatedAt = adjustment.clientUpdatedAtMillis,
      createdByUid = existingCreatedByUid?.ifBlank { null } ?: actorUid,
      createdByName = existingCreatedByName?.ifBlank { null } ?: actorName,
      updatedByUid = actorUid,
      updatedByName = actorName,
      existingCreatedAt = existingCreatedAt,
    )
  }

  fun expenseMap(
    pumpId: String,
    expense: ExpenseEntity,
    actorUid: String,
    actorName: String,
    existingCreatedByUid: String?,
    existingCreatedByName: String?,
    existingCreatedAt: Timestamp?,
    existingClientCreatedAt: Long?,
  ): Map<String, Any> = buildMap {
    put("category", expense.category.trim().ifEmpty { "General" }.take(100))
    put("amount", expense.amount.coerceAtLeast(0.0))
    put("paymentMethod", expense.paymentMethod.name)
    put("dateMillis", expense.dateMillis)
    put("description", safeNote(expense.description))
    appendEnvelope(
      map = this,
      syncId = expense.syncId,
      pumpId = pumpId,
      deleted = expense.isDeleted,
      deletedAtMillis = expense.deletedAtMillis,
      deletedByUid = expense.deletedByUid,
      clientCreatedAt = existingClientCreatedAt ?: expense.clientCreatedAtMillis,
      clientUpdatedAt = expense.clientUpdatedAtMillis,
      createdByUid = existingCreatedByUid?.ifBlank { null } ?: actorUid,
      createdByName = existingCreatedByName?.ifBlank { null } ?: actorName,
      updatedByUid = actorUid,
      updatedByName = actorName,
      existingCreatedAt = existingCreatedAt,
    )
  }

  fun creditRecordMap(
    pumpId: String,
    record: CreditRecordEntity,
    actorUid: String,
    actorName: String,
    existingCreatedByUid: String?,
    existingCreatedByName: String?,
    existingCreatedAt: Timestamp?,
    existingClientCreatedAt: Long?,
  ): Map<String, Any> = buildMap {
    put("personName", record.personName.trim().ifEmpty { "Customer" }.take(120))
    put("phoneNumber", record.phoneNumber.trim().take(30))
    put("creditAmount", record.creditAmount.coerceAtLeast(0.0))
    put("creditDateMillis", record.creditDateMillis)
    put("description", safeNote(record.description))
    put("customerKey", record.customerKey.trim().take(120))
    put("billNumber", record.displayBillId().take(40))
    put("fuelType", record.fuelType.trim().take(30))
    put("quantityLitres", record.quantityLitres.coerceAtLeast(0.0))
    put("vehicleNumber", safeNote(record.vehicleNumber))
    put("notes", safeNote(record.notes))
    put("createdAtMillis", record.createdAtMillis)
    appendEnvelope(
      map = this,
      syncId = record.syncId,
      pumpId = pumpId,
      deleted = record.isDeleted,
      deletedAtMillis = record.deletedAtMillis,
      deletedByUid = record.deletedByUid,
      clientCreatedAt = existingClientCreatedAt ?: record.clientCreatedAtMillis,
      clientUpdatedAt = record.clientUpdatedAtMillis,
      createdByUid = existingCreatedByUid?.ifBlank { null } ?: actorUid,
      createdByName = existingCreatedByName?.ifBlank { null } ?: actorName,
      updatedByUid = actorUid,
      updatedByName = actorName,
      existingCreatedAt = existingCreatedAt,
    )
  }

  fun creditPaymentMap(
    pumpId: String,
    payment: CreditPaymentEntity,
    actorUid: String,
    actorName: String,
    existingCreatedByUid: String?,
    existingCreatedByName: String?,
    existingCreatedAt: Timestamp?,
    existingClientCreatedAt: Long?,
  ): Map<String, Any> = buildMap {
    put("creditSyncId", payment.creditSyncId)
    put("amountPaid", payment.amountPaid.coerceAtLeast(0.0))
    put("paymentDateMillis", payment.paymentDateMillis)
    put("note", safeNote(payment.note))
    appendEnvelope(
      map = this,
      syncId = payment.syncId,
      pumpId = pumpId,
      deleted = payment.isDeleted,
      deletedAtMillis = payment.deletedAtMillis,
      deletedByUid = payment.deletedByUid,
      clientCreatedAt = existingClientCreatedAt ?: payment.clientCreatedAtMillis,
      clientUpdatedAt = payment.clientUpdatedAtMillis,
      createdByUid = existingCreatedByUid?.ifBlank { null } ?: actorUid,
      createdByName = existingCreatedByName?.ifBlank { null } ?: actorName,
      updatedByUid = actorUid,
      updatedByName = actorName,
      existingCreatedAt = existingCreatedAt,
    )
  }

  fun employeeMap(
    pumpId: String,
    employee: EmployeeEntity,
    actorUid: String,
    actorName: String,
    existingCreatedByUid: String?,
    existingCreatedByName: String?,
    existingCreatedAt: Timestamp?,
    existingClientCreatedAt: Long?,
  ): Map<String, Any> = buildMap {
    // Strictly omit local photoPath — worker photos stay device-local!
    put("name", employee.name.trim().ifEmpty { "Staff Member" }.take(120))
    put("phone", employee.phone.trim().take(30))
    put("role", employee.role.trim().ifEmpty { "Staff" }.take(80))
    put("salaryAmount", employee.salaryAmount.coerceAtLeast(0.0))
    put("salaryCycle", employee.salaryCycle.trim().ifEmpty { "Monthly" }.take(40))
    put("status", employee.status.name)
    put("joinedDateMillis", employee.joinedDateMillis)
    appendEnvelope(
      map = this,
      syncId = employee.syncId,
      pumpId = pumpId,
      deleted = employee.isDeleted,
      deletedAtMillis = employee.deletedAtMillis,
      deletedByUid = employee.deletedByUid,
      clientCreatedAt = existingClientCreatedAt ?: employee.clientCreatedAtMillis,
      clientUpdatedAt = employee.clientUpdatedAtMillis,
      createdByUid = existingCreatedByUid?.ifBlank { null } ?: actorUid,
      createdByName = existingCreatedByName?.ifBlank { null } ?: actorName,
      updatedByUid = actorUid,
      updatedByName = actorName,
      existingCreatedAt = existingCreatedAt,
    )
  }

  fun dailyClosingMap(
    pumpId: String,
    closing: DailyClosingEntity,
    actorUid: String,
    actorName: String,
    existingCreatedByUid: String?,
    existingCreatedByName: String?,
    existingCreatedAt: Timestamp?,
    existingClientCreatedAt: Long?,
  ): Map<String, Any> = buildMap {
    put("dateKey", closing.dateKey)
    put("dateMillis", closing.dateMillis)
    put("petrolOpening", closing.petrolOpening)
    put("petrolReceived", closing.petrolReceived)
    put("petrolSold", closing.petrolSold)
    put("petrolClosing", closing.petrolClosing)
    put("dieselOpening", closing.dieselOpening)
    put("dieselReceived", closing.dieselReceived)
    put("dieselSold", closing.dieselSold)
    put("dieselClosing", closing.dieselClosing)
    put("totalSalesAmount", closing.totalSalesAmount.coerceAtLeast(0.0))
    put("cashSales", closing.cashSales.coerceAtLeast(0.0))
    put("upiSales", closing.upiSales.coerceAtLeast(0.0))
    put("cardSales", closing.cardSales.coerceAtLeast(0.0))
    put("creditSales", closing.creditSales.coerceAtLeast(0.0))
    put("totalExpenses", closing.totalExpenses.coerceAtLeast(0.0))
    put("closedAtMillis", closing.closedAtMillis)
    put("note", safeNote(closing.note))
    appendEnvelope(
      map = this,
      syncId = "${pumpId}_${closing.dateKey}",
      pumpId = pumpId,
      deleted = closing.isDeleted,
      deletedAtMillis = closing.deletedAtMillis,
      deletedByUid = closing.deletedByUid,
      clientCreatedAt = existingClientCreatedAt ?: closing.clientCreatedAtMillis,
      clientUpdatedAt = closing.clientUpdatedAtMillis,
      createdByUid = existingCreatedByUid?.ifBlank { null } ?: actorUid,
      createdByName = existingCreatedByName?.ifBlank { null } ?: actorName,
      updatedByUid = actorUid,
      updatedByName = actorName,
      existingCreatedAt = existingCreatedAt,
    )
  }

  fun marginConfigMap(
    pumpId: String,
    margin: FuelMarginEntity,
    actorUid: String,
    actorName: String,
    existingCreatedByUid: String?,
    existingCreatedByName: String?,
    existingCreatedAt: Timestamp?,
    existingClientCreatedAt: Long?,
  ): Map<String, Any> = buildMap {
    put("effectiveDateKey", margin.effectiveDateKey)
    put("effectiveFromMillis", margin.effectiveFromMillis)
    put("petrolMarginPerLitre", margin.petrolMarginPerLitre.coerceAtLeast(0.0))
    put("dieselMarginPerLitre", margin.dieselMarginPerLitre.coerceAtLeast(0.0))
    put("updatedAtMillis", margin.updatedAtMillis)
    put("note", safeNote(margin.note))
    appendEnvelope(
      map = this,
      syncId = "${pumpId}_${margin.effectiveDateKey}",
      pumpId = pumpId,
      deleted = margin.isDeleted,
      deletedAtMillis = margin.deletedAtMillis,
      deletedByUid = margin.deletedByUid,
      clientCreatedAt = existingClientCreatedAt ?: margin.clientCreatedAtMillis,
      clientUpdatedAt = margin.clientUpdatedAtMillis,
      createdByUid = existingCreatedByUid?.ifBlank { null } ?: actorUid,
      createdByName = existingCreatedByName?.ifBlank { null } ?: actorName,
      updatedByUid = actorUid,
      updatedByName = actorName,
      existingCreatedAt = existingCreatedAt,
    )
  }

  fun otherIncomeMap(
    pumpId: String,
    income: OtherIncomeEntity,
    actorUid: String,
    actorName: String,
    existingCreatedByUid: String?,
    existingCreatedByName: String?,
    existingCreatedAt: Timestamp?,
    existingClientCreatedAt: Long?,
  ): Map<String, Any> = buildMap {
    put("source", income.source.trim().ifEmpty { "Other Income" }.take(120))
    put("amount", income.amount.coerceAtLeast(0.0))
    put("dateMillis", income.dateMillis)
    put("note", safeNote(income.note))
    appendEnvelope(
      map = this,
      syncId = income.syncId,
      pumpId = pumpId,
      deleted = income.isDeleted,
      deletedAtMillis = income.deletedAtMillis,
      deletedByUid = income.deletedByUid,
      clientCreatedAt = existingClientCreatedAt ?: income.clientCreatedAtMillis,
      clientUpdatedAt = income.clientUpdatedAtMillis,
      createdByUid = existingCreatedByUid?.ifBlank { null } ?: actorUid,
      createdByName = existingCreatedByName?.ifBlank { null } ?: actorName,
      updatedByUid = actorUid,
      updatedByName = actorName,
      existingCreatedAt = existingCreatedAt,
    )
  }
}
