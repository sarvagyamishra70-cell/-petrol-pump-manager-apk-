package com.example.data.model

import androidx.annotation.Keep
import com.example.data.remote.PumpIdGenerator
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date
import java.util.Locale

/**
 * Granular permissions for Petrol Pump workspace members.
 * No property uses the `is` prefix to ensure strict Firestore [CustomClassMapper] compatibility.
 */
@Keep
@IgnoreExtraProperties
data class MemberPermissions(
  val canRecordSales: Boolean = true,
  val canManageStock: Boolean = true,
  val canManageExpenses: Boolean = true,
  val canManageCredit: Boolean = false,
  val canViewReports: Boolean = false,
  val canViewProfit: Boolean = false,
  val canManageEmployees: Boolean = false,
  val canManageSettings: Boolean = false,
) {
  fun toMap(): Map<String, Any> = mapOf(
    "canRecordSales" to canRecordSales,
    "canManageStock" to canManageStock,
    "canManageExpenses" to canManageExpenses,
    "canManageCredit" to canManageCredit,
    "canViewReports" to canViewReports,
    "canViewProfit" to canViewProfit,
    "canManageEmployees" to canManageEmployees,
    "canManageSettings" to canManageSettings,
  )

  fun enabledLabels(): List<String> = buildList {
    if (canRecordSales) add("Sales")
    if (canManageStock) add("Fuel Stock")
    if (canManageExpenses) add("Expenses")
    if (canManageCredit) add("Credit")
    if (canViewReports) add("Reports & Closing")
    if (canViewProfit) add("Profit")
    if (canManageEmployees) add("Staff")
    if (canManageSettings) add("Settings")
  }

  companion object {
    fun allEnabled(): MemberPermissions =
      MemberPermissions(
        canRecordSales = true,
        canManageStock = true,
        canManageExpenses = true,
        canManageCredit = true,
        canViewReports = true,
        canViewProfit = true,
        canManageEmployees = true,
        canManageSettings = true,
      )

    fun managerDefaults(): MemberPermissions =
      MemberPermissions(
        canRecordSales = true,
        canManageStock = true,
        canManageExpenses = true,
        canManageCredit = true,
        canViewReports = true,
        canViewProfit = true,
        canManageEmployees = true,
        canManageSettings = false,
      )

    fun workerDefaults(): MemberPermissions =
      MemberPermissions(
        canRecordSales = true,
        canManageStock = true,
        canManageExpenses = true,
        canManageCredit = false,
        canViewReports = false,
        canViewProfit = false,
        canManageEmployees = false,
        canManageSettings = false,
      )

    fun defaultForRole(role: PumpRole): MemberPermissions =
      when (role) {
        PumpRole.OWNER -> allEnabled()
        PumpRole.MANAGER -> managerDefaults()
        PumpRole.WORKER -> workerDefaults()
      }
  }
}

