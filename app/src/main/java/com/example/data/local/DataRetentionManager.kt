package com.example.data.local

import android.content.Context
import com.example.data.model.LOCAL_WORKSPACE_SCOPE
import com.example.data.remote.PumpSyncRemoteDataSource
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Manages the 6-month (180-day) data retention and cleanup workflow.
 *
 * Strict safety rules:
 * - Only temporary, expired, and already-synced soft-delete tombstones older than 180 days, plus
 *   stale temporary export cache files, are eligible for cleanup.
 * - Active business records (`isDeleted = 0`), active credit records, tank configs, and pending/error
 *   sync items are NEVER modified or deleted.
 * - No deletion occurs until the user explicitly reviews the CleanupPreview and confirms execution.
 * - Cleanup is strictly isolated to the provided `activeScope`.
 */
data class CleanupPreview(
  val workspaceScope: String,
  val cutoffMillis: Long,
  val retentionDays: Int = DataRetentionManager.RETENTION_DAYS,
  val syncedTombstonesCount: Int = 0,
  val tombstoneCounts: TombstonePurgeCounts = TombstonePurgeCounts(),
  val expiredExportFilesCount: Int = 0,
  val estimatedExportBytesFreed: Long = 0L,
  val estimatedLocalDbBytesFreed: Long = 0L,
  val isCloudWorkspace: Boolean = false,
  val canPurgeCloudData: Boolean = false,
  val cloudPurgeAvailableNow: Boolean = false,
  val activeBusinessRecordsPreserved: Int = 0,
  val pendingSyncRecordsPreserved: Int = 0,
) {
  val totalLocalEligibleItems: Int
    get() = syncedTombstonesCount + expiredExportFilesCount

  val totalEstimatedBytesFreed: Long
    get() = estimatedExportBytesFreed + estimatedLocalDbBytesFreed

  val hasAnythingToCleanLocally: Boolean
    get() = totalLocalEligibleItems > 0
}

data class CleanupExecutionResult(
  val workspaceScope: String,
  val purgedLocalTombstones: Int = 0,
  val deletedExportFiles: Int = 0,
  val purgedCloudTombstones: Int = 0,
  val estimatedBytesFreed: Long = 0L,
  val cloudCleanupError: String? = null,
) {
  val totalItemsCleaned: Int
    get() = purgedLocalTombstones + deletedExportFiles + purgedCloudTombstones
}

