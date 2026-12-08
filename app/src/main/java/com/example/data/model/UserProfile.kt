package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PumpRole(val firestoreValue: String, val displayName: String) {
  OWNER("OWNER", "Admin / Owner"),
  MANAGER("MANAGER", "Manager"),
  WORKER("WORKER", "Worker");

  companion object {
    fun fromFirestore(raw: String?): PumpRole? =
      entries.firstOrNull { it.firestoreValue == raw }
  }
}

@Keep
@IgnoreExtraProperties
data class PumpMembershipSummary(
  val pumpId: String = "",
  val pumpName: String = "",
  val role: String = "",
  val status: String = "ACTIVE",
  val joinedAt: Timestamp? = null,
)

/**
 * Firestore user profile document stored at `/users/{userId}`.
 * Keep field names 1:1 aligned with `firebase-blueprint.json` and `firestore.rules`.
 */
@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val name: String = "",
  val email: String = "",
  val profilePhoto: String? = null,
  val primaryPumpId: String? = null,
  val primaryRole: String? = null,
  val pumpMemberships: Map<String, PumpMembershipSummary>? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val lastLoginAt: Timestamp? = null,
)

/**
 * Sanitizes and builds Firestore payloads strictly matching `firestore.rules` bounds:
 * - Never includes `@DocumentId` key `"id"`
 * - Omits null `profilePhoto` so `!('profilePhoto' in data)` holds
 * - Preserves immutable `userId` and `createdAt` on updates
 */
object UserProfileSanitizer {
  const val MAX_NAME_LENGTH = 120
  const val MAX_EMAIL_LENGTH = 254
  const val MAX_PHOTO_URL_LENGTH = 2048

  fun sanitizeName(rawName: String?, rawEmail: String?): String {
    val trimmed = rawName?.trim().orEmpty()
    if (trimmed.isNotEmpty()) return trimmed.take(MAX_NAME_LENGTH)

    val emailPrefix = rawEmail?.trim()?.substringBefore('@')?.trim().orEmpty()
    if (emailPrefix.isNotEmpty()) return emailPrefix.take(MAX_NAME_LENGTH)

    return "Google User"
  }

  fun sanitizeEmail(rawEmail: String?): String =
    rawEmail?.trim().orEmpty().take(MAX_EMAIL_LENGTH)

  fun sanitizePhotoUrl(rawPhotoUrl: String?): String? {
    val trimmed = rawPhotoUrl?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.length > MAX_PHOTO_URL_LENGTH) return null
    return trimmed
  }

  fun buildCreatePayload(
    uid: String,
    rawName: String?,
    rawEmail: String?,
    rawPhotoUrl: String?,
  ): Map<String, Any> = buildMap {
    put("userId", uid)
    put("name", sanitizeName(rawName, rawEmail))
    put("email", sanitizeEmail(rawEmail))
    sanitizePhotoUrl(rawPhotoUrl)?.let { put("profilePhoto", it) }
    put("createdAt", FieldValue.serverTimestamp())
    put("lastLoginAt", FieldValue.serverTimestamp())
  }

  fun buildUpdatePayload(
    rawName: String?,
    rawEmail: String?,
    rawPhotoUrl: String?,
  ): Map<String, Any> = buildMap {
    put("name", sanitizeName(rawName, rawEmail))
    put("email", sanitizeEmail(rawEmail))
    sanitizePhotoUrl(rawPhotoUrl)?.let { put("profilePhoto", it) }
    put("lastLoginAt", FieldValue.serverTimestamp())
  }
}
