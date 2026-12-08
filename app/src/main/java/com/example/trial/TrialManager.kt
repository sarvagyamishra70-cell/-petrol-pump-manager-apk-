package com.example.trial

import android.content.Context
import android.os.SystemClock
import com.example.data.repository.FuelDeskRepository
import com.example.util.WorkerPhotoUtils
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Isolated offline 7-day trial lifecycle manager.
 *
 * Guarantees:
 * - Auto-activates once on first launch and persists the activation timestamp permanently.
 * - Survives restarts, screen navigation, and in-app "Reset All Local Data".
 * - Prevents clock rollback from extending or re-activating an expired trial.
 * - Manages the 1-day expiry warning popup without repeating on screen switches.
 * - Locks the app permanently after expiration and safely purges trial app data on export/choice.
 */
class TrialManager
internal constructor(
  context: Context,
  private val timeSource: TrialTimeSource = SystemTrialTimeSource,
  private val trialDurationMsProvider: () -> Long = { TrialConfig.trialDurationMs },
  private val warningThresholdMsProvider: () -> Long = { TrialConfig.warningThresholdMs },
  private val reminderCooldownMsProvider: () -> Long = { TrialConfig.warningReminderCooldownMs },
) {
  interface TrialTimeSource {
    fun currentTimeMillis(): Long

    fun elapsedRealtimeMillis(): Long
  }

  private object SystemTrialTimeSource : TrialTimeSource {
    override fun currentTimeMillis(): Long = System.currentTimeMillis()

    override fun elapsedRealtimeMillis(): Long = SystemClock.elapsedRealtime()
  }

  private val appContext = context.applicationContext
  private val persistence = TrialPersistence(appContext)
  private var dismissedWarningInSession: Boolean = false

  private val _trialState: MutableStateFlow<TrialSnapshot> =
    MutableStateFlow(evaluateAndPersistLocked(updateSessionDismiss = false))
  val trialState: StateFlow<TrialSnapshot> = _trialState.asStateFlow()

  @Synchronized
  fun refresh(): TrialSnapshot {
    val snapshot = evaluateAndPersistLocked(updateSessionDismiss = false)
    _trialState.value = snapshot
    return snapshot
  }

  /**
   * Called once on fresh Activity creation (savedInstanceState == null), allowing the
   * 1-day expiry reminder popup to appear again on a new launch without nagging on screen switches.
   */
  @Synchronized
  fun onFreshAppLaunch(): TrialSnapshot {
    dismissedWarningInSession = false
    val snapshot = evaluateAndPersistLocked(updateSessionDismiss = false)
    _trialState.value = snapshot
    return snapshot
  }

  @Synchronized
  fun dismissWarningForSession(): TrialSnapshot {
    dismissedWarningInSession = true
    val nowWall = timeSource.currentTimeMillis()
    val nowElapsed = timeSource.elapsedRealtimeMillis()
    val existing = persistence.loadConsensusRecord()
    if (existing != null) {
      val effectiveNow = computeEffectiveNow(existing, nowWall, nowElapsed)
      persistence.saveRecord(
        existing.copy(
          highestSeenWallMs = maxOf(existing.highestSeenWallMs, effectiveNow),
          lastElapsedRealtimeMs = nowElapsed,
          lastWarningDismissedAtMs = effectiveNow,
        )
      )
    }
    val snapshot = evaluateAndPersistLocked(updateSessionDismiss = false)
    _trialState.value = snapshot
    return snapshot
  }

  @Synchronized
  fun markDataDeletedAfterExpiry(): TrialSnapshot {
    val existing = persistence.loadConsensusRecord()
    if (existing != null) {
      persistence.saveRecord(
        existing.copy(
          permanentlyExpired = true,
          dataDeletedAfterExpiry = true,
        )
      )
    }
    val snapshot = evaluateAndPersistLocked(updateSessionDismiss = false)
    _trialState.value = snapshot
    return snapshot
  }

  /**
   * Deletes all Petrol Pump trial data (Room records, worker photos, cached exports)
   * while permanently preserving the expired trial lock so a second trial cannot begin.
   */
  suspend fun purgeAllTrialAppData(repository: FuelDeskRepository): TrialSnapshot {
    withContext(Dispatchers.IO) {
      WorkerPhotoUtils.clearAllWorkerPhotos(appContext)
      File(appContext.cacheDir, "exports").deleteRecursively()
    }
    repository.resetAllData()
    return markDataDeletedAfterExpiry()
  }

  private fun evaluateAndPersistLocked(updateSessionDismiss: Boolean): TrialSnapshot {
    val durationMs = trialDurationMsProvider().coerceAtLeast(1_000L)
    val warningThresholdMs = warningThresholdMsProvider().coerceAtLeast(1_000L)
    val reminderCooldownMs = reminderCooldownMsProvider().coerceAtLeast(1_000L)
    val nowWall = timeSource.currentTimeMillis()
    val nowElapsed = timeSource.elapsedRealtimeMillis()

    val existing = persistence.loadConsensusRecord()
    val record =
      if (existing == null) {
        val created =
          TrialAnchorRecord(
            activationWallMs = nowWall,
            highestSeenWallMs = nowWall,
            lastElapsedRealtimeMs = nowElapsed,
            permanentlyExpired = false,
            dataDeletedAfterExpiry = false,
            lastWarningDismissedAtMs = 0L,
          )
        persistence.saveRecord(created)
        created
      } else {
        existing
      }

    val clockTamperDetected = nowWall + CLOCK_ROLLBACK_TOLERANCE_MS < record.highestSeenWallMs
    val effectiveNow = computeEffectiveNow(record, nowWall, nowElapsed)
    val expiresAtMs = record.activationWallMs + durationMs
    val rawRemainingMs = (expiresAtMs - effectiveNow).coerceAtLeast(0L)
    val expiredNow = record.permanentlyExpired || rawRemainingMs <= 0L
    val remainingMs = if (expiredNow) 0L else rawRemainingMs
    val elapsedMs = (durationMs - remainingMs).coerceIn(0L, durationMs)
    val progress =
      if (durationMs <= 0L) 1f else (elapsedMs.toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)

    if (
      effectiveNow != record.highestSeenWallMs ||
        nowElapsed != record.lastElapsedRealtimeMs ||
        expiredNow != record.permanentlyExpired
    ) {
      persistence.saveRecord(
        record.copy(
          highestSeenWallMs = maxOf(record.highestSeenWallMs, effectiveNow),
          lastElapsedRealtimeMs = nowElapsed,
          permanentlyExpired = expiredNow,
        )
      )
    }

    if (updateSessionDismiss) {
      dismissedWarningInSession = false
    }

    val inWarningWindow = !expiredNow && remainingMs in 1L..warningThresholdMs
    if (
      dismissedWarningInSession &&
        record.lastWarningDismissedAtMs > 0L &&
        (effectiveNow - record.lastWarningDismissedAtMs) >= reminderCooldownMs
    ) {
      dismissedWarningInSession = false
    }
    val shouldShowWarning = inWarningWindow && !dismissedWarningInSession

    return TrialSnapshot(
      status = if (expiredNow) TrialStatus.EXPIRED else TrialStatus.ACTIVE,
      activationTimestampMs = record.activationWallMs,
      expiresAtTimestampMs = expiresAtMs,
      effectiveNowMs = effectiveNow,
      totalDurationMs = durationMs,
      remainingMs = remainingMs,
      elapsedMs = elapsedMs,
      progressFraction = progress,
      isOneDayWarningWindow = inWarningWindow,
      shouldShowWarningPopup = shouldShowWarning,
      dataDeletedAfterExpiry = record.dataDeletedAfterExpiry,
      clockTamperDetected = clockTamperDetected,
    )
  }

  private fun computeEffectiveNow(
    record: TrialAnchorRecord,
    nowWall: Long,
    nowElapsed: Long,
  ): Long {
    val monotonicAdvance =
      if (nowElapsed >= record.lastElapsedRealtimeMs) {
        nowElapsed - record.lastElapsedRealtimeMs
      } else {
        0L
      }
    val monotonicWallFloor = record.highestSeenWallMs + monotonicAdvance
    return maxOf(nowWall, monotonicWallFloor)
  }

  companion object {
    private const val CLOCK_ROLLBACK_TOLERANCE_MS = 60_000L

    @Volatile private var INSTANCE: TrialManager? = null

    fun getInstance(context: Context): TrialManager {
      val appCtx = context.applicationContext
      val current = INSTANCE
      if (current != null && current.appContext === appCtx) {
        return current
      }
      return synchronized(this) {
        val synced = INSTANCE
        if (synced != null && synced.appContext === appCtx) {
          synced
        } else {
          TrialManager(appCtx).also { INSTANCE = it }
        }
      }
    }
  }
}
