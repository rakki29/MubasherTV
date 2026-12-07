package com.example.model

import com.example.i18n.AppLanguage

data class CatchUpChannel(
  val id: String,
  val nameAr: String,
  val nameEn: String,
  val nameFr: String,
  val logoUrl: String,
  val baseUrl: String,
  val countryCode: String,
) {
  fun displayName(language: AppLanguage): String =
    when (language) {
      AppLanguage.ARABIC -> nameAr
      AppLanguage.FRENCH -> nameFr
      AppLanguage.ENGLISH -> nameEn
    }
}

data class CatchUpShow(
  val id: String,
  val channelId: String,
  val titleAr: String,
  val titleEn: String,
  val titleFr: String,
  val description: String = "",
  val showUrl: String,
  val thumbnailUrl: String = "",
  val isNewsBulletin: Boolean = false,
  val keywords: List<String> = emptyList(),
) {
  fun displayTitle(language: AppLanguage): String =
    when (language) {
      AppLanguage.ARABIC -> titleAr.ifBlank { titleEn }
      AppLanguage.FRENCH -> titleFr.ifBlank { titleEn.ifBlank { titleAr } }
      AppLanguage.ENGLISH -> titleEn.ifBlank { titleAr }
    }
}

data class CatchUpEpisode(
  val id: String,
  val showId: String,
  val channelId: String,
  val title: String,
  val dateLabel: String,
  val durationLabel: String = "",
  val summary: String = "",
  val thumbnailUrl: String = "",
  val episodeUrl: String,
  val directVideoUrl: String = "",
  val brightcoveAccountId: String = "",
  val brightcovePlayerId: String = "",
  val brightcoveVideoId: String = "",
  val dailymotionId: String = "",
)

data class ResolvedCatchUpVideo(
  val streamUrl: String,
  val referer: String? = null,
  val openInBrowserOnly: Boolean = false,
)
