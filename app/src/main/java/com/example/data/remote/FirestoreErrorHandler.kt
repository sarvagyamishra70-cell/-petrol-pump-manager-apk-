package com.example.data.remote

import android.util.Log
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
  CREATE("create"),
  UPDATE("update"),
  DELETE("delete"),
  LIST("list"),
  GET("get"),
  WRITE("write"),
}

internal fun maskEmail(raw: String?): String? {
  val trimmed = raw?.trim().orEmpty()
  if (trimmed.isEmpty()) return null
  val atIdx = trimmed.indexOf('@')
  if (atIdx <= 0) return "***"
  val local = trimmed.substring(0, atIdx)
  val domain = trimmed.substring(atIdx + 1)
  val visible = local.take(2)
  return "$visible***@$domain"
}

/**
 * Logs structured Firestore diagnostic JSON via `Log.e("FirestoreError", ...)`
 * while safeguarding against uninitialized FirebaseApp in unit tests and redacting email PII.
 */
fun handleFirestoreError(
  exception: Throwable,
  operationType: OperationType,
  path: String?,
  auth: FirebaseAuth? = runCatching { FirebaseAuth.getInstance() }.getOrNull(),
): String {
  val causes = generateSequence(exception) { it.cause }
  val rootError =
    causes.firstOrNull { it is FirebaseFirestoreException }
      ?: causes.firstOrNull { it !is CancellationException }
      ?: exception

  val currentUser = runCatching { auth?.currentUser }.getOrNull()

  val providerInfoList =
    currentUser?.providerData?.map { provider ->
      JSONObject().apply {
        put("providerId", provider.providerId)
        put("emailMasked", maskEmail(provider.email))
      }
    } ?: emptyList()

  val authInfoJson =
    JSONObject().apply {
      put("userId", currentUser?.uid)
      put("emailMasked", maskEmail(currentUser?.email))
      put("emailVerified", currentUser?.isEmailVerified)
      put("tenantId", currentUser?.tenantId)
      put("providerInfo", JSONArray(providerInfoList))
    }

  val errorInfoJson =
    JSONObject().apply {
      put("error", rootError.message ?: rootError.toString())
      put("operationType", operationType.value)
      put("path", path)
      put("authInfo", authInfoJson)
    }

  val jsonString = errorInfoJson.toString()
  runCatching { Log.e("FirestoreError", "Firestore Error: $jsonString") }
  return jsonString
}

enum class PumpOperationContext {
  ACCOUNT_SYNC,
  WORKSPACE_CHECK,
  QR_MANAGEMENT,
  QR_LOOKUP,
  ACCESS_REQUEST_SUBMIT,
  ACCESS_REQUEST_REVIEW,
  PUMP_SWITCH,
  GENERAL,
}

fun mapAccountErrorToUserMessage(
  exception: Throwable,
  isOnline: Boolean = true,
  context: PumpOperationContext = PumpOperationContext.ACCOUNT_SYNC,
): String {
  val causes = generateSequence(exception) { it.cause }.toList()
  val firestoreError = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
  val networkError = causes.filterIsInstance<FirebaseNetworkException>().firstOrNull()
  val authError = causes.filterIsInstance<FirebaseAuthException>().firstOrNull()

  if (!isOnline || networkError != null) {
    return "You appear to be offline. Local pump records continue working; cloud sync will resume when connected."
  }

  if (exception is IllegalStateException || exception is IllegalArgumentException) {
    val msg = exception.message?.trim()
    if (!msg.isNullOrEmpty()) return msg
  }

  return when (firestoreError?.code) {
    FirebaseFirestoreException.Code.PERMISSION_DENIED ->
      when (context) {
        PumpOperationContext.ACCOUNT_SYNC ->
          "Permission denied while syncing your Google profile. Tap Retry Sync to refresh your account session."
        PumpOperationContext.WORKSPACE_CHECK ->
          "Permission denied checking access for that petrol pump. Tap Retry or choose another joining option."
        PumpOperationContext.QR_MANAGEMENT ->
          "Permission denied: only the Petrol Pump Owner can generate or manage QR join codes."
        PumpOperationContext.QR_LOOKUP ->
          "This QR code is invalid, expired, or has been revoked by the Petrol Pump Owner."
        PumpOperationContext.ACCESS_REQUEST_SUBMIT ->
          "Permission denied submitting join request. The QR code may be expired/revoked, or you already have access."
        PumpOperationContext.ACCESS_REQUEST_REVIEW ->
          "Permission denied: only the Petrol Pump Owner can approve or reject join requests."
        PumpOperationContext.PUMP_SWITCH ->
          "Permission denied switching petrol pump. Your access to that station may be inactive."
        PumpOperationContext.GENERAL ->
          "Permission denied on the selected petrol pump action."
      }
    FirebaseFirestoreException.Code.UNAUTHENTICATED ->
      "Your Google session expired. Please sign in again."
    FirebaseFirestoreException.Code.NOT_FOUND ->
      "The requested petrol pump or QR record could not be found."
    FirebaseFirestoreException.Code.UNAVAILABLE,
    FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
      "Unable to reach cloud service right now. Your offline pump data remains safe."
    FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
      "Cloud sync daily quota reached. Your offline pump data remains fully functional."
    else ->
      authError?.localizedMessage
        ?: firestoreError?.localizedMessage
        ?: exception.localizedMessage
        ?: "Could not complete cloud sync right now."
  }
}
