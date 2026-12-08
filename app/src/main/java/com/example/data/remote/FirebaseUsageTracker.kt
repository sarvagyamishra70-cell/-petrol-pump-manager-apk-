package com.example.data.remote

import android.content.Context
import android.content.SharedPreferences
import com.example.data.local.FuelDeskDao
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Tracks actual observed Firebase / Firestore operations and local SQLite + export cache footprint.
 * Strictly reports real observed counts and disk sizes — never fabricated billing or cost estimates.
 */
data class FirebaseUsageSnapshot(
  val firestoreReads: Long = 0L,
  val firestoreWrites: Long = 0L,
  val firestoreDeletes: Long = 0L,
  val listenerDeliveries: Long = 0L,
  val listenerDocsProcessed: Long = 0L,
  val fullSyncPulls: Long = 0L,
  val deltaSyncPulls: Long = 0L,
  val authOperations: Long = 0L,
  val lastSyncAtMillis: Long = 0L,
  val lastResetAtMillis: Long = 0L,
  val roomDbBytes: Long = 0L,
  val exportCacheBytes: Long = 0L,
  val exportCacheFilesCount: Int = 0,
  val activeLocalRecordsCount: Int = 0,
  val pendingSyncCount: Int = 0,
  val syncedTombstoneCount: Int = 0,
) {
  val totalFirestoreOps: Long
    get() = firestoreReads + firestoreWrites + firestoreDeletes

  val totalLocalStorageBytes: Long
    get() = roomDbBytes + exportCacheBytes
}

