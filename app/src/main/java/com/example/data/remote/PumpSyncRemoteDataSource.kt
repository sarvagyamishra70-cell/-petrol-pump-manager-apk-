package com.example.data.remote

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
import com.example.data.model.MemberPermissions
import com.example.data.model.OtherIncomeEntity
import com.example.data.model.StockAdjustmentEntity
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await

interface PumpSyncRemoteDataSource {
  val isAvailable: Boolean

  fun observeCollections(
    pumpId: String,
    permissions: MemberPermissions,
  ): Flow<RemotePumpSnapshotBatch>

  suspend fun fetchFullSnapshot(
    pumpId: String,
    permissions: MemberPermissions,
  ): Result<RemotePumpFullDownload>

  suspend fun fetchDeltaSnapshot(
    pumpId: String,
    permissions: MemberPermissions,
    sinceServerMillis: Long,
  ): Result<RemotePumpFullDownload> = fetchFullSnapshot(pumpId, permissions)

  suspend fun purgeOldTombstones(
    pumpId: String,
    cutoffMillis: Long,
  ): Result<Int> = Result.success(0)

  suspend fun upsertTankConfigAndSummary(
    pumpId: String,
    tank: FuelTankEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long>

  suspend fun upsertSaleAndSummary(
    pumpId: String,
    sale: FuelSaleEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long>

  suspend fun upsertDeliveryAndSummary(
    pumpId: String,
    delivery: FuelDeliveryEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long>

  suspend fun upsertAdjustmentAndSummary(
    pumpId: String,
    adjustment: StockAdjustmentEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long>

  suspend fun upsertExpense(
    pumpId: String,
    expense: ExpenseEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long>

  suspend fun upsertEmployee(
    pumpId: String,
    employee: EmployeeEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long>

  suspend fun upsertDailyClosing(
    pumpId: String,
    closing: DailyClosingEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long>

  suspend fun upsertMarginConfig(
    pumpId: String,
    margin: FuelMarginEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long>

  suspend fun upsertOtherIncome(
    pumpId: String,
    income: OtherIncomeEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long>

  suspend fun upsertCreditRecord(
    pumpId: String,
    record: CreditRecordEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long>

  suspend fun upsertCreditPayment(
    pumpId: String,
    payment: CreditPaymentEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long>
}

class FirebasePumpSyncRemoteDataSource(
  private val db: FirebaseFirestore?,
  private val auth: FirebaseAuth?,
  private val usageTracker: FirebaseUsageTracker? = null,
) : PumpSyncRemoteDataSource {

  override val isAvailable: Boolean
    get() = db != null && auth != null

  private fun pumpDoc(database: FirebaseFirestore, pumpId: String): DocumentReference =
    database.collection("petrolPumps").document(pumpId)

  override fun observeCollections(
    pumpId: String,
    permissions: MemberPermissions,
  ): Flow<RemotePumpSnapshotBatch> {
    val database = db
    if (database == null || pumpId.isBlank()) {
      return flowOf(RemotePumpSnapshotBatch(fromCache = true))
    }

    return callbackFlow {
      val registrations = mutableListOf<ListenerRegistration>()
      val pumpRef = pumpDoc(database, pumpId)

      fun <T> attachListener(
        collectionName: String,
        clazz: Class<T>,
        mapper: (List<T>, Boolean) -> RemotePumpSnapshotBatch,
      ) {
        val reg =
          pumpRef.collection(collectionName).addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
            if (err != null) {
              handleFirestoreError(err, OperationType.LIST, "petrolPumps/$pumpId/$collectionName", auth)
              trySend(RemotePumpSnapshotBatch(error = err))
              return@addSnapshotListener
            }
            if (snap == null) return@addSnapshotListener
            val items =
              snap.documentChanges
                .filter {
                  it.type == DocumentChange.Type.ADDED || it.type == DocumentChange.Type.MODIFIED
                }
                .mapNotNull { change -> change.document.toObject(clazz) }
            if (items.isNotEmpty() || !snap.metadata.isFromCache) {
              if (!snap.metadata.isFromCache) {
                usageTracker?.recordListenerEvent(items.size)
              }
              trySend(mapper(items, snap.metadata.isFromCache))
            }
          }
        registrations += reg
      }

      // Tank Config & Stock Summary are always readable by active members
      attachListener("tankConfig", RemoteTankConfigDoc::class.java) { docs, fromCache ->
        RemotePumpSnapshotBatch(fromCache = fromCache, tankConfigs = docs)
      }
      attachListener("stockSummary", RemoteStockSummaryDoc::class.java) { docs, fromCache ->
        RemotePumpSnapshotBatch(fromCache = fromCache, stockSummaries = docs)
      }

      if (permissions.canRecordSales || permissions.canViewReports || permissions.canViewProfit) {
        attachListener("sales", RemoteFuelSaleDoc::class.java) { docs, fromCache ->
          RemotePumpSnapshotBatch(fromCache = fromCache, sales = docs)
        }
      }
      if (permissions.canManageStock || permissions.canViewReports) {
        attachListener("deliveries", RemoteFuelDeliveryDoc::class.java) { docs, fromCache ->
          RemotePumpSnapshotBatch(fromCache = fromCache, deliveries = docs)
        }
        attachListener("stockAdjustments", RemoteStockAdjustmentDoc::class.java) { docs, fromCache ->
          RemotePumpSnapshotBatch(fromCache = fromCache, adjustments = docs)
        }
      }
      if (permissions.canManageExpenses || permissions.canViewReports || permissions.canViewProfit) {
        attachListener("expenses", RemoteExpenseDoc::class.java) { docs, fromCache ->
          RemotePumpSnapshotBatch(fromCache = fromCache, expenses = docs)
        }
      }
      if (permissions.canManageCredit) {
        attachListener("creditRecords", RemoteCreditRecordDoc::class.java) { docs, fromCache ->
          RemotePumpSnapshotBatch(fromCache = fromCache, creditRecords = docs)
        }
        attachListener("creditPayments", RemoteCreditPaymentDoc::class.java) { docs, fromCache ->
          RemotePumpSnapshotBatch(fromCache = fromCache, creditPayments = docs)
        }
      }
      if (permissions.canManageEmployees) {
        attachListener("employees", RemoteEmployeeDoc::class.java) { docs, fromCache ->
          RemotePumpSnapshotBatch(fromCache = fromCache, employees = docs)
        }
      }
      if (permissions.canViewReports) {
        attachListener("dailyClosings", RemoteDailyClosingDoc::class.java) { docs, fromCache ->
          RemotePumpSnapshotBatch(fromCache = fromCache, dailyClosings = docs)
        }
      }
      if (permissions.canViewProfit || permissions.canViewReports) {
        attachListener("marginConfigs", RemoteMarginConfigDoc::class.java) { docs, fromCache ->
          RemotePumpSnapshotBatch(fromCache = fromCache, marginConfigs = docs)
        }
        attachListener("otherIncomes", RemoteOtherIncomeDoc::class.java) { docs, fromCache ->
          RemotePumpSnapshotBatch(fromCache = fromCache, otherIncomes = docs)
        }
      }

      awaitClose { registrations.forEach { runCatching { it.remove() } } }
    }
  }

  override suspend fun fetchFullSnapshot(
    pumpId: String,
    permissions: MemberPermissions,
  ): Result<RemotePumpFullDownload> {
    val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    return try {
      val pumpRef = pumpDoc(database, pumpId)
      val download = coroutineScope {
        val tanksDef = async { fetchCol(pumpRef, "tankConfig", RemoteTankConfigDoc::class.java) }
        val summaryDef = async { fetchCol(pumpRef, "stockSummary", RemoteStockSummaryDoc::class.java) }
        val salesDef =
          if (permissions.canRecordSales || permissions.canViewReports || permissions.canViewProfit) {
            async { fetchCol(pumpRef, "sales", RemoteFuelSaleDoc::class.java) }
          } else null
        val deliveriesDef =
          if (permissions.canManageStock || permissions.canViewReports) {
            async { fetchCol(pumpRef, "deliveries", RemoteFuelDeliveryDoc::class.java) }
          } else null
        val adjustmentsDef =
          if (permissions.canManageStock || permissions.canViewReports) {
            async { fetchCol(pumpRef, "stockAdjustments", RemoteStockAdjustmentDoc::class.java) }
          } else null
        val expensesDef =
          if (permissions.canManageExpenses || permissions.canViewReports || permissions.canViewProfit) {
            async { fetchCol(pumpRef, "expenses", RemoteExpenseDoc::class.java) }
          } else null
        val creditsDef =
          if (permissions.canManageCredit) {
            async { fetchCol(pumpRef, "creditRecords", RemoteCreditRecordDoc::class.java) }
          } else null
        val paymentsDef =
          if (permissions.canManageCredit) {
            async { fetchCol(pumpRef, "creditPayments", RemoteCreditPaymentDoc::class.java) }
          } else null
        val employeesDef =
          if (permissions.canManageEmployees) {
            async { fetchCol(pumpRef, "employees", RemoteEmployeeDoc::class.java) }
          } else null
        val closingsDef =
          if (permissions.canViewReports) {
            async { fetchCol(pumpRef, "dailyClosings", RemoteDailyClosingDoc::class.java) }
          } else null
        val marginsDef =
          if (permissions.canViewProfit || permissions.canViewReports) {
            async { fetchCol(pumpRef, "marginConfigs", RemoteMarginConfigDoc::class.java) }
          } else null
        val otherIncomesDef =
          if (permissions.canViewProfit || permissions.canViewReports) {
            async { fetchCol(pumpRef, "otherIncomes", RemoteOtherIncomeDoc::class.java) }
          } else null

        RemotePumpFullDownload(
          tankConfigs = tanksDef.await(),
          stockSummaries = summaryDef.await(),
          sales = salesDef?.await().orEmpty(),
          deliveries = deliveriesDef?.await().orEmpty(),
          adjustments = adjustmentsDef?.await().orEmpty(),
          expenses = expensesDef?.await().orEmpty(),
          creditRecords = creditsDef?.await().orEmpty(),
          creditPayments = paymentsDef?.await().orEmpty(),
          employees = employeesDef?.await().orEmpty(),
          dailyClosings = closingsDef?.await().orEmpty(),
          marginConfigs = marginsDef?.await().orEmpty(),
          otherIncomes = otherIncomesDef?.await().orEmpty(),
        )
      }
      Result.success(download)
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      handleFirestoreError(t, OperationType.LIST, "petrolPumps/$pumpId", auth)
      Result.failure(t)
    }
  }

  override suspend fun fetchDeltaSnapshot(
    pumpId: String,
    permissions: MemberPermissions,
    sinceServerMillis: Long,
  ): Result<RemotePumpFullDownload> {
    if (sinceServerMillis <= 0L) {
      return fetchFullSnapshot(pumpId, permissions)
    }
    val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    val safeSince = Timestamp(Date((sinceServerMillis - DELTA_OVERLAP_BUFFER_MS).coerceAtLeast(0L)))
    return try {
      val pumpRef = pumpDoc(database, pumpId)
      val download = coroutineScope {
        val tanksDef = async { fetchCol(pumpRef, "tankConfig", RemoteTankConfigDoc::class.java) }
        val summaryDef = async { fetchCol(pumpRef, "stockSummary", RemoteStockSummaryDoc::class.java) }
        val salesDef =
          if (permissions.canRecordSales || permissions.canViewReports || permissions.canViewProfit) {
            async { fetchDeltaCol(pumpRef, "sales", RemoteFuelSaleDoc::class.java, safeSince) }
          } else null
        val deliveriesDef =
          if (permissions.canManageStock || permissions.canViewReports) {
            async { fetchDeltaCol(pumpRef, "deliveries", RemoteFuelDeliveryDoc::class.java, safeSince) }
          } else null
        val adjustmentsDef =
          if (permissions.canManageStock || permissions.canViewReports) {
            async { fetchDeltaCol(pumpRef, "stockAdjustments", RemoteStockAdjustmentDoc::class.java, safeSince) }
          } else null
        val expensesDef =
          if (permissions.canManageExpenses || permissions.canViewReports || permissions.canViewProfit) {
            async { fetchDeltaCol(pumpRef, "expenses", RemoteExpenseDoc::class.java, safeSince) }
          } else null
        val creditsDef =
          if (permissions.canManageCredit) {
            async { fetchDeltaCol(pumpRef, "creditRecords", RemoteCreditRecordDoc::class.java, safeSince) }
          } else null
        val paymentsDef =
          if (permissions.canManageCredit) {
            async { fetchDeltaCol(pumpRef, "creditPayments", RemoteCreditPaymentDoc::class.java, safeSince) }
          } else null
        val employeesDef =
          if (permissions.canManageEmployees) {
            async { fetchDeltaCol(pumpRef, "employees", RemoteEmployeeDoc::class.java, safeSince) }
          } else null
        val closingsDef =
          if (permissions.canViewReports) {
            async { fetchDeltaCol(pumpRef, "dailyClosings", RemoteDailyClosingDoc::class.java, safeSince) }
          } else null
        val marginsDef =
          if (permissions.canViewProfit || permissions.canViewReports) {
            async { fetchDeltaCol(pumpRef, "marginConfigs", RemoteMarginConfigDoc::class.java, safeSince) }
          } else null
        val otherIncomesDef =
          if (permissions.canViewProfit || permissions.canViewReports) {
            async { fetchDeltaCol(pumpRef, "otherIncomes", RemoteOtherIncomeDoc::class.java, safeSince) }
          } else null

        RemotePumpFullDownload(
          tankConfigs = tanksDef.await(),
          stockSummaries = summaryDef.await(),
          sales = salesDef?.await().orEmpty(),
          deliveries = deliveriesDef?.await().orEmpty(),
          adjustments = adjustmentsDef?.await().orEmpty(),
          expenses = expensesDef?.await().orEmpty(),
          creditRecords = creditsDef?.await().orEmpty(),
          creditPayments = paymentsDef?.await().orEmpty(),
          employees = employeesDef?.await().orEmpty(),
          dailyClosings = closingsDef?.await().orEmpty(),
          marginConfigs = marginsDef?.await().orEmpty(),
          otherIncomes = otherIncomesDef?.await().orEmpty(),
        )
      }
      Result.success(download)
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      handleFirestoreError(t, OperationType.LIST, "petrolPumps/$pumpId/delta", auth)
      Result.failure(t)
    }
  }

  override suspend fun purgeOldTombstones(
    pumpId: String,
    cutoffMillis: Long,
  ): Result<Int> {
    val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    if (pumpId.isBlank() || cutoffMillis <= 0L) return Result.success(0)
    val pumpRef = pumpDoc(database, pumpId)
    val tombstoneCollections =
      listOf(
        "creditPayments",
        "creditRecords",
        "sales",
        "deliveries",
        "stockAdjustments",
        "expenses",
        "employees",
        "dailyClosings",
        "marginConfigs",
        "otherIncomes",
      )
    return try {
      var deletedCount = 0
      tombstoneCollections.forEach { col ->
        // Single-field query on `deleted` avoids requiring composite Firestore indexes;
        // age filter `deletedAtMillis < cutoffMillis` is enforced safely here + in firestore.rules.
        val snap = pumpRef.collection(col).whereEqualTo("deleted", true).get().await()
        usageTracker?.recordReads(snap.size().toLong())
        val eligibleRefs =
          snap.documents
            .filter { doc ->
              val deletedAt = doc.getLong("deletedAtMillis") ?: 0L
              deletedAt in 1L until cutoffMillis
            }
            .map { it.reference }

        eligibleRefs.chunked(400).forEach { chunk ->
          val batch = database.batch()
          chunk.forEach { ref -> batch.delete(ref) }
          batch.commit().await()
          usageTracker?.recordDeletes(chunk.size.toLong())
          deletedCount += chunk.size
        }
      }
      Result.success(deletedCount)
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      handleFirestoreError(t, OperationType.DELETE, "petrolPumps/$pumpId", auth)
      Result.failure(t)
    }
  }

  private suspend fun <T> fetchCol(
    pumpRef: DocumentReference,
    collection: String,
    clazz: Class<T>,
  ): List<T> {
    val snap = pumpRef.collection(collection).get().await()
    usageTracker?.recordReads(snap.size().toLong())
    return snap.documents.mapNotNull { it.toObject(clazz) }
  }

  private suspend fun <T> fetchDeltaCol(
    pumpRef: DocumentReference,
    collection: String,
    clazz: Class<T>,
    sinceTimestamp: Timestamp,
  ): List<T> {
    val snap = pumpRef.collection(collection).whereGreaterThan("updatedAt", sinceTimestamp).get().await()
    usageTracker?.recordReads(snap.size().toLong())
    return snap.documents.mapNotNull { it.toObject(clazz) }
  }

  override suspend fun upsertTankConfigAndSummary(
    pumpId: String,
    tank: FuelTankEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long> {
    val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    val fuelKey = tank.fuelType.name
    val tankRef = pumpDoc(database, pumpId).collection("tankConfig").document(fuelKey)
    val summaryRef = pumpDoc(database, pumpId).collection("stockSummary").document(fuelKey)
    return runFirestoreWrite("petrolPumps/$pumpId/tankConfig/$fuelKey", reads = 2L, writes = 2L) {
      database.runTransaction { tx ->
        val existingTank = tx.get(tankRef)
        val existingSummary = tx.get(summaryRef)

        val payload =
          PumpSyncPayloads.tankConfigMap(
            pumpId = pumpId,
            tank = tank,
            actorUid = actorUid,
            actorName = actorName,
            existingCreatedByUid = existingTank.stringOrNull("createdByUid"),
            existingCreatedByName = existingTank.stringOrNull("createdByName"),
            existingCreatedAt = existingTank.timestampOrNull("createdAt"),
            existingClientCreatedAt = existingTank.longOrNull("clientCreatedAt"),
          )

        val totalReceived = existingSummary.doubleOrZero("totalReceivedLitres")
        val totalSold = existingSummary.doubleOrZero("totalSoldLitres")
        val totalAdjusted = existingSummary.doubleOrZero("totalAdjustedLitres")
        val summaryPayload =
          PumpSyncPayloads.stockSummaryMap(
            pumpId = pumpId,
            fuelType = tank.fuelType,
            openingStockLitres = tank.openingStockLitres,
            totalReceivedLitres = totalReceived,
            totalSoldLitres = totalSold,
            totalAdjustedLitres = totalAdjusted,
            lastEventSyncId = "${pumpId}_$fuelKey",
            actorUid = actorUid,
            actorName = actorName,
          )

        tx.set(tankRef, payload)
        tx.set(summaryRef, summaryPayload)
      }.await()
      System.currentTimeMillis()
    }
  }

  override suspend fun upsertSaleAndSummary(
    pumpId: String,
    sale: FuelSaleEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long> {
    val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    val pumpRef = pumpDoc(database, pumpId)
    val docRef = pumpRef.collection("sales").document(sale.syncId)
    return runFirestoreWrite("petrolPumps/$pumpId/sales/${sale.syncId}", reads = 3L, writes = 2L) {
      database.runTransaction { tx ->
        val oldSnap = tx.get(docRef)
        val newFuel = sale.fuelType
        val newSummaryRef = pumpRef.collection("stockSummary").document(newFuel.name)
        val newTankRef = pumpRef.collection("tankConfig").document(newFuel.name)
        val newSummarySnap = tx.get(newSummaryRef)
        val newTankSnap = if (!newSummarySnap.exists()) tx.get(newTankRef) else null

        val oldFuel =
          if (oldSnap.exists()) {
            FuelType.entries.firstOrNull { it.name == oldSnap.getString("fuelType") }
          } else {
            null
          }
        val oldWasActive = oldSnap.exists() && oldSnap.getBoolean("deleted") != true
        val oldLitres = if (oldWasActive) oldSnap.doubleOrZero("litresSold") else 0.0
        val newLitres = if (!sale.isDeleted) sale.litresSold.coerceAtLeast(0.0) else 0.0

        val oldSummarySnap =
          if (oldFuel != null && oldFuel != newFuel && oldLitres > 0.0) {
            tx.get(pumpRef.collection("stockSummary").document(oldFuel.name))
          } else {
            null
          }
        val oldTankSnap =
          if (oldFuel != null && oldFuel != newFuel && oldSummarySnap != null && !oldSummarySnap.exists()) {
            tx.get(pumpRef.collection("tankConfig").document(oldFuel.name))
          } else {
            null
          }

        val payload =
          PumpSyncPayloads.saleMap(
            pumpId = pumpId,
            sale = sale,
            actorUid = actorUid,
            actorName = actorName,
            existingCreatedByUid = oldSnap.stringOrNull("createdByUid"),
            existingCreatedByName = oldSnap.stringOrNull("createdByName"),
            existingCreatedAt = oldSnap.timestampOrNull("createdAt"),
            existingClientCreatedAt = oldSnap.longOrNull("clientCreatedAt"),
          )

        if (oldFuel != null && oldFuel != newFuel && oldLitres > 0.0) {
          val oldBaseOpening =
            oldSummarySnap?.doubleOrZero("openingStockLitres")
              ?: oldTankSnap?.doubleOrZero("openingStockLitres")
              ?: 0.0
          val oldTotalSold = ((oldSummarySnap?.doubleOrZero("totalSoldLitres") ?: 0.0) - oldLitres).coerceAtLeast(0.0)
          tx.set(
            pumpRef.collection("stockSummary").document(oldFuel.name),
            PumpSyncPayloads.stockSummaryMap(
              pumpId = pumpId,
              fuelType = oldFuel,
              openingStockLitres = oldBaseOpening,
              totalReceivedLitres = oldSummarySnap?.doubleOrZero("totalReceivedLitres") ?: 0.0,
              totalSoldLitres = oldTotalSold,
              totalAdjustedLitres = oldSummarySnap?.doubleOrZero("totalAdjustedLitres") ?: 0.0,
              lastEventSyncId = sale.syncId,
              actorUid = actorUid,
              actorName = actorName,
            ),
          )
        }

        val deltaSold = if (oldFuel == null || oldFuel == newFuel) newLitres - oldLitres else newLitres
        val baseOpening =
          if (newSummarySnap.exists()) newSummarySnap.doubleOrZero("openingStockLitres")
          else newTankSnap?.doubleOrZero("openingStockLitres") ?: 0.0
        val updatedSold = (newSummarySnap.doubleOrZero("totalSoldLitres") + deltaSold).coerceAtLeast(0.0)
        tx.set(docRef, payload)
        tx.set(
          newSummaryRef,
          PumpSyncPayloads.stockSummaryMap(
            pumpId = pumpId,
            fuelType = newFuel,
            openingStockLitres = baseOpening,
            totalReceivedLitres = newSummarySnap.doubleOrZero("totalReceivedLitres"),
            totalSoldLitres = updatedSold,
            totalAdjustedLitres = newSummarySnap.doubleOrZero("totalAdjustedLitres"),
            lastEventSyncId = sale.syncId,
            actorUid = actorUid,
            actorName = actorName,
          ),
        )
      }.await()
      System.currentTimeMillis()
    }
  }

  override suspend fun upsertDeliveryAndSummary(
    pumpId: String,
    delivery: FuelDeliveryEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long> {
    val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    val pumpRef = pumpDoc(database, pumpId)
    val docRef = pumpRef.collection("deliveries").document(delivery.syncId)
    return runFirestoreWrite("petrolPumps/$pumpId/deliveries/${delivery.syncId}", reads = 3L, writes = 2L) {
      database.runTransaction { tx ->
        val oldSnap = tx.get(docRef)
        val newFuel = delivery.fuelType
        val newSummaryRef = pumpRef.collection("stockSummary").document(newFuel.name)
        val newTankRef = pumpRef.collection("tankConfig").document(newFuel.name)
        val newSummarySnap = tx.get(newSummaryRef)
        val newTankSnap = if (!newSummarySnap.exists()) tx.get(newTankRef) else null

        val oldFuel =
          if (oldSnap.exists()) {
            FuelType.entries.firstOrNull { it.name == oldSnap.getString("fuelType") }
          } else {
            null
          }
        val oldWasActive = oldSnap.exists() && oldSnap.getBoolean("deleted") != true
        val oldLitres = if (oldWasActive) oldSnap.doubleOrZero("litresReceived") else 0.0
        val newLitres = if (!delivery.isDeleted) delivery.litresReceived.coerceAtLeast(0.0) else 0.0

        val oldSummarySnap =
          if (oldFuel != null && oldFuel != newFuel && oldLitres > 0.0) {
            tx.get(pumpRef.collection("stockSummary").document(oldFuel.name))
          } else {
            null
          }
        val oldTankSnap =
          if (oldFuel != null && oldFuel != newFuel && oldSummarySnap != null && !oldSummarySnap.exists()) {
            tx.get(pumpRef.collection("tankConfig").document(oldFuel.name))
          } else {
            null
          }

        val payload =
          PumpSyncPayloads.deliveryMap(
            pumpId = pumpId,
            delivery = delivery,
            actorUid = actorUid,
            actorName = actorName,
            existingCreatedByUid = oldSnap.stringOrNull("createdByUid"),
            existingCreatedByName = oldSnap.stringOrNull("createdByName"),
            existingCreatedAt = oldSnap.timestampOrNull("createdAt"),
            existingClientCreatedAt = oldSnap.longOrNull("clientCreatedAt"),
          )

        if (oldFuel != null && oldFuel != newFuel && oldLitres > 0.0) {
          val oldBaseOpening =
            oldSummarySnap?.doubleOrZero("openingStockLitres")
              ?: oldTankSnap?.doubleOrZero("openingStockLitres")
              ?: 0.0
          val oldTotalReceived =
            ((oldSummarySnap?.doubleOrZero("totalReceivedLitres") ?: 0.0) - oldLitres).coerceAtLeast(0.0)
          tx.set(
            pumpRef.collection("stockSummary").document(oldFuel.name),
            PumpSyncPayloads.stockSummaryMap(
              pumpId = pumpId,
              fuelType = oldFuel,
              openingStockLitres = oldBaseOpening,
              totalReceivedLitres = oldTotalReceived,
              totalSoldLitres = oldSummarySnap?.doubleOrZero("totalSoldLitres") ?: 0.0,
              totalAdjustedLitres = oldSummarySnap?.doubleOrZero("totalAdjustedLitres") ?: 0.0,
              lastEventSyncId = delivery.syncId,
              actorUid = actorUid,
              actorName = actorName,
            ),
          )
        }

        val deltaReceived =
          if (oldFuel == null || oldFuel == newFuel) newLitres - oldLitres else newLitres
        val baseOpening =
          if (newSummarySnap.exists()) newSummarySnap.doubleOrZero("openingStockLitres")
          else newTankSnap?.doubleOrZero("openingStockLitres") ?: 0.0
        val updatedReceived =
          (newSummarySnap.doubleOrZero("totalReceivedLitres") + deltaReceived).coerceAtLeast(0.0)

        tx.set(docRef, payload)
        tx.set(
          newSummaryRef,
          PumpSyncPayloads.stockSummaryMap(
            pumpId = pumpId,
            fuelType = newFuel,
            openingStockLitres = baseOpening,
            totalReceivedLitres = updatedReceived,
            totalSoldLitres = newSummarySnap.doubleOrZero("totalSoldLitres"),
            totalAdjustedLitres = newSummarySnap.doubleOrZero("totalAdjustedLitres"),
            lastEventSyncId = delivery.syncId,
            actorUid = actorUid,
            actorName = actorName,
          ),
        )
      }.await()
      System.currentTimeMillis()
    }
  }

  override suspend fun upsertAdjustmentAndSummary(
    pumpId: String,
    adjustment: StockAdjustmentEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long> {
    val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    val pumpRef = pumpDoc(database, pumpId)
    val docRef = pumpRef.collection("stockAdjustments").document(adjustment.syncId)
    return runFirestoreWrite("petrolPumps/$pumpId/stockAdjustments/${adjustment.syncId}", reads = 3L, writes = 2L) {
      database.runTransaction { tx ->
        val oldSnap = tx.get(docRef)
        val fuel = adjustment.fuelType
        val summaryRef = pumpRef.collection("stockSummary").document(fuel.name)
        val tankRef = pumpRef.collection("tankConfig").document(fuel.name)
        val summarySnap = tx.get(summaryRef)
        val tankSnap = if (!summarySnap.exists()) tx.get(tankRef) else null

        val oldWasActive = oldSnap.exists() && oldSnap.getBoolean("deleted") != true
        val oldDelta = if (oldWasActive) oldSnap.doubleOrZero("deltaLitres") else 0.0
        val newDelta = if (!adjustment.isDeleted) adjustment.deltaLitres else 0.0
        val netDeltaChange = newDelta - oldDelta

        val baseOpening =
          if (summarySnap.exists()) summarySnap.doubleOrZero("openingStockLitres")
          else tankSnap?.doubleOrZero("openingStockLitres") ?: 0.0
        val updatedAdjusted = summarySnap.doubleOrZero("totalAdjustedLitres") + netDeltaChange

        val payload =
          PumpSyncPayloads.adjustmentMap(
            pumpId = pumpId,
            adjustment = adjustment,
            actorUid = actorUid,
            actorName = actorName,
            existingCreatedByUid = oldSnap.stringOrNull("createdByUid"),
            existingCreatedByName = oldSnap.stringOrNull("createdByName"),
            existingCreatedAt = oldSnap.timestampOrNull("createdAt"),
            existingClientCreatedAt = oldSnap.longOrNull("clientCreatedAt"),
          )

        tx.set(docRef, payload)
        tx.set(
          summaryRef,
          PumpSyncPayloads.stockSummaryMap(
            pumpId = pumpId,
            fuelType = fuel,
            openingStockLitres = baseOpening,
            totalReceivedLitres = summarySnap.doubleOrZero("totalReceivedLitres"),
            totalSoldLitres = summarySnap.doubleOrZero("totalSoldLitres"),
            totalAdjustedLitres = updatedAdjusted,
            lastEventSyncId = adjustment.syncId,
            actorUid = actorUid,
            actorName = actorName,
          ),
        )
      }.await()
      System.currentTimeMillis()
    }
  }

  override suspend fun upsertExpense(
    pumpId: String,
    expense: ExpenseEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long> =
    upsertSimpleDoc(pumpId, "expenses", expense.syncId) { oldSnap ->
      PumpSyncPayloads.expenseMap(
        pumpId = pumpId,
        expense = expense,
        actorUid = actorUid,
        actorName = actorName,
        existingCreatedByUid = oldSnap.stringOrNull("createdByUid"),
        existingCreatedByName = oldSnap.stringOrNull("createdByName"),
        existingCreatedAt = oldSnap.timestampOrNull("createdAt"),
        existingClientCreatedAt = oldSnap.longOrNull("clientCreatedAt"),
      )
    }

  override suspend fun upsertEmployee(
    pumpId: String,
    employee: EmployeeEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long> =
    upsertSimpleDoc(pumpId, "employees", employee.syncId) { oldSnap ->
      PumpSyncPayloads.employeeMap(
        pumpId = pumpId,
        employee = employee,
        actorUid = actorUid,
        actorName = actorName,
        existingCreatedByUid = oldSnap.stringOrNull("createdByUid"),
        existingCreatedByName = oldSnap.stringOrNull("createdByName"),
        existingCreatedAt = oldSnap.timestampOrNull("createdAt"),
        existingClientCreatedAt = oldSnap.longOrNull("clientCreatedAt"),
      )
    }

  override suspend fun upsertDailyClosing(
    pumpId: String,
    closing: DailyClosingEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long> =
    upsertSimpleDoc(pumpId, "dailyClosings", closing.dateKey) { oldSnap ->
      PumpSyncPayloads.dailyClosingMap(
        pumpId = pumpId,
        closing = closing,
        actorUid = actorUid,
        actorName = actorName,
        existingCreatedByUid = oldSnap.stringOrNull("createdByUid"),
        existingCreatedByName = oldSnap.stringOrNull("createdByName"),
        existingCreatedAt = oldSnap.timestampOrNull("createdAt"),
        existingClientCreatedAt = oldSnap.longOrNull("clientCreatedAt"),
      )
    }

  override suspend fun upsertMarginConfig(
    pumpId: String,
    margin: FuelMarginEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long> =
    upsertSimpleDoc(pumpId, "marginConfigs", margin.effectiveDateKey) { oldSnap ->
      PumpSyncPayloads.marginConfigMap(
        pumpId = pumpId,
        margin = margin,
        actorUid = actorUid,
        actorName = actorName,
        existingCreatedByUid = oldSnap.stringOrNull("createdByUid"),
        existingCreatedByName = oldSnap.stringOrNull("createdByName"),
        existingCreatedAt = oldSnap.timestampOrNull("createdAt"),
        existingClientCreatedAt = oldSnap.longOrNull("clientCreatedAt"),
      )
    }

  override suspend fun upsertOtherIncome(
    pumpId: String,
    income: OtherIncomeEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long> =
    upsertSimpleDoc(pumpId, "otherIncomes", income.syncId) { oldSnap ->
      PumpSyncPayloads.otherIncomeMap(
        pumpId = pumpId,
        income = income,
        actorUid = actorUid,
        actorName = actorName,
        existingCreatedByUid = oldSnap.stringOrNull("createdByUid"),
        existingCreatedByName = oldSnap.stringOrNull("createdByName"),
        existingCreatedAt = oldSnap.timestampOrNull("createdAt"),
        existingClientCreatedAt = oldSnap.longOrNull("clientCreatedAt"),
      )
    }

  override suspend fun upsertCreditRecord(
    pumpId: String,
    record: CreditRecordEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long> =
    upsertSimpleDoc(pumpId, "creditRecords", record.syncId) { oldSnap ->
      PumpSyncPayloads.creditRecordMap(
        pumpId = pumpId,
        record = record,
        actorUid = actorUid,
        actorName = actorName,
        existingCreatedByUid = oldSnap.stringOrNull("createdByUid"),
        existingCreatedByName = oldSnap.stringOrNull("createdByName"),
        existingCreatedAt = oldSnap.timestampOrNull("createdAt"),
        existingClientCreatedAt = oldSnap.longOrNull("clientCreatedAt"),
      )
    }

  override suspend fun upsertCreditPayment(
    pumpId: String,
    payment: CreditPaymentEntity,
    actorUid: String,
    actorName: String,
  ): Result<Long> =
    upsertSimpleDoc(pumpId, "creditPayments", payment.syncId) { oldSnap ->
      PumpSyncPayloads.creditPaymentMap(
        pumpId = pumpId,
        payment = payment,
        actorUid = actorUid,
        actorName = actorName,
        existingCreatedByUid = oldSnap.stringOrNull("createdByUid"),
        existingCreatedByName = oldSnap.stringOrNull("createdByName"),
        existingCreatedAt = oldSnap.timestampOrNull("createdAt"),
        existingClientCreatedAt = oldSnap.longOrNull("clientCreatedAt"),
      )
    }

  private suspend fun upsertSimpleDoc(
    pumpId: String,
    collection: String,
    docId: String,
    payloadBuilder: (DocumentSnapshot) -> Map<String, Any>,
  ): Result<Long> {
    val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    val ref = pumpDoc(database, pumpId).collection(collection).document(docId)
    return runFirestoreWrite("petrolPumps/$pumpId/$collection/$docId", reads = 1L, writes = 1L) {
      database.runTransaction { tx ->
        val oldSnap = tx.get(ref)
        val payload = payloadBuilder(oldSnap)
        tx.set(ref, payload)
      }.await()
      System.currentTimeMillis()
    }
  }

  private suspend inline fun <T> runFirestoreWrite(
    path: String,
    reads: Long = 1L,
    writes: Long = 1L,
    block: () -> T,
  ): Result<T> {
    return try {
      val result = block()
      usageTracker?.recordReads(reads)
      usageTracker?.recordWrites(writes)
      Result.success(result)
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      handleFirestoreError(t, OperationType.WRITE, path, auth)
      Result.failure(t)
    }
  }

  private fun DocumentSnapshot?.stringOrNull(field: String): String? =
    if (this != null && exists()) getString(field) else null

  private fun DocumentSnapshot?.timestampOrNull(field: String): Timestamp? =
    if (this != null && exists()) getTimestamp(field) else null

  private fun DocumentSnapshot?.longOrNull(field: String): Long? =
    if (this != null && exists()) getLong(field) else null

  private fun DocumentSnapshot?.doubleOrZero(field: String): Double =
    if (this != null && exists()) (getDouble(field) ?: 0.0) else 0.0

  companion object {
    private const val DELTA_OVERLAP_BUFFER_MS = 60_000L
  }
}
