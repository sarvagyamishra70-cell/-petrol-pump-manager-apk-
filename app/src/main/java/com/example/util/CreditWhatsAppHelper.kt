package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

object CreditWhatsAppHelper {

  fun formatWhatsAppPhoneNumber(rawPhone: String): String? {
    val digits = rawPhone.filter { it.isDigit() }
    if (digits.isEmpty()) return null
    return when {
      digits.length == 10 -> "91$digits"
      digits.length == 11 && digits.startsWith("0") -> "91${digits.substring(1)}"
      digits.length >= 11 && !digits.startsWith("0") -> digits
      else -> null
    }
  }

  fun buildHinglishReminderMessage(
    personName: String,
    remainingAmount: Double,
    stationName: String = "",
    billId: String? = null,
    unpaidBillsCount: Int = 1,
  ): String {
    val cleanName = personName.trim().ifEmpty { "Customer" }
    val formattedRemaining = FormatUtils.formatCurrency(remainingAmount.coerceAtLeast(0.0))
    val cleanStation = stationName.trim()
    val senderIntro =
      if (cleanStation.isNotEmpty()) {
        "$cleanStation ki taraf se yaad dilana hai ki"
      } else {
        "Yaad dilana hai ki"
      }
    val billDetail =
      when {
        !billId.isNullOrBlank() -> " (Bill $billId)"
        unpaidBillsCount > 1 -> " ($unpaidBillsCount pending bills total)"
        else -> ""
      }
    return buildString {
      append("Namaste $cleanName ji,\n")
      append("$senderIntro aapka $formattedRemaining$billDetail ka credit balance baki hai.\n")
      append("Kripya jaldi payment karne ki kripa karein. Dhanyavaad!")
    }
  }

  fun buildWhatsAppUri(phoneNumber: String, message: String): Uri {
    val formattedPhone = formatWhatsAppPhoneNumber(phoneNumber)
    val encodedMessage = Uri.encode(message)
    val url =
      if (formattedPhone != null) {
        "https://wa.me/$formattedPhone?text=$encodedMessage"
      } else {
        "https://wa.me/?text=$encodedMessage"
      }
    return Uri.parse(url)
  }

  fun openWhatsAppReminder(
    context: Context,
    phoneNumber: String,
    message: String,
    onError: (String) -> Unit,
  ) {
    val uri = buildWhatsAppUri(phoneNumber = phoneNumber, message = message)
    val packagesToTry = listOf("com.whatsapp", "com.whatsapp.w4b")

    for (pkg in packagesToTry) {
      val targetedIntent =
        Intent(Intent.ACTION_VIEW, uri).apply {
          setPackage(pkg)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      try {
        context.startActivity(targetedIntent)
        return
      } catch (_: ActivityNotFoundException) {
        // Try next candidate
      } catch (_: SecurityException) {
        // Try next candidate
      }
    }

    val genericViewIntent =
      Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    try {
      context.startActivity(genericViewIntent)
      return
    } catch (_: ActivityNotFoundException) {
      // Fallback to text share chooser
    }

    val shareIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, message)
      }
    val chooser =
      Intent.createChooser(shareIntent, "Send Payment Reminder").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    try {
      context.startActivity(chooser)
    } catch (_: ActivityNotFoundException) {
      onError("WhatsApp or a sharing app is not installed on this device.")
    }
  }
}
