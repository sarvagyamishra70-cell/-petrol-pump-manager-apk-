package com.example.trial

/**
 * Isolated trial build configuration.
 *
 * To switch between the 10-minute testing mode and the 7-day customer build,
 * toggle [IS_TESTING_MODE]. Keep [IS_TESTING_MODE] = false for the final customer build.
 */
object TrialConfig {
  /**
   * Temporary Testing Mode switch.
   * - false (Production Customer Build): 7 Days (168 hours), 1-day warning window.
   * - true  (Testing Mode): 10 Minutes, 2-minute warning window.
   */
  const val IS_TESTING_MODE: Boolean = false

  const val PRODUCTION_TRIAL_DURATION_MS: Long = 7L * 24L * 60L * 60L * 1000L
  const val TESTING_TRIAL_DURATION_MS: Long = 10L * 60L * 1000L

  const val PRODUCTION_WARNING_THRESHOLD_MS: Long = 24L * 60L * 60L * 1000L
  const val TESTING_WARNING_THRESHOLD_MS: Long = 2L * 60L * 1000L

  const val PRODUCTION_WARNING_REMINDER_COOLDOWN_MS: Long = 6L * 60L * 60L * 1000L
  const val TESTING_WARNING_REMINDER_COOLDOWN_MS: Long = 60L * 1000L

  val trialDurationMs: Long
    get() = if (IS_TESTING_MODE) TESTING_TRIAL_DURATION_MS else PRODUCTION_TRIAL_DURATION_MS

  val warningThresholdMs: Long
    get() = if (IS_TESTING_MODE) TESTING_WARNING_THRESHOLD_MS else PRODUCTION_WARNING_THRESHOLD_MS

  val warningReminderCooldownMs: Long
    get() =
      if (IS_TESTING_MODE) TESTING_WARNING_REMINDER_COOLDOWN_MS
      else PRODUCTION_WARNING_REMINDER_COOLDOWN_MS

  val totalDurationLabel: String
    get() = if (IS_TESTING_MODE) "10 Minutes (Testing)" else "7 Days"
}
