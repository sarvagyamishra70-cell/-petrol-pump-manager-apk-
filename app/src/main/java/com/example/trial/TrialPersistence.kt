package com.example.trial

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Offline tamper-resistant multi-anchor persistence for one-time trial tracking.
 *
 * Stores HMAC-SHA256 signed trial activation and expiration state across:
 * 1) Dedicated SharedPreferences (separate from app Room database & JSON backup)
 * 2) Context.noBackupFilesDir hidden seal (excluded from cloud/backup snapshot rollback)
 * 3) Context.filesDir hidden guard file
 *
 * Clearing app Room records ("Reset All Local Data") never clears these trial anchors.
 * Clock rollbacks are detected via monotonic highest-seen timestamp + elapsedRealtime tracking,
 * and once expired, [TrialAnchorRecord.permanentlyExpired] remains sticky.
 */
internal class TrialPersistence(context: Context) {
  private val appContext = context.applicationContext
  private val prefs =
    appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val noBackupFile = File(appContext.noBackupFilesDir, NO_BACKUP_FILE_NAME)
  private val internalGuardFile = File(appContext.filesDir, INTERNAL_GUARD_FILE_NAME)
  private val hmacKeyBytes: ByteArray = deriveDeviceScopedKey(appContext)

  @Synchronized
  fun loadConsensusRecord(): TrialAnchorRecord? {
    val candidates = mutableListOf<TrialAnchorRecord>()

    prefs.getString(PREF_SIGNED_PAYLOAD, null)?.let(::decodeAndVerify)?.let(candidates::add)
    readFileSafe(noBackupFile)?.let(::decodeAndVerify)?.let(candidates::add)
    readFileSafe(internalGuardFile)?.let(::decodeAndVerify)?.let(candidates::add)

    if (candidates.isEmpty()) {
      return null
    }

    val consensus =
      TrialAnchorRecord(
        activationWallMs = candidates.minOf { it.activationWallMs },
        highestSeenWallMs = candidates.maxOf { it.highestSeenWallMs },
        lastElapsedRealtimeMs = candidates.maxOf { it.lastElapsedRealtimeMs },
        permanentlyExpired = candidates.any { it.permanentlyExpired },
        dataDeletedAfterExpiry = candidates.any { it.dataDeletedAfterExpiry },
        lastWarningDismissedAtMs = candidates.maxOf { it.lastWarningDismissedAtMs },
      )

    // Heal any missing or diverged anchor silently.
    if (candidates.size < 3 || candidates.any { it != consensus }) {
      saveRecord(consensus)
    }
    return consensus
  }

  @Synchronized
  fun saveRecord(record: TrialAnchorRecord) {
    val signed = encodeAndSign(record)
    prefs.edit().putString(PREF_SIGNED_PAYLOAD, signed).apply()
    writeFileSafe(noBackupFile, signed)
    writeFileSafe(internalGuardFile, signed)
  }

  private fun encodeAndSign(record: TrialAnchorRecord): String {
    val body =
      listOf(
          PAYLOAD_VERSION.toString(),
          record.activationWallMs.toString(),
          record.highestSeenWallMs.toString(),
          record.lastElapsedRealtimeMs.toString(),
          if (record.permanentlyExpired) "1" else "0",
          if (record.dataDeletedAfterExpiry) "1" else "0",
          record.lastWarningDismissedAtMs.toString(),
        )
        .joinToString("|")
    val sigHex = computeHmacHex(body)
    return "$body#$sigHex"
  }

  private fun decodeAndVerify(raw: String): TrialAnchorRecord? {
    val trimmed = raw.trim()
    val sepIndex = trimmed.lastIndexOf('#')
    if (sepIndex <= 0 || sepIndex == trimmed.lastIndex) return null
    val body = trimmed.substring(0, sepIndex)
    val sigHex = trimmed.substring(sepIndex + 1)
    val expectedSigHex = computeHmacHex(body)
    if (!MessageDigest.isEqual(
        sigHex.toByteArray(StandardCharsets.US_ASCII),
        expectedSigHex.toByteArray(StandardCharsets.US_ASCII),
      )
    ) {
      return null
    }
    val parts = body.split('|')
    if (parts.size != 7 || parts[0] != PAYLOAD_VERSION.toString()) return null
    val activation = parts[1].toLongOrNull()?.takeIf { it > 0L } ?: return null
    val highestSeen = parts[2].toLongOrNull()?.coerceAtLeast(activation) ?: return null
    val lastElapsed = parts[3].toLongOrNull()?.coerceAtLeast(0L) ?: return null
    val expired = parts[4] == "1"
    val purged = parts[5] == "1"
    val dismissedAt = parts[6].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    return TrialAnchorRecord(
      activationWallMs = activation,
      highestSeenWallMs = highestSeen,
      lastElapsedRealtimeMs = lastElapsed,
      permanentlyExpired = expired,
      dataDeletedAfterExpiry = purged,
      lastWarningDismissedAtMs = dismissedAt,
    )
  }

  private fun computeHmacHex(data: String): String {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(hmacKeyBytes, "HmacSHA256"))
    val digest = mac.doFinal(data.toByteArray(StandardCharsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
  }

  private fun readFileSafe(file: File): String? =
    runCatching {
        if (file.isFile && file.canRead()) file.readText(StandardCharsets.UTF_8) else null
      }
      .getOrNull()

  private fun writeFileSafe(file: File, content: String) {
    runCatching {
      file.parentFile?.mkdirs()
      file.writeText(content, StandardCharsets.UTF_8)
    }
  }

  companion object {
    private const val PAYLOAD_VERSION = 1
    private const val PREFS_NAME = "fueldesk_trial_anchor_v1"
    private const val PREF_SIGNED_PAYLOAD = "trial_seal_payload"
    private const val NO_BACKUP_FILE_NAME = ".fd_trial_seal"
    private const val INTERNAL_GUARD_FILE_NAME = ".fd_trial_guard"

    @SuppressLint("HardwareIds")
    private fun deriveDeviceScopedKey(context: Context): ByteArray {
      val androidId =
        runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
          }
          .getOrNull()
          .orEmpty()
      val seed =
        "FuelDeskTrialSeal|${context.packageName}|$androidId|${Build.BOARD}|${Build.BRAND}|v1"
      return MessageDigest.getInstance("SHA-256")
        .digest(seed.toByteArray(StandardCharsets.UTF_8))
    }
  }
}
