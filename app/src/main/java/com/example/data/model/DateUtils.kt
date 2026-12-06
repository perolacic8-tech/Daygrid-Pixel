package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.floor

/**
 * API 24-safe local date & time helpers using integer epoch days and minutes-from-midnight.
 * Avoids java.time dependencies so minSdk 24 works without core library desugaring.
 */
object DateUtils {
    private const val MILLIS_PER_DAY = 86_400_000L

    fun todayEpochDay(): Long {
        val cal = Calendar.getInstance()
        return ymdToEpochDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun nowMinuteOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun ymdToEpochDay(year: Int, month1To12: Int, day: Int): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month1To12 - 1, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return floor(utc.timeInMillis.toDouble() / MILLIS_PER_DAY.toDouble()).toLong()
    }

    private fun epochDayToUtcCalendar(epochDay: Long): Calendar {
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * MILLIS_PER_DAY
        }
    }

    /** Returns ISO day of week: 1 = Monday .. 7 = Sunday. */
    fun isoDayOfWeek(epochDay: Long): Int {
        val cal = epochDayToUtcCalendar(epochDay)
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            else -> 7
        }
    }

    fun dayOfMonth(epochDay: Long): Int {
        return epochDayToUtcCalendar(epochDay).get(Calendar.DAY_OF_MONTH)
    }

    fun shortDayName(epochDay: Long): String {
        val fmt = SimpleDateFormat("EEE", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(epochDay * MILLIS_PER_DAY))
    }

    fun shortDayNameFromIso(isoDow: Int): String = when (isoDow) {
        1 -> "Mon"
        2 -> "Tue"
        3 -> "Wed"
        4 -> "Thu"
        5 -> "Fri"
        6 -> "Sat"
        else -> "Sun"
    }

    fun fullDateLabel(epochDay: Long): String {
        val fmt = SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(epochDay * MILLIS_PER_DAY))
    }

    fun monthYearLabel(epochDay: Long): String {
        val fmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(epochDay * MILLIS_PER_DAY))
    }

    fun shortDateLabel(epochDay: Long): String {
        val fmt = SimpleDateFormat("MMM d", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(epochDay * MILLIS_PER_DAY))
    }

    fun relativeDayLabel(epochDay: Long, today: Long = todayEpochDay()): String {
        return when (epochDay - today) {
            0L -> "Today"
            1L -> "Tomorrow"
            -1L -> "Yesterday"
            in 2L..6L -> shortDayName(epochDay)
            else -> shortDateLabel(epochDay)
        }
    }

    fun mondayOfWeek(epochDay: Long): Long {
        val dow = isoDayOfWeek(epochDay)
        return epochDay - (dow - 1)
    }

    fun formatMinutes(totalMinutes: Int): String {
        val clamped = totalMinutes.coerceIn(0, 1440)
        val h = clamped / 60
        val m = clamped % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun formatTimeRange(startMin: Int, endMin: Int): String {
        return "${formatMinutes(startMin)}–${formatMinutes(endMin)}"
    }

    fun formatDuration(durationMin: Int): String {
        val h = durationMin / 60
        val m = durationMin % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    fun greetingForHour(hour24: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String {
        return when (hour24) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            in 18..21 -> "Good evening"
            else -> "Late focus"
        }
    }

    fun roundUpToQuarterHour(minuteOfDay: Int): Int {
        val rem = minuteOfDay % 15
        return if (rem == 0) minuteOfDay else (minuteOfDay + (15 - rem)).coerceAtMost(1440)
    }
}