class DataRetentionManager(
  private val context: Context,
  private val dao: FuelDeskDao,
  private val remoteDataSource: PumpSyncRemoteDataSource? = null,
) {
  private val appContext = context.applicationContext

  suspend fun previewCleanup(
    activeScope: String,
    isOwner: Boolean,
    isOnline: Boolean,
    nowMillis: Long = System.currentTimeMillis(),
  ): CleanupPreview = withContext(Dispatchers.IO) {
    val cutoffMillis = computeCutoffMillis(nowMillis)
    val tombstoneCounts = dao.countExpiredTombstonesInScope(activeScope, cutoffMillis)
    val exportStats = inspectOldExportCacheFiles(cutoffMillis)
    val activePreserved = runCatching { dao.countActiveRecordsInScope(activeScope) }.getOrDefault(0)
    val pendingPreserved =
      runCatching { dao.countPendingAndErrorSyncInScope(activeScope) }.getOrDefault(0)

    val isCloud = activeScope != LOCAL_WORKSPACE_SCOPE
    val canPurgeCloud = isCloud && isOwner
    val cloudAvailable = canPurgeCloud && isOnline && (remoteDataSource?.isAvailable == true)

    CleanupPreview(
      workspaceScope = activeScope,
      cutoffMillis = cutoffMillis,
      retentionDays = RETENTION_DAYS,
      syncedTombstonesCount = tombstoneCounts.totalCount,
      tombstoneCounts = tombstoneCounts,
      expiredExportFilesCount = exportStats.count,
      estimatedExportBytesFreed = exportStats.totalBytes,
      estimatedLocalDbBytesFreed = tombstoneCounts.totalCount.toLong() * ESTIMATED_BYTES_PER_TOMBSTONE_ROW,
      isCloudWorkspace = isCloud,
      canPurgeCloudData = canPurgeCloud,
      cloudPurgeAvailableNow = cloudAvailable,
      activeBusinessRecordsPreserved = activePreserved,
      pendingSyncRecordsPreserved = pendingPreserved,
    )
  }

  suspend fun executeConfirmedCleanup(
    activeScope: String,
    ownerUid: String,
    isOwner: Boolean,
    isOnline: Boolean,
    includeCloudPurge: Boolean,
    nowMillis: Long = System.currentTimeMillis(),
  ): CleanupExecutionResult = withContext(Dispatchers.IO) {
    val cutoffMillis = computeCutoffMillis(nowMillis)
    val purgedCounts = dao.purgeExpiredTombstonesInScope(activeScope, cutoffMillis)
    val exportCleanup = deleteOldExportCacheFiles(cutoffMillis)

    var purgedCloudDocs = 0
    var cloudError: String? = null

    if (includeCloudPurge && activeScope != LOCAL_WORKSPACE_SCOPE && isOwner && isOnline) {
      if (remoteDataSource?.isAvailable == true) {
        remoteDataSource.purgeOldTombstones(activeScope, cutoffMillis)
          .onSuccess { purgedCloudDocs = it }
          .onFailure { cloudError = it.localizedMessage ?: "Cloud tombstone cleanup failed" }
      }
    }

    val bytesFreed =
      exportCleanup.totalBytes +
        (purgedCounts.totalCount.toLong() * ESTIMATED_BYTES_PER_TOMBSTONE_ROW)

    CleanupExecutionResult(
      workspaceScope = activeScope,
      purgedLocalTombstones = purgedCounts.totalCount,
      deletedExportFiles = exportCleanup.count,
      purgedCloudTombstones = purgedCloudDocs,
      estimatedBytesFreed = bytesFreed,
      cloudCleanupError = cloudError,
    )
  }

  private fun inspectOldExportCacheFiles(cutoffMillis: Long): ExportFileStats {
    val exportsDir = File(appContext.cacheDir, EXPORTS_DIR)
    if (!exportsDir.exists() || !exportsDir.isDirectory) return ExportFileStats()
    var count = 0
    var bytes = 0L
    exportsDir.listFiles()?.forEach { file ->
      if (isEligibleTempExportFile(file, cutoffMillis)) {
        count++
        bytes += file.length()
      }
    }
    return ExportFileStats(count = count, totalBytes = bytes)
  }

  private fun deleteOldExportCacheFiles(cutoffMillis: Long): ExportFileStats {
    val exportsDir = File(appContext.cacheDir, EXPORTS_DIR)
    if (!exportsDir.exists() || !exportsDir.isDirectory) return ExportFileStats()
    var count = 0
    var bytes = 0L
    exportsDir.listFiles()?.forEach { file ->
      if (isEligibleTempExportFile(file, cutoffMillis)) {
        val len = file.length()
        if (runCatching { file.delete() }.getOrDefault(false)) {
          count++
          bytes += len
        }
      }
    }
    return ExportFileStats(count = count, totalBytes = bytes)
  }

  private fun isEligibleTempExportFile(file: File, cutoffMillis: Long): Boolean {
    if (!file.isFile) return false
    val lower = file.name.lowercase()
    val isTempExport =
      lower.endsWith(".pdf") ||
        lower.endsWith(".xlsx") ||
        lower.endsWith(".csv") ||
        lower.endsWith(".json") ||
        lower.endsWith(".tmp")
    return isTempExport && file.lastModified() > 0L && file.lastModified() < cutoffMillis
  }

  private data class ExportFileStats(
    val count: Int = 0,
    val totalBytes: Long = 0L,
  )

  companion object {
    const val RETENTION_DAYS = 180
    const val RETENTION_WINDOW_MILLIS = RETENTION_DAYS * 24L * 60L * 60L * 1000L
    private const val EXPORTS_DIR = "exports"
    private const val ESTIMATED_BYTES_PER_TOMBSTONE_ROW = 512L

    fun computeCutoffMillis(nowMillis: Long = System.currentTimeMillis()): Long =
      (nowMillis - RETENTION_WINDOW_MILLIS).coerceAtLeast(0L)
  }
}
