package com.example.util

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

object FormatUtils {
  const val INR_SYMBOL = "₹"

  fun formatCurrency(amount: Double, @Suppress("UNUSED_PARAMETER") symbol: String = INR_SYMBOL): String {
    val sign = if (amount < -0.004) "-" else ""
    val formatted = formatIndianDecimal(abs(amount), alwaysShowTwoDecimals = false)
    return "$sign$INR_SYMBOL$formatted"
  }

  fun formatCurrencyExact(
    amount: Double,
    @Suppress("UNUSED_PARAMETER") symbol: String = INR_SYMBOL,
  ): String {
    val sign = if (amount < -0.004) "-" else ""
    val formatted = formatIndianDecimal(abs(amount), alwaysShowTwoDecimals = true)
    return "$sign$INR_SYMBOL$formatted"
  }

  fun formatMarginRate(ratePerLitre: Double): String {
    val safe = if (ratePerLitre.isNaN() || ratePerLitre.isInfinite()) 0.0 else ratePerLitre.coerceAtLeast(0.0)
    val bd = BigDecimal.valueOf(safe).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros()
    val plain =
      if (bd.scale() < 2) {
        bd.setScale(2, RoundingMode.HALF_UP).toPlainString()
      } else {
        bd.toPlainString()
      }
    return "$INR_SYMBOL$plain/L"
  }

  fun formatLitres(litres: Double): String {
    val safe = if (litres.isNaN() || litres.isInfinite()) 0.0 else litres
    val sign = if (safe < -0.004) "-" else ""
    val rounded = BigDecimal.valueOf(abs(safe)).setScale(1, RoundingMode.HALF_UP)
    val wholeStr = rounded.toBigInteger().toString()
    val tenths = rounded.remainder(BigDecimal.ONE).movePointRight(1).toInt()
    val groupedWhole = groupIndianDigits(wholeStr)
    val num = if (tenths == 0) groupedWhole else "$groupedWhole.$tenths"
    return "$sign$num L"
  }

  fun formatLitresNumber(litres: Double): String {
    val safe = if (litres.isNaN() || litres.isInfinite()) 0.0 else litres
    val sign = if (safe < -0.004) "-" else ""
    val rounded = BigDecimal.valueOf(abs(safe)).setScale(1, RoundingMode.HALF_UP)
    val wholeStr = rounded.toBigInteger().toString()
    val tenths = rounded.remainder(BigDecimal.ONE).movePointRight(1).toInt()
    return if (tenths == 0) "$sign$wholeStr" else "$sign$wholeStr.$tenths"
  }

  fun formatPercent(fraction: Float): String {
    val pct = (fraction * 100f).coerceIn(0f, 100f)
    return "${pct.toInt()}%"
  }

  fun csvEscape(value: String): String {
    val needsQuotes =
      value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
    return if (needsQuotes) {
      "\"${value.replace("\"", "\"\"")}\""
    } else {
      value
    }
  }

  private fun formatIndianDecimal(absAmount: Double, alwaysShowTwoDecimals: Boolean): String {
    val safeAmount = if (absAmount.isNaN() || absAmount.isInfinite()) 0.0 else absAmount
    val bd = BigDecimal.valueOf(safeAmount).setScale(2, RoundingMode.HALF_UP)
    val wholeStr = bd.toBigInteger().toString()
    val cents = bd.remainder(BigDecimal.ONE).movePointRight(2).toInt()
    val groupedWhole = groupIndianDigits(wholeStr)
    return if (!alwaysShowTwoDecimals && cents == 0) {
      groupedWhole
    } else {
      "$groupedWhole.${cents.toString().padStart(2, '0')}"
    }
  }

  private fun groupIndianDigits(digits: String): String {
    if (digits.length <= 3) return digits
    val lastThree = digits.takeLast(3)
    val remaining = digits.dropLast(3)
    val groupedPrefix = remaining.reversed().chunked(2).joinToString(",").reversed()
    return "$groupedPrefix,$lastThree"
  }
}
