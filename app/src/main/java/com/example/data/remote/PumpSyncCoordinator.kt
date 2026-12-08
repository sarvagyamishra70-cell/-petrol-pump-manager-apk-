package com.example.data.remote

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.local.FuelDeskDao
import com.example.data.model.CreditPaymentEntity
import com.example.data.model.FuelType
import com.example.data.model.LOCAL_WORKSPACE_SCOPE
import com.example.data.model.MemberPermissions
import com.example.data.model.WorkspaceConfigEntity
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

fun interface SyncWorkScheduler {
  fun enqueuePendingSync(pumpId: String)
}

class WorkManagerSyncScheduler(private val context: Context) : SyncWorkScheduler {
  override fun enqueuePendingSync(pumpId: String) {
    if (pumpId.isBlank() || pumpId == LOCAL_WORKSPACE_SCOPE) return
    runCatching {
      val constraints =
        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
      val request =
        OneTimeWorkRequestBuilder<PumpSyncWorker>()
          .setConstraints(constraints)
          .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
          .setInputData(workDataOf(PumpSyncWorker.KEY_PUMP_ID to pumpId))
          .build()
      WorkManager.getInstance(context)
        .enqueueUniqueWork(
          "fueldesk_pump_sync_$pumpId",
          ExistingWorkPolicy.REPLACE,
          request,
        )
    }
  }
}

