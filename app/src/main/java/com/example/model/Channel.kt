package com.example.model

data class Channel(
  val number: Int,
  val id: String,
  val nameAr: String,
  val nameEn: String,
  val logoUrl: String,
  val streamUrl: String,
  val youtubeLiveUrl: String,
  val epgId: String,
  val category: String = "News",
  val country: String = "",
  val status: String = "online",
) {
  val hasPlayableStream: Boolean
    get() = streamUrl.isNotBlank()
}

data class PlaylistData(
  val updatedAt: String,
  val epgUrl: String,
  val channels: List<Channel>,
)
