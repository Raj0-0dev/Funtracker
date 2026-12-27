package com.contestpulse.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

data class Contest(
    val id: String,
    val platform: Platform,
    val title: String,
    val url: String,
    val startTimeEpochSec: Long,
    val durationSeconds: Long,
) {
    val endTimeEpochSec: Long
        get() = startTimeEpochSec + durationSeconds

    fun hasEnded(nowEpochSec: Long): Boolean = endTimeEpochSec <= nowEpochSec

    fun isLive(nowEpochSec: Long): Boolean =
        nowEpochSec in startTimeEpochSec until endTimeEpochSec

    fun isHappeningToday(
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochSec: Long = Instant.now().epochSecond,
    ): Boolean {
        if (hasEnded(nowEpochSec)) return false
        if (isLive(nowEpochSec)) return true
        val today: LocalDate = Instant.ofEpochSecond(nowEpochSec).atZone(zoneId).toLocalDate()
        val contestDate: LocalDate = Instant.ofEpochSecond(startTimeEpochSec).atZone(zoneId).toLocalDate()
        return contestDate == today
    }

    fun formattedStartTime(zoneId: ZoneId = ZoneId.systemDefault()): String {
        val zdt = Instant.ofEpochSecond(startTimeEpochSec).atZone(zoneId)
        return zdt.format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()))
    }

    fun formattedEndTime(zoneId: ZoneId = ZoneId.systemDefault()): String {
        val zdt = Instant.ofEpochSecond(endTimeEpochSec).atZone(zoneId)
        return zdt.format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()))
    }

    fun formattedLocalStart(
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochSec: Long = Instant.now().epochSecond,
    ): String {
        val zdt = Instant.ofEpochSecond(startTimeEpochSec).atZone(zoneId)
        val today = Instant.ofEpochSecond(nowEpochSec).atZone(zoneId).toLocalDate()
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        return when {
            isLive(nowEpochSec) -> "LIVE NOW • ends ${Instant.ofEpochSecond(endTimeEpochSec).atZone(zoneId).format(timeFmt)}"
            zdt.toLocalDate() == today -> "Today • ${zdt.format(timeFmt)}"
            zdt.toLocalDate() == today.plusDays(1) -> "Tomorrow • ${zdt.format(timeFmt)}"
            else -> {
                val dateFmt = DateTimeFormatter.ofPattern("EEE, d MMM • HH:mm", Locale.getDefault())
                zdt.format(dateFmt)
            }
        }
    }

    fun daysUntilStart(
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochSec: Long = Instant.now().epochSecond,
    ): Long {
        val today = Instant.ofEpochSecond(nowEpochSec).atZone(zoneId).toLocalDate()
        val contestDate = Instant.ofEpochSecond(startTimeEpochSec).atZone(zoneId).toLocalDate()
        return ChronoUnit.DAYS.between(today, contestDate)
    }

    fun formattedShortDate(zoneId: ZoneId = ZoneId.systemDefault()): String {
        val zdt = Instant.ofEpochSecond(startTimeEpochSec).atZone(zoneId)
        val dateFmt = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
        return zdt.format(dateFmt)
    }

    fun formattedCornerBadge(
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochSec: Long = Instant.now().epochSecond,
    ): String = when {
        isLive(nowEpochSec) -> "Live"
        isHappeningToday(zoneId, nowEpochSec) -> "Today"
        daysUntilStart(zoneId, nowEpochSec) == 1L -> "Tomorrow"
        daysUntilStart(zoneId, nowEpochSec) == 2L -> "2 days"
        else -> formattedShortDate(zoneId)
    }

    fun formattedShortDayAndTime(
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochSec: Long = Instant.now().epochSecond,
    ): String {
        val zdt = Instant.ofEpochSecond(startTimeEpochSec).atZone(zoneId)
        val days = daysUntilStart(zoneId, nowEpochSec)
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        return when {
            isLive(nowEpochSec) -> "LIVE • ends ${Instant.ofEpochSecond(endTimeEpochSec).atZone(zoneId).format(timeFmt)}"
            days == 0L -> "Today • ${zdt.format(timeFmt)}"
            days == 1L || days == 2L -> "${formattedShortDate(zoneId)} • ${zdt.format(timeFmt)}"
            else -> "${zdt.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault()))} • ${zdt.format(timeFmt)}"
        }
    }

    fun formattedDuration(): String {
        val totalMinutes = (durationSeconds / 60).coerceAtLeast(0)
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }
}
