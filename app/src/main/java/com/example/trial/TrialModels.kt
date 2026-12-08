package com.example.trial

enum class TrialStatus {
  ACTIVE,
  EXPIRED,
}

data class TrialSnapshot(
  val status: TrialStatus,
  val activationTimestampMs: Long,
  val expiresAtTimestampMs: Long,
  val effectiveNowMs: Long,
  val totalDurationMs: Long,
  val remainingMs: Long,
  val elapsedMs: Long,
  val progressFraction: Float,
  val isOneDayWarningWindow: Boolean,
  val shouldShowWarningPopup: Boolean,
  val dataDeletedAfterExpiry: Boolean,
  val clockTamperDetected: Boolean,
  val isTestingMode: Boolean = TrialConfig.IS_TESTING_MODE,
) {
  val isExpired: Boolean
    get() = status == TrialStatus.EXPIRED
}

data class TrialAnchorRecord(
  val activationWallMs: Long,
  val highestSeenWallMs: Long,
  val lastElapsedRealtimeMs: Long,
  val permanentlyExpired: Boolean,
  val dataDeletedAfterExpiry: Boolean,
  val lastWarningDismissedAtMs: Long,
)
