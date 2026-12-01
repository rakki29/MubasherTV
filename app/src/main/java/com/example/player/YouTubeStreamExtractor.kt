package com.example.player

import android.content.Context
import com.example.config.AppConstants
import com.example.model.Channel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.util.concurrent.ConcurrentHashMap

data class ExtractedStreamResult(
  val hlsUrl: String,
  val streamTitle: String? = null,
  val avatarUrl: String? = null,
)

class YouTubeStreamExtractor(context: Context) {

  private val prefs by lazy {
    context.applicationContext.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)
  }

  private data class CachedEntry(
    val result: ExtractedStreamResult,
    val extractedAtMillis: Long,
  )

  private val memoryCache = ConcurrentHashMap<String, CachedEntry>()

  companion object {
    private const val CACHE_TTL_MS = 20 * 60 * 1000L // 20 minutes
    private const val PREF_PREFIX_URL = "extracted_hls_url_"
    private const val PREF_PREFIX_TIME = "extracted_hls_time_"
    private const val PREF_PREFIX_TITLE = "extracted_hls_title_"
    private const val PREF_PREFIX_AVATAR = "extracted_avatar_url_"
  }

  fun getCachedAvatar(channelId: String): String? =
    prefs.getString("$PREF_PREFIX_AVATAR$channelId", null)?.takeIf { it.isNotBlank() }

  fun invalidateCache(channelId: String) {
    memoryCache.remove(channelId)
    prefs
      .edit()
      .remove("$PREF_PREFIX_URL$channelId")
      .remove("$PREF_PREFIX_TIME$channelId")
      .apply()
  }

  suspend fun extractLiveStream(
    channel: Channel,
    forceRefresh: Boolean = false,
  ): Result<ExtractedStreamResult> =
    withContext(Dispatchers.IO) {
      if (!forceRefresh) {
        getValidCachedResult(channel.id)?.let { return@withContext Result.success(it) }
      } else {
        invalidateCache(channel.id)
      }

      runCatching {
        val liveUrl =
          channel.youtubeLiveUrl.ifBlank {
            "https://www.youtube.com/channel/${channel.id}/live"
          }

        // Primary path: resolve https://www.youtube.com/channel/<ID>/live directly
        val directResult = runCatching { extractFromStreamPage(liveUrl) }.getOrNull()
        val extracted =
          if (directResult != null && directResult.hlsUrl.isNotBlank()) {
            directResult
          } else {
            // Fallback path: inspect ChannelInfo -> Livestreams tab -> active LIVE_STREAM
            extractFromChannelLiveTab(channel.id)
              ?: error("No active live HLS stream found for ${channel.nameEn}")
          }

        saveToCache(channel.id, extracted)
        extracted
      }
    }

  private fun extractFromStreamPage(streamUrl: String): ExtractedStreamResult? {
    val info = StreamInfo.getInfo(ServiceList.YouTube, streamUrl)
    val hls = info.hlsUrl.orEmpty().trim()
    if (hls.isBlank()) return null

    val bestAvatar =
      runCatching {
        info.uploaderAvatars.maxByOrNull { it.width }?.url
      }.getOrNull()

    return ExtractedStreamResult(
      hlsUrl = hls,
      streamTitle = info.name?.takeIf { it.isNotBlank() },
      avatarUrl = bestAvatar?.takeIf { it.isNotBlank() },
    )
  }

  private fun extractFromChannelLiveTab(channelId: String): ExtractedStreamResult? {
    val channelUrl = "https://www.youtube.com/channel/$channelId"
    val channelInfo = ChannelInfo.getInfo(ServiceList.YouTube, channelUrl)

    val channelAvatar =
      runCatching {
        channelInfo.avatars.maxByOrNull { it.width }?.url
      }.getOrNull()

    val liveTab =
      channelInfo.tabs.firstOrNull { tab ->
        tab.contentFilters.any { it.contains("live", ignoreCase = true) } ||
          tab.url.contains("/streams", ignoreCase = true) ||
          tab.url.contains("live", ignoreCase = true)
      } ?: return null

    val tabInfo = ChannelTabInfo.getInfo(ServiceList.YouTube, liveTab)
    val liveItem =
      tabInfo.relatedItems
        .filterIsInstance<StreamInfoItem>()
        .firstOrNull { it.streamType == StreamType.LIVE_STREAM }
        ?: tabInfo.relatedItems.filterIsInstance<StreamInfoItem>().firstOrNull()
        ?: return null

    val streamResult = extractFromStreamPage(liveItem.url) ?: return null
    return streamResult.copy(
      avatarUrl = streamResult.avatarUrl ?: channelAvatar,
    )
  }

  private fun getValidCachedResult(channelId: String): ExtractedStreamResult? {
    val now = System.currentTimeMillis()
    memoryCache[channelId]?.let { entry ->
      if (now - entry.extractedAtMillis < CACHE_TTL_MS && entry.result.hlsUrl.isNotBlank()) {
        return entry.result
      }
    }

    val savedUrl = prefs.getString("$PREF_PREFIX_URL$channelId", null)?.trim()
    val savedTime = prefs.getLong("$PREF_PREFIX_TIME$channelId", 0L)
    if (!savedUrl.isNullOrBlank() && now - savedTime < CACHE_TTL_MS) {
      val result =
        ExtractedStreamResult(
          hlsUrl = savedUrl,
          streamTitle = prefs.getString("$PREF_PREFIX_TITLE$channelId", null),
          avatarUrl = prefs.getString("$PREF_PREFIX_AVATAR$channelId", null),
        )
      memoryCache[channelId] = CachedEntry(result, savedTime)
      return result
    }
    return null
  }

  private fun saveToCache(channelId: String, result: ExtractedStreamResult) {
    val now = System.currentTimeMillis()
    memoryCache[channelId] = CachedEntry(result, now)
    prefs
      .edit()
      .putString("$PREF_PREFIX_URL$channelId", result.hlsUrl)
      .putLong("$PREF_PREFIX_TIME$channelId", now)
      .apply {
        if (!result.streamTitle.isNullOrBlank()) {
          putString("$PREF_PREFIX_TITLE$channelId", result.streamTitle)
        }
        if (!result.avatarUrl.isNullOrBlank()) {
          putString("$PREF_PREFIX_AVATAR$channelId", result.avatarUrl)
        }
      }
      .apply()
  }
}
