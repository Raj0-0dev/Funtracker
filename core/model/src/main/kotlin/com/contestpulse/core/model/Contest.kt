package com.contestpulse.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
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
