package com.example.config

object AppConstants {
  /**
   * Points directly to the auto-updated `playlist.json` in GitHub.
   */
  const val RAW_GITHUB_PLAYLIST_URL =
    "https://raw.githubusercontent.com/rakkikhalid-eng/MubasherTV/main/playlist.json"

  /**
   * Optional XMLTV EPG feed URL for live Current & Next programme metadata.
   * Leave blank if not using an external XMLTV feed; playlist.json `epg_url` overrides this when non-empty.
   */
  const val OPTIONAL_XMLTV_EPG_URL = ""

  const val PREFS_NAME = "mubasher_tv_prefs"
  const val KEY_CACHED_PLAYLIST_JSON = "cached_playlist_json"
  const val KEY_CACHED_PLAYLIST_TIME = "cached_playlist_time"
  const val KEY_CACHED_EPG_XML = "cached_epg_xml"
  const val KEY_CUSTOM_PLAYLIST_URL = "custom_playlist_url"
  const val KEY_FAVORITE_CHANNEL_IDS = "favorite_channel_ids"
  const val KEY_LAST_CHANNEL_ID = "last_channel_id"

  const val STREAM_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

  const val BOTTOM_BAR_AUTO_HIDE_MS = 7000L
  const val SIDEBAR_AUTO_HIDE_MS = 12000L
  const val RECONNECT_MAX_ATTEMPTS = 4
  const val RECONNECT_BASE_DELAY_MS = 2000L
}
