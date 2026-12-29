package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * API-24-compatible UTC epoch-day and calendar utilities.
 * Avoids java.time (API 26+) so minSdk 24 works without desugaring.
 */
object DateUtils {
    private const val MILLIS_PER_DAY = 86_400_000L
    private val UTC: TimeZone = TimeZone.getTimeZone("UTC")

    fun todayEpochDay(): Long {
        val cal = Calendar.getInstance()
        return toEpochDay(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
    }

    fun toEpochDay(year: Int, monthZeroBased: Int, dayOfMonth: Int): Long {
        val cal = Calendar.getInstance(UTC).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, dayOfMonth)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis / MILLIS_PER_DAY
    }

    fun epochDayToUtcMillis(epochDay: Long): Long = epochDay * MILLIS_PER_DAY

    fun utcMillisToEpochDay(utcMillis: Long): Long {
        val cal = Calendar.getInstance(UTC).apply { timeInMillis = utcMillis }
        return toEpochDay(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
    }

    /**
     * Converts an epochDay to a local-time trigger timestamp at the given hour:minute.
     */
    fun epochDayToLocalTriggerMillis(epochDay: Long, hour: Int, minute: Int): Long {
        val utcCal = Calendar.getInstance(UTC).apply { timeInMillis = epochDay * MILLIS_PER_DAY }
        val localCal = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return localCal.timeInMillis
    }

    fun daysUntil(expiryEpochDay: Long, fromEpochDay: Long = todayEpochDay()): Long {
        return expiryEpochDay - fromEpochDay
    }

    fun formatFullDate(epochDay: Long?): String {
        if (epochDay == null) return ""
        val cal = Calendar.getInstance(UTC).apply { timeInMillis = epochDay * MILLIS_PER_DAY }
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { timeZone = UTC }
        return sdf.format(cal.time)
    }

    fun formatMonthYear(epochDay: Long?): String {
        if (epochDay == null) return ""
        val cal = Calendar.getInstance(UTC).apply { timeInMillis = epochDay * MILLIS_PER_DAY }
        val sdf = SimpleDateFormat("MM/yyyy", Locale.US).apply { timeZone = UTC }
        return sdf.format(cal.time)
    }

    fun formatDateTime(millis: Long): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US)
        return sdf.format(Date(millis))
    }

    fun formatDurationMs(durationMs: Long?): String {
        if (durationMs == null || durationMs <= 0L) return "00:00"
        val totalSec = durationMs / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    fun formatRemainingArabic(days: Long): String = when {
        days < -1 -> "منتهي منذ ${-days} يوم"
        days == -1L -> "منتهي منذ يوم واحد"
        days == 0L -> "ينتهي اليوم"
        days == 1L -> "متبقي يوم واحد"
        days == 2L -> "متبقي يومان"
        days in 3..6 -> "متبقي $days أيام"
        else -> "متبقي ${formatDurationBreakdownArabic(days)}"
    }

    /**
     * Represents a product validity or alert duration decomposed into months, weeks, and days.
     */
    data class DurationParts(
        val months: Int,
        val weeks: Int,
        val days: Int
    ) {
        val isZero: Boolean get() = months <= 0 && weeks <= 0 && days <= 0
    }

    /**
     * Computes target epochDay by adding calendar months first, then weeks * 7 + days, in UTC.
     * Uses java.util.Calendar so minSdk 24 works without desugaring.
     */
    fun addDurationFromEpochDay(
        baseEpochDay: Long,
        weeks: Int,
        months: Int,
        days: Int
    ): Long {
        val cal = Calendar.getInstance(UTC).apply {
            timeInMillis = baseEpochDay * MILLIS_PER_DAY
            add(Calendar.MONTH, months.coerceAtLeast(0))
            add(Calendar.DAY_OF_MONTH, (weeks.coerceAtLeast(0) * 7) + days.coerceAtLeast(0))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis / MILLIS_PER_DAY
    }

    /**
     * Decomposes the span from [fromEpochDay] to [targetEpochDay] into exact calendar months,
     * followed by full weeks and remaining days. Returns null if target is in the past.
     */
    fun epochDayToDurationParts(
        targetEpochDay: Long,
        fromEpochDay: Long = todayEpochDay()
    ): DurationParts? {
        if (targetEpochDay < fromEpochDay) return null
        if (targetEpochDay == fromEpochDay) return DurationParts(0, 0, 0)

        var months = 0
        val cursor = Calendar.getInstance(UTC).apply { timeInMillis = fromEpochDay * MILLIS_PER_DAY }
        val targetMillis = targetEpochDay * MILLIS_PER_DAY
        while (months < 240) {
            val next = (cursor.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            if (next.timeInMillis <= targetMillis) {
                cursor.timeInMillis = next.timeInMillis
                months++
            } else {
                break
            }
        }
        val remDays = ((targetMillis - cursor.timeInMillis) / MILLIS_PER_DAY).toInt().coerceAtLeast(0)
        val weeks = remDays / 7
        val days = remDays % 7
        return DurationParts(months = months, weeks = weeks, days = days)
    }

    /**
     * Formats a day count into a clean Arabic breakdown using months (30d), weeks (7d), and days.
     */
    fun formatDurationBreakdownArabic(totalDays: Long): String {
        val safe = totalDays.coerceAtLeast(0L)
        if (safe == 0L) return "0 يوم"
        val months = (safe / 30L).toInt()
        val afterMonths = (safe % 30L).toInt()
        val weeks = afterMonths / 7
        val days = afterMonths % 7
        return formatDurationPartsArabic(DurationParts(months = months, weeks = weeks, days = days))
    }

    fun formatDurationPartsArabic(parts: DurationParts): String {
        val tokens = mutableListOf<String>()
        if (parts.months > 0) tokens += formatMonthsAr(parts.months)
        if (parts.weeks > 0) tokens += formatWeeksAr(parts.weeks)
        if (parts.days > 0) tokens += formatDaysAr(parts.days)
        return if (tokens.isEmpty()) "0 يوم" else tokens.joinToString(" و ")
    }

    private fun formatMonthsAr(m: Int): String = when (m) {
        1 -> "شهر"
        2 -> "شهران"
        in 3..10 -> "$m أشهر"
        else -> "$m شهرًا"
    }

    private fun formatWeeksAr(w: Int): String = when (w) {
        1 -> "أسبوع"
        2 -> "أسبوعان"
        in 3..10 -> "$w أسابيع"
        else -> "$w أسبوعًا"
    }

    private fun formatDaysAr(d: Int): String = when (d) {
        1 -> "يوم"
        2 -> "يومان"
        in 3..10 -> "$d أيام"
        else -> "$d يومًا"
    }

    data class DateParts(
        val day: Int,
        val monthOneBased: Int,
        val year: Int
    )

    fun normalizeDigitsOnly(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                in '0'..'9' -> append(ch)
                '٠' -> append('0')
                '١' -> append('1')
                '٢' -> append('2')
                '٣' -> append('3')
                '٤' -> append('4')
                '٥' -> append('5')
                '٦' -> append('6')
                '٧' -> append('7')
                '٨' -> append('8')
                '٩' -> append('9')
                '۰' -> append('0')
                '۱' -> append('1')
                '۲' -> append('2')
                '۳' -> append('3')
                '۴' -> append('4')
                '۵' -> append('5')
                '۶' -> append('6')
                '۷' -> append('7')
                '۸' -> append('8')
                '۹' -> append('9')
            }
        }
    }

    fun epochDayToParts(epochDay: Long): DateParts {
        val cal = Calendar.getInstance(UTC).apply { timeInMillis = epochDay * MILLIS_PER_DAY }
        return DateParts(
            day = cal.get(Calendar.DAY_OF_MONTH),
            monthOneBased = cal.get(Calendar.MONTH) + 1,
            year = cal.get(Calendar.YEAR)
        )
    }

    /**
     * Strictly validates (day, month 1..12, year 1900..2100) using a non-lenient UTC Calendar.
     * Supports single-digit day/month (e.g., "1", "4", "2027") and Arabic/Persian digits.
     * Rejects invalid calendar dates like 31/2/2027 or 29/2/2027 while accepting 29/2/2028.
     */
    fun tryParseEpochDay(dayText: String, monthText: String, yearText: String): Long? {
        val dStr = normalizeDigitsOnly(dayText)
        val mStr = normalizeDigitsOnly(monthText)
        val yStr = normalizeDigitsOnly(yearText)
        if (dStr.isEmpty() || mStr.isEmpty() || yStr.length != 4) return null
        val day = dStr.toIntOrNull() ?: return null
        val month = mStr.toIntOrNull() ?: return null
        val year = yStr.toIntOrNull() ?: return null
        if (year !in 1900..2100 || month !in 1..12 || day !in 1..31) return null
        return try {
            val cal = Calendar.getInstance(UTC).apply {
                isLenient = false
                clear()
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            cal.timeInMillis / MILLIS_PER_DAY
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