private data class CoordinatorInternalState(
  val pumpId: String? = null,
  val pumpName: String? = null,
  val isOnline: Boolean = true,
  val isInitialSyncInProgress: Boolean = false,
  val isFlushing: Boolean = false,
  val isFromCache: Boolean = false,
  val lastSyncAtMillis: Long = 0L,
  val statusMessage: String? = null,
  val lastErrorMessage: String? = null,
  val unlinkedLocalRecordCount: Int = 0,
  val showLocalMigrationPrompt: Boolean = false,
  val isMigratingLocalData: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class PumpSyncCoordinator(
  private val dao: FuelDeskDao,
  private val remoteDataSource: PumpSyncRemoteDataSource,
  private val workScheduler: SyncWorkScheduler,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val usageTracker: FirebaseUsageTracker? = null,
) {
  private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
  private val flushMutex = Mutex()
  private val applyMutex = Mutex()

  private val _activeWorkspaceScope = MutableStateFlow(LOCAL_WORKSPACE_SCOPE)
  val activeWorkspaceScope: StateFlow<String> = _activeWorkspaceScope.asStateFlow()

  private val _effectivePermissions = MutableStateFlow(MemberPermissions.allEnabled())
  val effectivePermissions: StateFlow<MemberPermissions> = _effectivePermissions.asStateFlow()

  private val _activeActor = MutableStateFlow("" to "")
  val activeActor: StateFlow<Pair<String, String>> = _activeActor.asStateFlow()

  private val _remoteStockSummaries =
    MutableStateFlow<Map<FuelType, RemoteStockSummaryDoc>>(emptyMap())
  val remoteStockSummaries: StateFlow<Map<FuelType, RemoteStockSummaryDoc>> =
    _remoteStockSummaries.asStateFlow()

  private val internalState = MutableStateFlow(CoordinatorInternalState())
  private val pendingOrphanPayments = mutableMapOf<String, MutableList<CreditPaymentEntity>>()

  private var listenerJob: Job? = null
  private var syncJob: Job? = null
  private var currentPermissionsKey: MemberPermissions? = null

  private val pendingCountFlow =
    _activeWorkspaceScope.flatMapLatest { ws ->
      if (ws == LOCAL_WORKSPACE_SCOPE) flowOf(0) else dao.observePendingSyncCount(ws)
    }

  private val errorCountFlow =
    _activeWorkspaceScope.flatMapLatest { ws ->
      if (ws == LOCAL_WORKSPACE_SCOPE) flowOf(0) else dao.observeSyncErrorCount(ws)
    }

  private val workspaceConfigFlow =
    _activeWorkspaceScope.flatMapLatest { ws -> dao.observeWorkspaceConfig(ws) }

  val syncStatus: StateFlow<SyncStatusUiState> =
    combine(
        internalState,
        _activeWorkspaceScope,
        pendingCountFlow,
        errorCountFlow,
        workspaceConfigFlow,
      ) { state, activeScope, pendingCount, errorCount, config ->
        if (activeScope == LOCAL_WORKSPACE_SCOPE) {
          SyncStatusUiState(
            isCloudWorkspace = false,
            pumpId = null,
            pumpName = null,
            health = SyncHealth.OFFLINE_LOCAL,
            pendingCount = 0,
            errorCount = 0,
            isOnline = state.isOnline,
          )
        } else {
          val resolvedLastSync = maxOf(state.lastSyncAtMillis, config?.lastSyncAtMillis ?: 0L)
          val health =
            when {
              errorCount > 0 -> SyncHealth.ERROR
              !state.isOnline -> SyncHealth.OFFLINE
              state.isInitialSyncInProgress || state.isFlushing -> SyncHealth.SYNCING
              pendingCount > 0 -> SyncHealth.PENDING
              else -> SyncHealth.SYNCED
            }
          SyncStatusUiState(
            isCloudWorkspace = true,
            pumpId = activeScope,
            pumpName = state.pumpName ?: config?.stationName,
            health = health,
            pendingCount = pendingCount,
            errorCount = errorCount,
            lastSyncAtMillis = resolvedLastSync,
            isInitialSyncInProgress = state.isInitialSyncInProgress,
            isOnline = state.isOnline,
            isFromCache = state.isFromCache,
            statusMessage = state.statusMessage,
            lastErrorMessage = if (errorCount > 0) state.lastErrorMessage else null,
            unlinkedLocalRecordCount = state.unlinkedLocalRecordCount,
            showLocalMigrationPrompt = state.showLocalMigrationPrompt,
            isMigratingLocalData = state.isMigratingLocalData,
          )
        }
      }
      .stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = SyncStatusUiState(),
      )

  fun activateCloudWorkspace(
    pumpId: String,
    pumpName: String,
    uid: String,
    userName: String,
    permissions: MemberPermissions,
    isOnline: Boolean,
  ) {
    if (pumpId.isBlank() || uid.isBlank()) {
      deactivateToOfflineLocal()
      return
    }
    val previousScope = _activeWorkspaceScope.value
    val previousPerms = currentPermissionsKey
    val wasOnline = internalState.value.isOnline
    val cleanPumpName = pumpName.trim().ifEmpty { "My Petrol Pump" }

    _activeActor.value = uid to userName.trim().ifEmpty { "Pump Member" }
    _effectivePermissions.value = permissions
    currentPermissionsKey = permissions

    val scopeChanged = previousScope != pumpId
    val permissionsChanged = previousPerms != permissions
    val cameOnline = !wasOnline && isOnline

    if (scopeChanged) {
      listenerJob?.cancel()
      syncJob?.cancel()
      pendingOrphanPayments.clear()
      _remoteStockSummaries.value = emptyMap()
      internalState.value =
        CoordinatorInternalState(
          pumpId = pumpId,
          pumpName = cleanPumpName,
          isOnline = isOnline,
          isInitialSyncInProgress = isOnline && remoteDataSource.isAvailable,
        )
      _activeWorkspaceScope.value = pumpId

      scope.launch {
        dao.ensureDefaultsInitialized(pumpId)
        val existingConfig = dao.getWorkspaceConfigSync(pumpId)
        val now = System.currentTimeMillis()
        dao.upsertWorkspaceConfig(
          (existingConfig ?: WorkspaceConfigEntity(workspaceScope = pumpId)).copy(
            stationName = cleanPumpName,
            updatedAtMillis = now,
          )
        )
        val unlinkedLocal = dao.countUnlinkedLocalRecordsSync()
        val dismissed = existingConfig?.localMigrationPromptDismissed ?: false
        val firstErr = dao.getFirstSyncErrorMessage(pumpId)
        internalState.update {
          it.copy(
            unlinkedLocalRecordCount = unlinkedLocal,
            showLocalMigrationPrompt = unlinkedLocal > 0 && !dismissed,
            lastErrorMessage = firstErr,
          )
        }
        startRealTimeListeners(pumpId, permissions)
        if (isOnline && remoteDataSource.isAvailable) {
          performInitialPullAndPush(pumpId, permissions)
        } else {
          internalState.update { it.copy(isInitialSyncInProgress = false) }
        }
      }
    } else {
      internalState.update {
        it.copy(
          pumpName = cleanPumpName,
          isOnline = isOnline,
        )
      }
      if (permissionsChanged) {
        startRealTimeListeners(pumpId, permissions)
      }
      scope.launch {
        val existingConfig = dao.getWorkspaceConfigSync(pumpId)
        if (existingConfig != null && existingConfig.stationName != cleanPumpName) {
          dao.upsertWorkspaceConfig(
            existingConfig.copy(
              stationName = cleanPumpName,
              updatedAtMillis = System.currentTimeMillis(),
            )
          )
        }
        if ((cameOnline || permissionsChanged) && isOnline && remoteDataSource.isAvailable) {
          performInitialPullAndPush(pumpId, permissions)
        }
      }
    }
  }

  fun deactivateToOfflineLocal() {
    listenerJob?.cancel()
    syncJob?.cancel()
    listenerJob = null
    syncJob = null
    currentPermissionsKey = null
    pendingOrphanPayments.clear()
    _remoteStockSummaries.value = emptyMap()
    _activeWorkspaceScope.value = LOCAL_WORKSPACE_SCOPE
    _effectivePermissions.value = MemberPermissions.allEnabled()
    _activeActor.value = "" to ""
    internalState.value = CoordinatorInternalState(isOnline = internalState.value.isOnline)
  }

  fun close() {
    deactivateToOfflineLocal()
    runCatching { scope.coroutineContext[Job]?.cancel() }
  }

  fun updateConnectivity(isOnline: Boolean) {
    val wasOnline = internalState.value.isOnline
    internalState.update { it.copy(isOnline = isOnline) }
    val activeScope = _activeWorkspaceScope.value
    if (!wasOnline && isOnline && activeScope != LOCAL_WORKSPACE_SCOPE && remoteDataSource.isAvailable) {
      scope.launch {
        flushPendingUploads()
      }
    }
  }

  fun notifyLocalMutation() {
    val pumpId = _activeWorkspaceScope.value
    if (pumpId == LOCAL_WORKSPACE_SCOPE || !remoteDataSource.isAvailable) return
    workScheduler.enqueuePendingSync(pumpId)
    if (internalState.value.isOnline) {
      scope.launch {
        flushPendingUploads()
      }
    }
  }

  fun retrySyncNow() {
    val pumpId = _activeWorkspaceScope.value
    if (pumpId == LOCAL_WORKSPACE_SCOPE) return
    scope.launch {
      dao.requeueErroredItems(pumpId)
      internalState.update { it.copy(lastErrorMessage = null, statusMessage = "Retrying sync…") }
      if (remoteDataSource.isAvailable && internalState.value.isOnline) {
        performInitialPullAndPush(pumpId, _effectivePermissions.value)
      } else {
        workScheduler.enqueuePendingSync(pumpId)
      }
    }
  }

  suspend fun importLocalRecordsToPump(): Result<Int> = withContext(ioDispatcher) {
    val pumpId = _activeWorkspaceScope.value
    if (pumpId == LOCAL_WORKSPACE_SCOPE) {
      return@withContext Result.failure(IllegalStateException("No linked cloud petrol pump active"))
    }
    val (uid, name) = _activeActor.value
    internalState.update { it.copy(isMigratingLocalData = true) }
    return@withContext try {
      val migratedCount =
        dao.migrateLocalRecordsToPump(
          targetPumpScope = pumpId,
          actorUid = uid,
          actorName = name.ifBlank { "Pump Member" },
        )
      internalState.update {
        it.copy(
          isMigratingLocalData = false,
          unlinkedLocalRecordCount = 0,
          showLocalMigrationPrompt = false,
          statusMessage =
            if (migratedCount > 0) "Imported $migratedCount local records to pump sync queue"
            else "No new local records to import",
        )
      }
      notifyLocalMutation()
      Result.success(migratedCount)
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      internalState.update { it.copy(isMigratingLocalData = false) }
      Result.failure(t)
    }
  }

  fun keepLocalRecordsSeparate() {
    val pumpId = _activeWorkspaceScope.value
    if (pumpId == LOCAL_WORKSPACE_SCOPE) return
    internalState.update { it.copy(showLocalMigrationPrompt = false) }
    scope.launch {
      val cfg = dao.getWorkspaceConfigSync(pumpId) ?: WorkspaceConfigEntity(workspaceScope = pumpId)
      dao.upsertWorkspaceConfig(
        cfg.copy(
          localMigrationPromptDismissed = true,
          updatedAtMillis = System.currentTimeMillis(),
        )
      )
    }
  }

  suspend fun syncOnceFromWorker(requestedPumpId: String? = null): Boolean = withContext(ioDispatcher) {
    val activeScope = _activeWorkspaceScope.value
    val targetScope =
      if (!requestedPumpId.isNullOrBlank() && requestedPumpId == activeScope) requestedPumpId
      else activeScope
    if (targetScope == LOCAL_WORKSPACE_SCOPE || !remoteDataSource.isAvailable) {
      return@withContext true
    }
    flushPendingUploads()
  }

  private fun startRealTimeListeners(pumpId: String, permissions: MemberPermissions) {
    listenerJob?.cancel()
    if (!remoteDataSource.isAvailable) return
    listenerJob =
      scope.launch {
        remoteDataSource.observeCollections(pumpId, permissions).collect { batch ->
          if (_activeWorkspaceScope.value != pumpId) return@collect
          if (batch.error != null) {
            val isPerm = isPermanentFirestoreError(batch.error)
            if (isPerm) {
              internalState.update {
                it.copy(
                  lastErrorMessage =
                    batch.error.localizedMessage ?: "Permission restricted on one or more sync streams",
                )
              }
            }
            return@collect
          }
          applyRemoteSnapshotBatch(pumpId, batch)
        }
      }
  }

  private suspend fun performInitialPullAndPush(
    pumpId: String,
    permissions: MemberPermissions,
    forceFull: Boolean = false,
  ) {
    syncJob?.cancel()
    syncJob =
      scope.launch {
        internalState.update { it.copy(isInitialSyncInProgress = true) }
        val existingConfig = dao.getWorkspaceConfigSync(pumpId)
        val useDelta =
          !forceFull &&
            existingConfig?.initialSyncCompleted == true &&
            existingConfig.lastSyncAtMillis > 0L
        val pullResult =
          if (useDelta) {
            usageTracker?.recordDeltaPull()
            remoteDataSource.fetchDeltaSnapshot(
              pumpId = pumpId,
              permissions = permissions,
              sinceServerMillis = existingConfig.lastSyncAtMillis,
            )
          } else {
            usageTracker?.recordFullPull()
            remoteDataSource.fetchFullSnapshot(pumpId, permissions)
          }
        pullResult
          .onSuccess { download ->
            if (_activeWorkspaceScope.value == pumpId) {
              applyFullDownload(pumpId, download)
            }
          }
          .onFailure { err ->
            if (!isTransientNetworkError(err)) {
              internalState.update {
                it.copy(lastErrorMessage = err.localizedMessage ?: "Failed to refresh cloud data")
              }
            }
          }
        flushPendingUploads()
        internalState.update { it.copy(isInitialSyncInProgress = false) }
      }
    syncJob?.join()
  }

  private suspend fun applyFullDownload(pumpId: String, download: RemotePumpFullDownload) {
    applyMutex.withLock {
      if (_activeWorkspaceScope.value != pumpId) return
      download.tankConfigs.forEach { dao.applyRemoteTank(it.toEntity(pumpId)) }
      download.sales.forEach { dao.applyRemoteSale(it.toEntity(pumpId)) }
      download.deliveries.forEach { dao.applyRemoteDelivery(it.toEntity(pumpId)) }
      download.adjustments.forEach { dao.applyRemoteAdjustment(it.toEntity(pumpId)) }
      download.expenses.forEach { dao.applyRemoteExpense(it.toEntity(pumpId)) }
      download.creditRecords.forEach { doc ->
        val entity = doc.toEntity(pumpId)
        dao.applyRemoteCreditRecord(entity)
        drainOrphanPaymentsFor(entity.syncId)
      }
      download.creditPayments.forEach { doc ->
        val entity = doc.toEntity(pumpId)
        if (!dao.applyRemoteCreditPayment(entity)) {
          pendingOrphanPayments.getOrPut(entity.creditSyncId) { mutableListOf() }.add(entity)
        }
      }
      download.employees.forEach { dao.applyRemoteEmployee(it.toEntity(pumpId)) }
      download.dailyClosings.forEach { dao.applyRemoteDailyClosing(it.toEntity(pumpId)) }
      download.marginConfigs.forEach { dao.applyRemoteMarginConfig(it.toEntity(pumpId)) }
      download.otherIncomes.forEach { dao.applyRemoteOtherIncome(it.toEntity(pumpId)) }

      if (download.stockSummaries.isNotEmpty()) {
        val nextMap = _remoteStockSummaries.value.toMutableMap()
        download.stockSummaries.forEach { summary ->
          val fuel = FuelType.entries.firstOrNull { it.name == summary.fuelType }
          if (fuel != null) nextMap[fuel] = summary
        }
        _remoteStockSummaries.value = nextMap
      }

      dao.recalculateAllTanks(pumpId)

      val hasRemoteSetupData =
        download.tankConfigs.isNotEmpty() ||
          download.sales.isNotEmpty() ||
          download.deliveries.isNotEmpty() ||
          download.adjustments.isNotEmpty() ||
          download.expenses.isNotEmpty() ||
          download.creditRecords.isNotEmpty()
      val now = System.currentTimeMillis()
      val existingConfig =
        dao.getWorkspaceConfigSync(pumpId) ?: WorkspaceConfigEntity(workspaceScope = pumpId)
      dao.upsertWorkspaceConfig(
        existingConfig.copy(
          setupCompleted = existingConfig.setupCompleted || hasRemoteSetupData,
          lastSyncAtMillis = now,
          initialSyncCompleted = true,
          updatedAtMillis = now,
        )
      )
      usageTracker?.updateLastSync(now)
      internalState.update {
        it.copy(
          lastSyncAtMillis = now,
          isFromCache = false,
          statusMessage = null,
        )
      }
    }
  }

  private suspend fun applyRemoteSnapshotBatch(pumpId: String, batch: RemotePumpSnapshotBatch) {
    applyMutex.withLock {
      if (_activeWorkspaceScope.value != pumpId) return
      var touchesStock = false
      var hasRemoteData = false

      batch.tankConfigs?.let { list ->
        touchesStock = true
        if (list.isNotEmpty()) hasRemoteData = true
        list.forEach { dao.applyRemoteTank(it.toEntity(pumpId)) }
      }
      batch.sales?.let { list ->
        touchesStock = true
        if (list.isNotEmpty()) hasRemoteData = true
        list.forEach { dao.applyRemoteSale(it.toEntity(pumpId)) }
      }
      batch.deliveries?.let { list ->
        touchesStock = true
        if (list.isNotEmpty()) hasRemoteData = true
        list.forEach { dao.applyRemoteDelivery(it.toEntity(pumpId)) }
      }
      batch.adjustments?.let { list ->
        touchesStock = true
        if (list.isNotEmpty()) hasRemoteData = true
        list.forEach { dao.applyRemoteAdjustment(it.toEntity(pumpId)) }
      }
      batch.expenses?.let { list ->
        if (list.isNotEmpty()) hasRemoteData = true
        list.forEach { dao.applyRemoteExpense(it.toEntity(pumpId)) }
      }
      batch.creditRecords?.let { list ->
        if (list.isNotEmpty()) hasRemoteData = true
        list.forEach { doc ->
          val entity = doc.toEntity(pumpId)
          dao.applyRemoteCreditRecord(entity)
          drainOrphanPaymentsFor(entity.syncId)
        }
      }
      batch.creditPayments?.let { list ->
        list.forEach { doc ->
          val entity = doc.toEntity(pumpId)
          if (!dao.applyRemoteCreditPayment(entity)) {
            pendingOrphanPayments.getOrPut(entity.creditSyncId) { mutableListOf() }.add(entity)
          }
        }
      }
      batch.employees?.let { list ->
        list.forEach { dao.applyRemoteEmployee(it.toEntity(pumpId)) }
      }
      batch.dailyClosings?.let { list ->
        list.forEach { dao.applyRemoteDailyClosing(it.toEntity(pumpId)) }
      }
      batch.marginConfigs?.let { list ->
        list.forEach { dao.applyRemoteMarginConfig(it.toEntity(pumpId)) }
      }
      batch.otherIncomes?.let { list ->
        list.forEach { dao.applyRemoteOtherIncome(it.toEntity(pumpId)) }
      }
      batch.stockSummaries?.let { list ->
        if (list.isNotEmpty()) {
          val nextMap = _remoteStockSummaries.value.toMutableMap()
          list.forEach { summary ->
            val fuel = FuelType.entries.firstOrNull { it.name == summary.fuelType }
            if (fuel != null) nextMap[fuel] = summary
          }
          _remoteStockSummaries.value = nextMap
        }
      }

      if (touchesStock) {
        dao.recalculateAllTanks(pumpId)
      }

      val now = System.currentTimeMillis()
      val existingConfig =
        dao.getWorkspaceConfigSync(pumpId) ?: WorkspaceConfigEntity(workspaceScope = pumpId)
      val shouldCompleteSetup = existingConfig.setupCompleted || hasRemoteData
      if (!batch.fromCache || shouldCompleteSetup != existingConfig.setupCompleted) {
        dao.upsertWorkspaceConfig(
          existingConfig.copy(
            setupCompleted = shouldCompleteSetup,
            lastSyncAtMillis = if (!batch.fromCache) now else existingConfig.lastSyncAtMillis,
            updatedAtMillis = now,
          )
        )
      }
      if (!batch.fromCache) {
        usageTracker?.updateLastSync(now)
      }
      internalState.update {
        it.copy(
          isFromCache = batch.fromCache,
          lastSyncAtMillis = if (!batch.fromCache) now else it.lastSyncAtMillis,
        )
      }
    }
  }

  private suspend fun drainOrphanPaymentsFor(creditSyncId: String) {
    val waiting = pendingOrphanPayments.remove(creditSyncId) ?: return
    waiting.forEach { pay -> dao.applyRemoteCreditPayment(pay) }
  }

  suspend fun flushPendingUploads(): Boolean = flushMutex.withLock {
    val pumpId = _activeWorkspaceScope.value
    val (uid, rawName) = _activeActor.value
    val actorName = rawName.ifBlank { "Pump Member" }
    val permissions = _effectivePermissions.value
    if (pumpId == LOCAL_WORKSPACE_SCOPE || uid.isBlank() || !remoteDataSource.isAvailable) {
      return@withLock true
    }
    if (!internalState.value.isOnline) {
      return@withLock false
    }

    internalState.update { it.copy(isFlushing = true) }
    var hadTransientFailure = false

    suspend fun <T> processItem(
      item: T,
      allowed: Boolean,
      deniedMessage: String,
      syncIdOf: (T) -> String,
      clientUpdatedOf: (T) -> Long,
      upload: suspend () -> Result<Long>,
      markSynced: suspend (String, Long, Long) -> Unit,
      markError: suspend (String, Long, String) -> Unit,
    ) {
      val syncId = syncIdOf(item)
      val clientUpdated = clientUpdatedOf(item)
      if (!allowed) {
        markError(syncId, clientUpdated, deniedMessage)
        return
      }
      val res = upload()
      res
        .onSuccess { serverMs -> markSynced(syncId, clientUpdated, serverMs) }
        .onFailure { err ->
          if (isPermanentFirestoreError(err)) {
            markError(
              syncId,
              clientUpdated,
              err.localizedMessage ?: "Permission or validation error while syncing",
            )
          } else {
            hadTransientFailure = true
          }
        }
    }

    try {
      // 1. Tank config
      dao.getPendingTanksSync(pumpId).forEach { tank ->
        processItem(
          item = tank,
          allowed = permissions.canManageSettings,
          deniedMessage = "Settings permission required to update tank configuration",
          syncIdOf = { it.syncId },
          clientUpdatedOf = { it.clientUpdatedAtMillis },
          upload = { remoteDataSource.upsertTankConfigAndSummary(pumpId, tank, uid, actorName) },
          markSynced = { id, cu, sm -> dao.markTankSynced(pumpId, id, cu, sm) },
          markError = { id, cu, msg -> dao.markTankSyncError(pumpId, id, cu, msg) },
        )
      }

      // 2. Sales
      dao.getPendingSalesSync(pumpId).forEach { sale ->
        processItem(
          item = sale,
          allowed = permissions.canRecordSales,
          deniedMessage = "Sales permission required to sync sale entries",
          syncIdOf = { it.syncId },
          clientUpdatedOf = { it.clientUpdatedAtMillis },
          upload = { remoteDataSource.upsertSaleAndSummary(pumpId, sale, uid, actorName) },
          markSynced = { id, cu, sm -> dao.markSaleSynced(pumpId, id, cu, sm) },
          markError = { id, cu, msg -> dao.markSaleSyncError(pumpId, id, cu, msg) },
        )
      }

      // 3. Deliveries
      dao.getPendingDeliveriesSync(pumpId).forEach { delivery ->
        processItem(
          item = delivery,
          allowed = permissions.canManageStock,
          deniedMessage = "Stock permission required to sync fuel refills",
          syncIdOf = { it.syncId },
          clientUpdatedOf = { it.clientUpdatedAtMillis },
          upload = { remoteDataSource.upsertDeliveryAndSummary(pumpId, delivery, uid, actorName) },
          markSynced = { id, cu, sm -> dao.markDeliverySynced(pumpId, id, cu, sm) },
          markError = { id, cu, msg -> dao.markDeliverySyncError(pumpId, id, cu, msg) },
        )
      }

      // 4. Stock Adjustments
      dao.getPendingAdjustmentsSync(pumpId).forEach { adj ->
        processItem(
          item = adj,
          allowed = permissions.canManageStock,
          deniedMessage = "Stock permission required to sync dip adjustments",
          syncIdOf = { it.syncId },
          clientUpdatedOf = { it.clientUpdatedAtMillis },
          upload = { remoteDataSource.upsertAdjustmentAndSummary(pumpId, adj, uid, actorName) },
          markSynced = { id, cu, sm -> dao.markAdjustmentSynced(pumpId, id, cu, sm) },
          markError = { id, cu, msg -> dao.markAdjustmentSyncError(pumpId, id, cu, msg) },
        )
      }

      // 5. Expenses
      dao.getPendingExpensesSync(pumpId).forEach { exp ->
        processItem(
          item = exp,
          allowed = permissions.canManageExpenses,
          deniedMessage = "Expenses permission required to sync expense entries",
          syncIdOf = { it.syncId },
          clientUpdatedOf = { it.clientUpdatedAtMillis },
          upload = { remoteDataSource.upsertExpense(pumpId, exp, uid, actorName) },
          markSynced = { id, cu, sm -> dao.markExpenseSynced(pumpId, id, cu, sm) },
          markError = { id, cu, msg -> dao.markExpenseSyncError(pumpId, id, cu, msg) },
        )
      }

      // 6. Credit Records (MUST flush before child Credit Payments!)
      dao.getPendingCreditRecordsSync(pumpId).forEach { rec ->
        processItem(
          item = rec,
          allowed = permissions.canManageCredit,
          deniedMessage = "Credit permission required to sync credit records",
          syncIdOf = { it.syncId },
          clientUpdatedOf = { it.clientUpdatedAtMillis },
          upload = { remoteDataSource.upsertCreditRecord(pumpId, rec, uid, actorName) },
          markSynced = { id, cu, sm -> dao.markCreditRecordSynced(pumpId, id, cu, sm) },
          markError = { id, cu, msg -> dao.markCreditRecordSyncError(pumpId, id, cu, msg) },
        )
      }

      // 7. Credit Payments
      dao.getPendingCreditPaymentsSync(pumpId).forEach { pay ->
        processItem(
          item = pay,
          allowed = permissions.canManageCredit,
          deniedMessage = "Credit permission required to sync credit payments",
          syncIdOf = { it.syncId },
          clientUpdatedOf = { it.clientUpdatedAtMillis },
          upload = { remoteDataSource.upsertCreditPayment(pumpId, pay, uid, actorName) },
          markSynced = { id, cu, sm -> dao.markCreditPaymentSynced(pumpId, id, cu, sm) },
          markError = { id, cu, msg -> dao.markCreditPaymentSyncError(pumpId, id, cu, msg) },
        )
      }

      // 8. Employees (non-photo fields only)
      dao.getPendingEmployeesSync(pumpId).forEach { emp ->
        processItem(
          item = emp,
          allowed = permissions.canManageEmployees,
          deniedMessage = "Staff permission required to sync employee records",
          syncIdOf = { it.syncId },
          clientUpdatedOf = { it.clientUpdatedAtMillis },
          upload = { remoteDataSource.upsertEmployee(pumpId, emp, uid, actorName) },
          markSynced = { id, cu, sm -> dao.markEmployeeSynced(pumpId, id, cu, sm) },
          markError = { id, cu, msg -> dao.markEmployeeSyncError(pumpId, id, cu, msg) },
        )
      }

      // 9. Daily Closings
      dao.getPendingDailyClosingsSync(pumpId).forEach { closing ->
        processItem(
          item = closing,
          allowed = permissions.canViewReports,
          deniedMessage = "Reports permission required to sync daily closing records",
          syncIdOf = { it.syncId },
          clientUpdatedOf = { it.clientUpdatedAtMillis },
          upload = { remoteDataSource.upsertDailyClosing(pumpId, closing, uid, actorName) },
          markSynced = { id, cu, sm -> dao.markDailyClosingSynced(pumpId, id, cu, sm) },
          markError = { id, cu, msg -> dao.markDailyClosingSyncError(pumpId, id, cu, msg) },
        )
      }

      // 10. Margin Configs
      dao.getPendingMarginConfigsSync(pumpId).forEach { margin ->
        processItem(
          item = margin,
          allowed = permissions.canViewProfit || permissions.canViewReports,
          deniedMessage = "Profit/Reports permission required to sync fuel margins",
          syncIdOf = { it.syncId },
          clientUpdatedOf = { it.clientUpdatedAtMillis },
          upload = { remoteDataSource.upsertMarginConfig(pumpId, margin, uid, actorName) },
          markSynced = { id, cu, sm -> dao.markMarginConfigSynced(pumpId, id, cu, sm) },
          markError = { id, cu, msg -> dao.markMarginConfigSyncError(pumpId, id, cu, msg) },
        )
      }

      // 11. Other Incomes
      dao.getPendingOtherIncomesSync(pumpId).forEach { income ->
        processItem(
          item = income,
          allowed = permissions.canViewProfit || permissions.canViewReports,
          deniedMessage = "Profit/Reports permission required to sync other income entries",
          syncIdOf = { it.syncId },
          clientUpdatedOf = { it.clientUpdatedAtMillis },
          upload = { remoteDataSource.upsertOtherIncome(pumpId, income, uid, actorName) },
          markSynced = { id, cu, sm -> dao.markOtherIncomeSynced(pumpId, id, cu, sm) },
          markError = { id, cu, msg -> dao.markOtherIncomeSyncError(pumpId, id, cu, msg) },
        )
      }

      val now = System.currentTimeMillis()
      val cfg = dao.getWorkspaceConfigSync(pumpId) ?: WorkspaceConfigEntity(workspaceScope = pumpId)
      if (!hadTransientFailure) {
        dao.upsertWorkspaceConfig(cfg.copy(lastSyncAtMillis = now, updatedAtMillis = now))
        usageTracker?.updateLastSync(now)
      }
      val firstErr = dao.getFirstSyncErrorMessage(pumpId)
      internalState.update {
        it.copy(
          isFlushing = false,
          lastSyncAtMillis = if (!hadTransientFailure) now else it.lastSyncAtMillis,
          lastErrorMessage = firstErr,
          statusMessage = null,
        )
      }
      return@withLock !hadTransientFailure
    } catch (ce: CancellationException) {
      internalState.update { it.copy(isFlushing = false) }
      throw ce
    } catch (t: Throwable) {
      internalState.update {
        it.copy(
          isFlushing = false,
          lastErrorMessage = if (isTransientNetworkError(t)) it.lastErrorMessage else t.localizedMessage,
        )
      }
      return@withLock false
    }
  }

  private fun isPermanentFirestoreError(t: Throwable): Boolean {
    val causes = generateSequence(t) { it.cause }.toList()
    if (causes.any { it is IllegalArgumentException }) return true
    val fsErr = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull() ?: return false
    return when (fsErr.code) {
      FirebaseFirestoreException.Code.PERMISSION_DENIED,
      FirebaseFirestoreException.Code.INVALID_ARGUMENT,
      FirebaseFirestoreException.Code.FAILED_PRECONDITION -> true
      else -> false
    }
  }

  private fun isTransientNetworkError(t: Throwable): Boolean {
    val causes = generateSequence(t) { it.cause }.toList()
    if (causes.any { it is FirebaseNetworkException }) return true
    val fsErr = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull() ?: return false
    return when (fsErr.code) {
      FirebaseFirestoreException.Code.UNAVAILABLE,
      FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> true
      else -> false
    }
  }
}