class FirebaseUsageTracker(
  context: Context? = null,
  private val dbName: String = DEFAULT_DB_NAME,
) {
  private val appContext = context?.applicationContext
  private val prefs: SharedPreferences? =
    appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val reads = AtomicLong(prefs?.getLong(KEY_READS, 0L) ?: 0L)
  private val writes = AtomicLong(prefs?.getLong(KEY_WRITES, 0L) ?: 0L)
  private val deletes = AtomicLong(prefs?.getLong(KEY_DELETES, 0L) ?: 0L)
  private val listenerEvents = AtomicLong(prefs?.getLong(KEY_LISTENER_EVENTS, 0L) ?: 0L)
  private val listenerDocs = AtomicLong(prefs?.getLong(KEY_LISTENER_DOCS, 0L) ?: 0L)
  private val fullPulls = AtomicLong(prefs?.getLong(KEY_FULL_PULLS, 0L) ?: 0L)
  private val deltaPulls = AtomicLong(prefs?.getLong(KEY_DELTA_PULLS, 0L) ?: 0L)
  private val authOps = AtomicLong(prefs?.getLong(KEY_AUTH_OPS, 0L) ?: 0L)
  private val lastSyncMs = AtomicLong(prefs?.getLong(KEY_LAST_SYNC_MS, 0L) ?: 0L)
  private val lastResetMs =
    AtomicLong(prefs?.getLong(KEY_LAST_RESET_MS, System.currentTimeMillis()) ?: System.currentTimeMillis())

  private val _snapshot = MutableStateFlow(buildCounterSnapshot())
  val snapshot: StateFlow<FirebaseUsageSnapshot> = _snapshot.asStateFlow()

  fun recordReads(count: Long) {
    if (count <= 0L) return
    val next = reads.addAndGet(count)
    prefs?.edit()?.putLong(KEY_READS, next)?.apply()
    emitCounterUpdate()
  }

  fun recordWrites(count: Long) {
    if (count <= 0L) return
    val next = writes.addAndGet(count)
    prefs?.edit()?.putLong(KEY_WRITES, next)?.apply()
    emitCounterUpdate()
  }

  fun recordDeletes(count: Long) {
    if (count <= 0L) return
    val next = deletes.addAndGet(count)
    prefs?.edit()?.putLong(KEY_DELETES, next)?.apply()
    emitCounterUpdate()
  }

  fun recordListenerEvent(docsChangedCount: Int) {
    val events = listenerEvents.incrementAndGet()
    val docs = listenerDocs.addAndGet(docsChangedCount.coerceAtLeast(0).toLong())
    if (docsChangedCount > 0) {
      val nextReads = reads.addAndGet(docsChangedCount.toLong())
      prefs?.edit()
        ?.putLong(KEY_LISTENER_EVENTS, events)
        ?.putLong(KEY_LISTENER_DOCS, docs)
        ?.putLong(KEY_READS, nextReads)
        ?.apply()
    } else {
      prefs?.edit()
        ?.putLong(KEY_LISTENER_EVENTS, events)
        ?.putLong(KEY_LISTENER_DOCS, docs)
        ?.apply()
    }
    emitCounterUpdate()
  }

  fun recordFullPull() {
    val next = fullPulls.incrementAndGet()
    prefs?.edit()?.putLong(KEY_FULL_PULLS, next)?.apply()
    emitCounterUpdate()
  }

  fun recordDeltaPull() {
    val next = deltaPulls.incrementAndGet()
    prefs?.edit()?.putLong(KEY_DELTA_PULLS, next)?.apply()
    emitCounterUpdate()
  }

  fun recordAuthOperation(count: Long = 1L) {
    if (count <= 0L) return
    val next = authOps.addAndGet(count)
    prefs?.edit()?.putLong(KEY_AUTH_OPS, next)?.apply()
    emitCounterUpdate()
  }

  fun updateLastSync(timestampMillis: Long) {
    if (timestampMillis <= 0L) return
    lastSyncMs.set(timestampMillis)
    prefs?.edit()?.putLong(KEY_LAST_SYNC_MS, timestampMillis)?.apply()
    emitCounterUpdate()
  }

  fun resetSessionCounters() {
    val now = System.currentTimeMillis()
    reads.set(0L)
    writes.set(0L)
    deletes.set(0L)
    listenerEvents.set(0L)
    listenerDocs.set(0L)
    fullPulls.set(0L)
    deltaPulls.set(0L)
    authOps.set(0L)
    lastResetMs.set(now)
    prefs?.edit()
      ?.putLong(KEY_READS, 0L)
      ?.putLong(KEY_WRITES, 0L)
      ?.putLong(KEY_DELETES, 0L)
      ?.putLong(KEY_LISTENER_EVENTS, 0L)
      ?.putLong(KEY_LISTENER_DOCS, 0L)
      ?.putLong(KEY_FULL_PULLS, 0L)
      ?.putLong(KEY_DELTA_PULLS, 0L)
      ?.putLong(KEY_AUTH_OPS, 0L)
      ?.putLong(KEY_LAST_RESET_MS, now)
      ?.apply()
    emitCounterUpdate()
  }

  suspend fun refreshStorageDiagnostics(
    dao: FuelDeskDao,
    activeScope: String,
    contextOverride: Context? = null,
  ): FirebaseUsageSnapshot = withContext(Dispatchers.IO) {
    val ctx = contextOverride?.applicationContext ?: appContext
    val dbBytes =
      if (ctx != null) {
        val dbFile = ctx.getDatabasePath(dbName)
        listOf(
          dbFile,
          File("${dbFile.absolutePath}-wal"),
          File("${dbFile.absolutePath}-shm"),
        ).sumOf { file -> if (file.exists() && file.isFile) file.length() else 0L }
      } else {
        0L
      }

    var cacheBytes = 0L
    var cacheFiles = 0
    if (ctx != null) {
      val exportsDir = File(ctx.cacheDir, EXPORTS_DIR)
      if (exportsDir.exists() && exportsDir.isDirectory) {
        exportsDir.listFiles()?.forEach { file ->
          if (file.isFile) {
            cacheFiles++
            cacheBytes += file.length()
          }
        }
      }
    }

    val activeRecords = runCatching { dao.countActiveRecordsInScope(activeScope) }.getOrDefault(0)
    val pendingSync = runCatching { dao.countPendingAndErrorSyncInScope(activeScope) }.getOrDefault(0)
    val syncedTombstones = runCatching { dao.countSyncedTombstonesInScope(activeScope) }.getOrDefault(0)

    val updated =
      buildCounterSnapshot().copy(
        roomDbBytes = dbBytes,
        exportCacheBytes = cacheBytes,
        exportCacheFilesCount = cacheFiles,
        activeLocalRecordsCount = activeRecords,
        pendingSyncCount = pendingSync,
        syncedTombstoneCount = syncedTombstones,
      )
    _snapshot.value = updated
    updated
  }

  private fun emitCounterUpdate() {
    _snapshot.update { current ->
      current.copy(
        firestoreReads = reads.get(),
        firestoreWrites = writes.get(),
        firestoreDeletes = deletes.get(),
        listenerDeliveries = listenerEvents.get(),
        listenerDocsProcessed = listenerDocs.get(),
        fullSyncPulls = fullPulls.get(),
        deltaSyncPulls = deltaPulls.get(),
        authOperations = authOps.get(),
        lastSyncAtMillis = lastSyncMs.get(),
        lastResetAtMillis = lastResetMs.get(),
      )
    }
  }

  private fun buildCounterSnapshot(): FirebaseUsageSnapshot =
    FirebaseUsageSnapshot(
      firestoreReads = reads.get(),
      firestoreWrites = writes.get(),
      firestoreDeletes = deletes.get(),
      listenerDeliveries = listenerEvents.get(),
      listenerDocsProcessed = listenerDocs.get(),
      fullSyncPulls = fullPulls.get(),
      deltaSyncPulls = deltaPulls.get(),
      authOperations = authOps.get(),
      lastSyncAtMillis = lastSyncMs.get(),
      lastResetAtMillis = lastResetMs.get(),
    )

  companion object {
    const val DEFAULT_DB_NAME = "fueldesk_offline.db"
    private const val EXPORTS_DIR = "exports"
    private const val PREFS_NAME = "fueldesk_firebase_usage"
    private const val KEY_READS = "reads"
    private const val KEY_WRITES = "writes"
    private const val KEY_DELETES = "deletes"
    private const val KEY_LISTENER_EVENTS = "listener_events"
    private const val KEY_LISTENER_DOCS = "listener_docs"
    private const val KEY_FULL_PULLS = "full_pulls"
    private const val KEY_DELTA_PULLS = "delta_pulls"
    private const val KEY_AUTH_OPS = "auth_ops"
    private const val KEY_LAST_SYNC_MS = "last_sync_ms"
    private const val KEY_LAST_RESET_MS = "last_reset_ms"
  }
}
