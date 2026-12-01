package com.example.model

data class EpgProgram(
  val channelId: String,
  val title: String,
  val description: String,
  val startMillis: Long,
  val endMillis: Long,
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
