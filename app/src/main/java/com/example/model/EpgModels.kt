package com.example.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class EpgTimeZoneMode(
  val key: String,
  val zoneId: String,
) {
  MOROCCO("morocco", "Africa/Casablanca"),
  GMT("gmt", "UTC");

  fun toTimeZone(): TimeZone = TimeZone.getTimeZone(zoneId)

  companion object {
    fun fromKey(raw: String?): EpgTimeZoneMode =
      entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: MOROCCO
  }
}

object EpgTimeFormatter {
  fun formatTime(millis: Long, mode: EpgTimeZoneMode): String {
    if (millis <= 0L) return "--:--"
    val sdf = SimpleDateFormat("HH:mm", Locale.US).apply {
      timeZone = mode.toTimeZone()
    }
    return sdf.format(Date(millis))
  }

  fun formatDateTime(millis: Long, mode: EpgTimeZoneMode): String {
    if (millis <= 0L) return "--"
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
      timeZone = mode.toTimeZone()
    }
    return sdf.format(Date(millis))
  }

  fun formatTimeRange(startMillis: Long, endMillis: Long, mode: EpgTimeZoneMode): String =
    "${formatTime(startMillis, mode)} - ${formatTime(endMillis, mode)}"
}

data class EpgProgram(
  val channelId: String,
  val title: String,
  val description: String,
  val startMillis: Long,
  val endMillis: Long,
  val subtitle: String = "",
  val category: String = "",
  val episodeNum: String = "",
  val iconUrl: String = "",
) {
  fun progressFraction(nowMillis: Long): Float {
    val duration = (endMillis - startMillis).coerceAtLeast(1L)
    return ((nowMillis - startMillis).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
  }
}

data class ChannelEpg(
  val current: EpgProgram? = null,
  val next: EpgProgram? = null,
  val upcoming: List<EpgProgram> = emptyList(),
)
