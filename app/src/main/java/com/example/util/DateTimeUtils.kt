package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateTimeUtils {
  private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
  private val shortDateFormat = SimpleDateFormat("dd MMM", Locale.getDefault())
  private val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
  private val dateTimeFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
  private val dateKeyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

  fun startOfDayMillis(millis: Long): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = millis
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
  }

  fun endOfDayMillis(millis: Long): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = millis
    cal.set(Calendar.HOUR_OF_DAY, 23)
    cal.set(Calendar.MINUTE, 59)
    cal.set(Calendar.SECOND, 59)
    cal.set(Calendar.MILLISECOND, 999)
    return cal.timeInMillis
  }

  fun startOfWeekMillis(referenceMillis: Long): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = startOfDayMillis(referenceMillis)
    cal.add(Calendar.DAY_OF_YEAR, -6)
    return cal.timeInMillis
  }

  fun startOfMonthMillis(referenceMillis: Long): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = startOfDayMillis(referenceMillis)
    cal.set(Calendar.DAY_OF_MONTH, 1)
    return cal.timeInMillis
  }

  fun addDays(millis: Long, days: Int): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = millis
    cal.add(Calendar.DAY_OF_YEAR, days)
    return cal.timeInMillis
  }

  fun combineDateAndTime(dateMillis: Long, hourOfDay: Int, minute: Int): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = dateMillis
    cal.set(Calendar.HOUR_OF_DAY, hourOfDay)
    cal.set(Calendar.MINUTE, minute)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
  }

  fun getHourAndMinute(millis: Long): Pair<Int, Int> {
    val cal = Calendar.getInstance()
    cal.timeInMillis = millis
    return cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
  }

  fun dateKey(millis: Long): String = synchronized(dateKeyFormat) { dateKeyFormat.format(Date(millis)) }

  fun formatDate(millis: Long): String = synchronized(dateFormat) { dateFormat.format(Date(millis)) }

  fun formatShortDate(millis: Long): String =
    synchronized(shortDateFormat) { shortDateFormat.format(Date(millis)) }

  fun formatTime(millis: Long): String = synchronized(timeFormat) { timeFormat.format(Date(millis)) }

  fun formatDateTime(millis: Long): String =
    synchronized(dateTimeFormat) { dateTimeFormat.format(Date(millis)) }

  fun isToday(millis: Long): Boolean {
    val now = System.currentTimeMillis()
    return millis in startOfDayMillis(now)..endOfDayMillis(now)
  }

  /**
   * Material 3 DatePicker/DateRangePicker expects and emits timestamps at 00:00:00.000 UTC for
   * the selected calendar day. Convert local timestamps to that UTC day boundary and back so
   * negative/positive UTC offsets never shift the chosen date by a day.
   */
  fun localMillisToUtcPickerMillis(localMillis: Long): Long {
    val localCal = Calendar.getInstance().apply { timeInMillis = localMillis }
    val utcCal =
      Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(
          localCal.get(Calendar.YEAR),
          localCal.get(Calendar.MONTH),
          localCal.get(Calendar.DAY_OF_MONTH),
          0,
          0,
          0,
        )
        set(Calendar.MILLISECOND, 0)
      }
    return utcCal.timeInMillis
  }

  fun utcPickerMillisToLocalDayMillis(utcMillis: Long): Long {
    val utcCal =
      Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    val localCal =
      Calendar.getInstance().apply {
        clear()
        set(
          utcCal.get(Calendar.YEAR),
          utcCal.get(Calendar.MONTH),
          utcCal.get(Calendar.DAY_OF_MONTH),
          0,
          0,
          0,
        )
        set(Calendar.MILLISECOND, 0)
      }
    return localCal.timeInMillis
  }
}