@Keep
@IgnoreExtraProperties
data class PetrolPump(
  @DocumentId val id: String = "",
  val pumpId: String = "",
  val pumpName: String = "",
  val address: String? = null,
  val contactNumber: String? = null,
  val ownerUid: String = "",
  val status: String = "ACTIVE",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PumpMember(
  @DocumentId val id: String = "",
  val uid: String = "",
  val pumpId: String = "",
  val name: String = "",
  val email: String = "",
  val emailLower: String = "",
  val role: String = PumpRole.WORKER.firestoreValue,
  val status: String = "ACTIVE",
  val permissions: MemberPermissions? = null,
  val acceptedInvitationId: String? = null,
  val acceptedRequestId: String? = null,
  @ServerTimestamp val joinedAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun resolvedRole(): PumpRole = PumpRole.fromFirestore(role) ?: PumpRole.WORKER

  fun resolvedPermissions(): MemberPermissions {
    val parsedRole = resolvedRole()
    if (parsedRole == PumpRole.OWNER) return MemberPermissions.allEnabled()
    return permissions ?: MemberPermissions.defaultForRole(parsedRole)
  }

  fun memberIsActive(): Boolean = status == "ACTIVE"
}

enum class QrInvitationStatus(val firestoreValue: String, val displayName: String) {
  ACTIVE("ACTIVE", "Active"),
  REVOKED("REVOKED", "Revoked"),
  EXPIRED("EXPIRED", "Expired");

  companion object {
    fun fromFirestore(value: String?): QrInvitationStatus =
      entries.firstOrNull { it.firestoreValue == value } ?: REVOKED
  }
}

enum class AccessRequestSource(val firestoreValue: String, val displayName: String) {
  QR_CODE("QR_CODE", "QR Code"),
  PUMP_ID("PUMP_ID", "Petrol Pump ID");

  companion object {
    fun fromFirestore(value: String?): AccessRequestSource =
      entries.firstOrNull { it.firestoreValue == value } ?: PUMP_ID
  }
}

enum class AccessRequestStatus(val firestoreValue: String, val displayName: String) {
  PENDING("PENDING", "Pending"),
  APPROVED("APPROVED", "Approved"),
  REJECTED("REJECTED", "Rejected"),
  CANCELLED("CANCELLED", "Cancelled");

  companion object {
    fun fromFirestore(value: String?): AccessRequestStatus =
      entries.firstOrNull { it.firestoreValue == value } ?: PENDING
  }
}

@Keep
@IgnoreExtraProperties
data class PumpDirectoryEntry(
  @DocumentId val id: String = "",
  val pumpId: String = "",
  val pumpName: String = "",
  val status: String = "ACTIVE",
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PumpQrInvitation(
  @DocumentId val id: String = "",
  val qrId: String = "",
  val pumpId: String = "",
  val pumpName: String = "",
  val qrToken: String = "",
  val defaultRole: String = PumpRole.WORKER.firestoreValue,
  val defaultPermissions: MemberPermissions? = null,
  val status: String = QrInvitationStatus.ACTIVE.firestoreValue,
  val createdByUid: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
  val expiresAt: Timestamp? = null,
) {
  fun resolvedRole(): PumpRole {
    val parsed = PumpRole.fromFirestore(defaultRole) ?: PumpRole.WORKER
    return if (parsed == PumpRole.OWNER) PumpRole.MANAGER else parsed
  }

  fun resolvedPermissions(): MemberPermissions =
    defaultPermissions ?: MemberPermissions.defaultForRole(resolvedRole())

  fun effectiveStatus(nowMillis: Long = System.currentTimeMillis()): QrInvitationStatus {
    val stored = QrInvitationStatus.fromFirestore(status)
    if (stored == QrInvitationStatus.ACTIVE && expiresAt != null) {
      if (expiresAt.toDate().time <= nowMillis) {
        return QrInvitationStatus.EXPIRED
      }
    }
    return stored
  }

  fun qrIsUsable(nowMillis: Long = System.currentTimeMillis()): Boolean =
    effectiveStatus(nowMillis) == QrInvitationStatus.ACTIVE
}

@Keep
@IgnoreExtraProperties
data class PumpAccessRequest(
  @DocumentId val id: String = "",
  val requestId: String = "",
  val pumpId: String = "",
  val pumpName: String = "",
  val requesterUid: String = "",
  val requesterName: String = "",
  val requesterEmail: String = "",
  val requesterEmailLower: String = "",
  val requesterPhotoUrl: String? = null,
  val requestedRole: String = PumpRole.WORKER.firestoreValue,
  val assignedRole: String? = null,
  val assignedPermissions: MemberPermissions? = null,
  val source: String = AccessRequestSource.PUMP_ID.firestoreValue,
  val qrId: String? = null,
  val qrToken: String? = null,
  val note: String? = null,
  val status: String = AccessRequestStatus.PENDING.firestoreValue,
  val reviewedByUid: String? = null,
  val reviewedAt: Timestamp? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun resolvedRequestedRole(): PumpRole {
    val parsed = PumpRole.fromFirestore(requestedRole) ?: PumpRole.WORKER
    return if (parsed == PumpRole.OWNER) PumpRole.MANAGER else parsed
  }

  fun resolvedAssignedRole(): PumpRole {
    val raw = assignedRole ?: requestedRole
    val parsed = PumpRole.fromFirestore(raw) ?: PumpRole.WORKER
    return if (parsed == PumpRole.OWNER) PumpRole.MANAGER else parsed
  }

  fun resolvedAssignedPermissions(): MemberPermissions =
    assignedPermissions ?: MemberPermissions.defaultForRole(resolvedAssignedRole())

  fun resolvedSource(): AccessRequestSource = AccessRequestSource.fromFirestore(source)

  fun resolvedStatus(): AccessRequestStatus = AccessRequestStatus.fromFirestore(status)
}

object PetrolPumpSanitizer {
  const val MIN_PUMP_NAME_LENGTH = 2
  const val MAX_PUMP_NAME_LENGTH = 100
  const val MAX_ADDRESS_LENGTH = 200
  const val MAX_CONTACT_LENGTH = 25
  const val MAX_EMAIL_LENGTH = 254
  const val MAX_MEMBER_NAME_LENGTH = 120
  const val MAX_NOTE_LENGTH = 300
  const val QR_EXPIRY_24H_MILLIS = 24L * 60L * 60L * 1000L
  const val QR_EXPIRY_7D_MILLIS = 7L * 24L * 60L * 60L * 1000L
  const val QR_EXPIRY_30D_MILLIS = 30L * 24L * 60L * 60L * 1000L
  const val QR_EXPIRY_90D_MILLIS = 90L * 24L * 60L * 60L * 1000L

  fun validatePumpName(rawName: String): String? {
    val trimmed = rawName.trim()
    return when {
      trimmed.isEmpty() -> "Please enter your petrol pump name."
      trimmed.length < MIN_PUMP_NAME_LENGTH -> "Petrol pump name must be at least 2 characters."
      trimmed.length > MAX_PUMP_NAME_LENGTH -> "Petrol pump name must be 100 characters or fewer."
      else -> null
    }
  }

  fun sanitizePumpName(rawName: String): String =
    rawName.trim().take(MAX_PUMP_NAME_LENGTH)

  fun sanitizeOptionalAddress(rawAddress: String?): String? {
    val trimmed = rawAddress?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return trimmed.take(MAX_ADDRESS_LENGTH)
  }

  fun sanitizeOptionalContact(rawContact: String?): String? {
    val trimmed = rawContact?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return trimmed.take(MAX_CONTACT_LENGTH)
  }

  fun sanitizeEmail(rawEmail: String): String =
    rawEmail.trim().take(MAX_EMAIL_LENGTH)

  fun normalizeEmailLower(rawEmail: String): String =
    rawEmail.trim().lowercase(Locale.ROOT).take(MAX_EMAIL_LENGTH)

  fun sanitizeOptionalMemberName(rawName: String?): String? {
    val trimmed = rawName?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return trimmed.take(MAX_MEMBER_NAME_LENGTH)
  }

  fun sanitizeOptionalNote(rawNote: String?): String? {
    val trimmed = rawNote?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return trimmed.take(MAX_NOTE_LENGTH)
  }

  fun expiryTimestampForDuration(
    durationMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
  ): Timestamp {
    val safeDuration = durationMillis.coerceAtLeast(QR_EXPIRY_24H_MILLIS)
    return Timestamp(Date(nowMillis + safeDuration))
  }

  fun buildCreatePumpPayload(
    pumpId: String,
    pumpName: String,
    address: String?,
    contactNumber: String?,
    ownerUid: String,
  ): Map<String, Any> = buildMap {
    put("pumpId", pumpId)
    put("pumpName", sanitizePumpName(pumpName))
    sanitizeOptionalAddress(address)?.let { put("address", it) }
    sanitizeOptionalContact(contactNumber)?.let { put("contactNumber", it) }
    put("ownerUid", ownerUid)
    put("status", "ACTIVE")
    put("createdAt", FieldValue.serverTimestamp())
    put("updatedAt", FieldValue.serverTimestamp())
  }

  fun buildCreateOwnerMemberPayload(
    pumpId: String,
    uid: String,
    rawName: String?,
    rawEmail: String?,
  ): Map<String, Any> {
    val cleanEmail = UserProfileSanitizer.sanitizeEmail(rawEmail)
    return mapOf(
      "uid" to uid,
      "pumpId" to pumpId,
      "name" to UserProfileSanitizer.sanitizeName(rawName, rawEmail),
      "email" to cleanEmail,
      "emailLower" to normalizeEmailLower(cleanEmail),
      "role" to PumpRole.OWNER.firestoreValue,
      "status" to "ACTIVE",
      "permissions" to MemberPermissions.allEnabled().toMap(),
      "joinedAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
    )
  }

  fun buildCreateApprovedMemberPayload(
    pumpId: String,
    uid: String,
    rawName: String?,
    rawEmail: String?,
    role: PumpRole,
    permissions: MemberPermissions,
    requestId: String,
  ): Map<String, Any> {
    val safeRole = if (role == PumpRole.OWNER) PumpRole.MANAGER else role
    val cleanEmail = UserProfileSanitizer.sanitizeEmail(rawEmail)
    return mapOf(
      "uid" to uid,
      "pumpId" to pumpId,
      "name" to UserProfileSanitizer.sanitizeName(rawName, rawEmail),
      "email" to cleanEmail,
      "emailLower" to normalizeEmailLower(cleanEmail),
      "role" to safeRole.firestoreValue,
      "status" to "ACTIVE",
      "permissions" to permissions.toMap(),
      "acceptedRequestId" to requestId,
      "joinedAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
    )
  }

  fun buildReactivateApprovedMemberPayload(
    rawName: String?,
    rawEmail: String?,
    role: PumpRole,
    permissions: MemberPermissions,
    requestId: String,
  ): Map<String, Any> {
    val safeRole = if (role == PumpRole.OWNER) PumpRole.MANAGER else role
    val cleanEmail = UserProfileSanitizer.sanitizeEmail(rawEmail)
    return mapOf(
      "name" to UserProfileSanitizer.sanitizeName(rawName, rawEmail),
      "email" to cleanEmail,
      "emailLower" to normalizeEmailLower(cleanEmail),
      "role" to safeRole.firestoreValue,
      "status" to "ACTIVE",
      "permissions" to permissions.toMap(),
      "acceptedRequestId" to requestId,
      "updatedAt" to FieldValue.serverTimestamp(),
    )
  }

  fun buildUpdateMemberAccessPayload(
    role: PumpRole,
    permissions: MemberPermissions,
    status: String,
    optionalName: String? = null,
  ): Map<String, Any> = buildMap {
    val safeRole = if (role == PumpRole.OWNER) PumpRole.MANAGER else role
    put("role", safeRole.firestoreValue)
    put("permissions", permissions.toMap())
    put("status", if (status == "INACTIVE") "INACTIVE" else "ACTIVE")
    sanitizeOptionalMemberName(optionalName)?.let { put("name", it) }
    put("updatedAt", FieldValue.serverTimestamp())
  }

  fun buildMergedMembershipsMap(
    pumpId: String,
    pumpName: String,
    role: PumpRole,
    existingMemberships: Map<String, PumpMembershipSummary>? = null,
  ): Map<String, Any> = buildMap {
    existingMemberships?.forEach { (key, summary) ->
      if (PumpIdGenerator.isValidPumpId(key) && summary.pumpName.trim().length >= 2) {
        put(
          key,
          buildMap {
            put("pumpId", key)
            put("pumpName", sanitizePumpName(summary.pumpName))
            put("role", (PumpRole.fromFirestore(summary.role) ?: PumpRole.WORKER).firestoreValue)
            put("status", "ACTIVE")
            summary.joinedAt?.let { put("joinedAt", it) }
          },
        )
      }
    }
    put(
      pumpId,
      mapOf(
        "pumpId" to pumpId,
        "pumpName" to sanitizePumpName(pumpName),
        "role" to role.firestoreValue,
        "status" to "ACTIVE",
      ),
    )
  }

  fun buildUserPumpLinkUpdatePayload(
    pumpId: String,
    pumpName: String,
    role: PumpRole = PumpRole.OWNER,
    existingMemberships: Map<String, PumpMembershipSummary>? = null,
  ): Map<String, Any> = mapOf(
    "primaryPumpId" to pumpId,
    "primaryRole" to role.firestoreValue,
    "pumpMemberships" to buildMergedMembershipsMap(pumpId, pumpName, role, existingMemberships),
    "lastLoginAt" to FieldValue.serverTimestamp(),
  )

  fun buildSwitchActivePumpPayload(
    pumpId: String,
    pumpName: String,
    role: PumpRole,
    existingMemberships: Map<String, PumpMembershipSummary>? = null,
  ): Map<String, Any> = mapOf(
    "primaryPumpId" to pumpId,
    "primaryRole" to role.firestoreValue,
    "pumpMemberships" to buildMergedMembershipsMap(pumpId, pumpName, role, existingMemberships),
    "lastLoginAt" to FieldValue.serverTimestamp(),
  )

  fun buildUserPumpLinkCreatePayload(
    uid: String,
    rawName: String?,
    rawEmail: String?,
    rawPhotoUrl: String?,
    pumpId: String,
    pumpName: String,
    role: PumpRole = PumpRole.OWNER,
  ): Map<String, Any> = buildMap {
    putAll(UserProfileSanitizer.buildCreatePayload(uid, rawName, rawEmail, rawPhotoUrl))
    putAll(buildUserPumpLinkUpdatePayload(pumpId, pumpName, role))
  }

  fun buildUnlinkInactivePumpPayload(): Map<String, Any> = mapOf(
    "primaryPumpId" to FieldValue.delete(),
    "primaryRole" to FieldValue.delete(),
    "pumpMemberships" to emptyMap<String, Any>(),
    "lastLoginAt" to FieldValue.serverTimestamp(),
  )

  fun buildPumpDirectoryPayload(
    pumpId: String,
    pumpName: String,
    status: String = "ACTIVE",
  ): Map<String, Any> = mapOf(
    "pumpId" to pumpId,
    "pumpName" to sanitizePumpName(pumpName),
    "status" to if (status == "INACTIVE") "INACTIVE" else "ACTIVE",
    "updatedAt" to FieldValue.serverTimestamp(),
  )

  fun buildCreateQrInvitationPayload(
    qrId: String,
    pumpId: String,
    pumpName: String,
    qrToken: String,
    defaultRole: PumpRole,
    defaultPermissions: MemberPermissions,
    createdByUid: String,
    expiresAt: Timestamp,
  ): Map<String, Any> {
    val safeRole = if (defaultRole == PumpRole.OWNER) PumpRole.MANAGER else defaultRole
    return mapOf(
      "qrId" to qrId,
      "pumpId" to pumpId,
      "pumpName" to sanitizePumpName(pumpName),
      "qrToken" to qrToken,
      "defaultRole" to safeRole.firestoreValue,
      "defaultPermissions" to defaultPermissions.toMap(),
      "status" to QrInvitationStatus.ACTIVE.firestoreValue,
      "createdByUid" to createdByUid,
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
      "expiresAt" to expiresAt,
    )
  }

  fun buildRevokeQrInvitationPayload(): Map<String, Any> = mapOf(
    "status" to QrInvitationStatus.REVOKED.firestoreValue,
    "updatedAt" to FieldValue.serverTimestamp(),
  )

  fun buildCreateAccessRequestPayload(
    requestId: String,
    pumpId: String,
    pumpName: String,
    requesterUid: String,
    requesterName: String?,
    requesterEmail: String,
    requesterPhotoUrl: String?,
    requestedRole: PumpRole,
    source: AccessRequestSource,
    qrId: String? = null,
    qrToken: String? = null,
    note: String? = null,
  ): Map<String, Any> = buildMap {
    val safeRole = if (requestedRole == PumpRole.OWNER) PumpRole.MANAGER else requestedRole
    val cleanEmail = sanitizeEmail(requesterEmail)
    put("requestId", requestId)
    put("pumpId", pumpId)
    put("pumpName", sanitizePumpName(pumpName))
    put("requesterUid", requesterUid)
    put("requesterName", UserProfileSanitizer.sanitizeName(requesterName, cleanEmail))
    put("requesterEmail", cleanEmail)
    put("requesterEmailLower", normalizeEmailLower(cleanEmail))
    UserProfileSanitizer.sanitizePhotoUrl(requesterPhotoUrl)?.let { put("requesterPhotoUrl", it) }
    put("requestedRole", safeRole.firestoreValue)
    put("source", source.firestoreValue)
    if (!qrId.isNullOrBlank()) put("qrId", qrId)
    if (!qrToken.isNullOrBlank()) put("qrToken", qrToken)
    sanitizeOptionalNote(note)?.let { put("note", it) }
    put("status", AccessRequestStatus.PENDING.firestoreValue)
    put("createdAt", FieldValue.serverTimestamp())
    put("updatedAt", FieldValue.serverTimestamp())
  }

  fun buildApproveAccessRequestPayload(
    reviewedByUid: String,
    assignedRole: PumpRole,
    assignedPermissions: MemberPermissions,
  ): Map<String, Any> {
    val safeRole = if (assignedRole == PumpRole.OWNER) PumpRole.MANAGER else assignedRole
    return mapOf(
      "status" to AccessRequestStatus.APPROVED.firestoreValue,
      "assignedRole" to safeRole.firestoreValue,
      "assignedPermissions" to assignedPermissions.toMap(),
      "reviewedByUid" to reviewedByUid,
      "reviewedAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
    )
  }

  fun buildRejectAccessRequestPayload(reviewedByUid: String): Map<String, Any> = mapOf(
    "status" to AccessRequestStatus.REJECTED.firestoreValue,
    "reviewedByUid" to reviewedByUid,
    "reviewedAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp(),
  )

  fun buildCancelAccessRequestPayload(): Map<String, Any> = mapOf(
    "status" to AccessRequestStatus.CANCELLED.firestoreValue,
    "updatedAt" to FieldValue.serverTimestamp(),
  )

  fun buildUpdatePumpDetailsPayload(
    pumpName: String,
    address: String?,
    contactNumber: String?,
  ): Map<String, Any> = mapOf(
    "pumpName" to sanitizePumpName(pumpName),
    "address" to (sanitizeOptionalAddress(address) ?: ""),
    "contactNumber" to (sanitizeOptionalContact(contactNumber) ?: ""),
    "updatedAt" to FieldValue.serverTimestamp(),
  )
}
