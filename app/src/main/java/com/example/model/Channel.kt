package com.example.model

data class Channel(
  val number: Int,
  val id: String,
  val nameAr: String,
  val nameEn: String,
  val logoUrl: String,
  val streamUrl: String,
  val backupStreamUrl: String = "",
  val programTitle: String = "",
  val epgId: String,
  val category: String = "News",
  val country: String = "",
  val status: String = "online",
) {
  val hasPlayableStream: Boolean
    get() = streamUrl.isNotBlank() || backupStreamUrl.isNotBlank()
}

data class PlaylistData(
  val updatedAt: String,
  val epgUrl: String,
  val channels: List<Channel>,
)

data class MediaTrackOption(
  val id: String,
  val label: String,
  val language: String,
  val isSelected: Boolean,
  val groupIndex: Int,
  val trackIndex: Int,
  val isDisabledOption: Boolean = false,
)

data class StreamTelemetry(
  val streamUrl: String = "",
  val resolutionLabel: String = "Adaptive HLS",
  val videoCodec: String = "H.264 / AVC",
  val audioCodec: String = "AAC",
  val bitrateLabel: String = "Auto",
  val frameRateLabel: String = "--",
  val bufferStateLabel: String = "Ready",
)
