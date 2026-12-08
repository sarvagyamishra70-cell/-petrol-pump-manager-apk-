package com.example.data.remote

import android.net.Uri
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Locale

sealed class ParsedJoinInput {
  data class QrPayload(
    val pumpId: String,
    val qrId: String,
    val token: String,
  ) : ParsedJoinInput()

  data class DirectPumpId(
    val pumpId: String,
  ) : ParsedJoinInput()
}

/**
 * Generates permanent, collision-resistant Petrol Pump IDs,
 * QR invitation IDs, access request IDs, and QR tokens using [SecureRandom].
 */
object PumpIdGenerator {
  private const val PREFIX = "PUMP-"
  private const val QR_PREFIX = "QR-"
  private const val REQUEST_PREFIX = "REQ-"
  private const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
  private const val TOKEN_ALPHABET =
    "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz_-"
  private const val DEFAULT_CODE_LENGTH = 8
  private const val DEFAULT_INVITE_CODE_LENGTH = 16
  private const val DEFAULT_TOKEN_LENGTH = 36
  private val PUMP_ID_REGEX = Regex("^PUMP-[A-Z0-9]{6,10}$")
  private val GENERAL_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
  private val secureRandom = SecureRandom()

  fun generatePumpId(codeLength: Int = DEFAULT_CODE_LENGTH): String {
    require(codeLength in 6..10) { "Pump code length must be between 6 and 10" }
    val sb = StringBuilder(PREFIX.length + codeLength)
    sb.append(PREFIX)
    repeat(codeLength) {
      sb.append(ALPHABET[secureRandom.nextInt(ALPHABET.length)])
    }
    return sb.toString()
  }

  fun generateQrId(codeLength: Int = DEFAULT_INVITE_CODE_LENGTH): String {
    require(codeLength in 12..32) { "QR code length must be between 12 and 32" }
    val sb = StringBuilder(QR_PREFIX.length + codeLength)
    sb.append(QR_PREFIX)
    repeat(codeLength) {
      sb.append(ALPHABET[secureRandom.nextInt(ALPHABET.length)])
    }
    return sb.toString()
  }

  fun generateRequestId(codeLength: Int = DEFAULT_INVITE_CODE_LENGTH): String {
    require(codeLength in 12..32) { "Request ID length must be between 12 and 32" }
    val sb = StringBuilder(REQUEST_PREFIX.length + codeLength)
    sb.append(REQUEST_PREFIX)
    repeat(codeLength) {
      sb.append(ALPHABET[secureRandom.nextInt(ALPHABET.length)])
    }
    return sb.toString()
  }

  fun generateInvitationToken(length: Int = DEFAULT_TOKEN_LENGTH): String {
    require(length in 24..128) { "Invitation token length must be between 24 and 128" }
    val sb = StringBuilder(length)
    repeat(length) {
      sb.append(TOKEN_ALPHABET[secureRandom.nextInt(TOKEN_ALPHABET.length)])
    }
    return sb.toString()
  }

  fun normalizePumpId(rawPumpId: String): String =
    rawPumpId.trim().uppercase(Locale.ROOT)

  fun isValidPumpId(pumpId: String): Boolean = PUMP_ID_REGEX.matches(pumpId)

  fun isValidId(id: String): Boolean = GENERAL_ID_REGEX.matches(id)

  fun normalizeEmailLower(rawEmail: String): String =
    rawEmail.trim().lowercase(Locale.ROOT)

  /**
   * Non-sensitive QR payload URI containing only Pump ID, QR ID, and cryptographic token.
   */
  fun buildQrJoinUri(pumpId: String, qrId: String, token: String): String =
    "fueldesk://join?pumpId=${Uri.encode(pumpId)}&qrId=${Uri.encode(qrId)}&token=${Uri.encode(token)}"

  fun parseQrCodeContent(rawContent: String?): ParsedJoinInput? {
    val trimmed = rawContent?.trim().orEmpty()
    if (trimmed.isEmpty()) return null

    // 1. Direct PUMP-XXXX ID
    val normalizedDirect = normalizePumpId(trimmed)
    if (isValidPumpId(normalizedDirect)) {
      return ParsedJoinInput.DirectPumpId(normalizedDirect)
    }

    // 2. URI format: fueldesk://join?pumpId=...&qrId=...&token=...
    if (trimmed.contains("pumpId=") || trimmed.startsWith("fueldesk://", ignoreCase = true) || trimmed.startsWith("http", ignoreCase = true)) {
      val uri = runCatching { Uri.parse(trimmed) }.getOrNull()
      val pumpId = uri?.getQueryParameter("pumpId")?.let(::normalizePumpId).orEmpty()
      val qrId = uri?.getQueryParameter("qrId")?.trim().orEmpty()
      val token = uri?.getQueryParameter("token")?.trim().orEmpty()
      if (isValidPumpId(pumpId) && isValidId(qrId) && token.length in 24..128) {
        return ParsedJoinInput.QrPayload(pumpId = pumpId, qrId = qrId, token = token)
      }
      if (isValidPumpId(pumpId) && qrId.isEmpty() && token.isEmpty()) {
        return ParsedJoinInput.DirectPumpId(pumpId)
      }
    }

    // 3. JSON payload fallback
    if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
      val json = runCatching { JSONObject(trimmed) }.getOrNull()
      if (json != null) {
        val pumpId = normalizePumpId(json.optString("pumpId", ""))
        val qrId = json.optString("qrId", "").trim()
        val token = json.optString("token", "").trim()
        if (isValidPumpId(pumpId) && isValidId(qrId) && token.length in 24..128) {
          return ParsedJoinInput.QrPayload(pumpId = pumpId, qrId = qrId, token = token)
        }
        if (isValidPumpId(pumpId)) {
          return ParsedJoinInput.DirectPumpId(pumpId)
        }
      }
    }

    return null
  }
}
