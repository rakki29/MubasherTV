package com.example.player

import android.content.Context
import com.example.config.AppConstants
import com.example.model.Channel
import com.example.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ExtractedStreamResult(
  val hlsUrl: String,
  val streamTitle: String? = null,
  val avatarUrl: String? = null,
)

class YouTubeStreamExtractor(context: Context) {

  private val appContext = context.applicationContext

  private val prefs by lazy {
    appContext.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)
  }

  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(12, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()
  }

  private data class CachedEntry(
    val result: ExtractedStreamResult,
    val extractedAtMillis: Long,
  )

  private val memoryCache = ConcurrentHashMap<String, CachedEntry>()

  @Volatile
  private var isNewPipeInitialized = false

  private val initLock = Any()

  companion object {
    private const val EXTRACTION_TIMEOUT_MS = 20_000L
    private const val CACHE_TTL_MS = 20 * 60 * 1000L // 20 minutes
    private const val PREF_PREFIX_URL = "extracted_hls_url_"
    private const val PREF_PREFIX_TIME = "extracted_hls_time_"
    private const val PREF_PREFIX_TITLE = "extracted_hls_title_"
    private const val PREF_PREFIX_AVATAR = "extracted_avatar_url_"
  }

  private fun ensureNewPipeInitialized(): Boolean {
    if (isNewPipeInitialized) return true
    return synchronized(initLock) {
      if (isNewPipeInitialized) return@synchronized true
      try {
        AppLogger.log("Lazily initializing NewPipeExtractor on IO thread...")
        NewPipe.init(
          OkHttpDownloader(httpClient),
          Localization("ar", "SA"),
          ContentCountry("SA"),
        )
        isNewPipeInitialized = true
        AppLogger.log("NewPipeExtractor initialized successfully.")
        true
      } catch (t: Throwable) {
        AppLogger.logError("ensureNewPipeInitialized", t)
        false
      }
    }
  }

  fun getCachedAvatar(channelId: String): String? =
    try {
      prefs.getString("$PREF_PREFIX_AVATAR$channelId", null)?.takeIf { it.isNotBlank() }
    } catch (t: Throwable) {
      AppLogger.logError("getCachedAvatar($channelId)", t)
      null
    }

  fun invalidateCache(channelId: String) {
    try {
      memoryCache.remove(channelId)
      prefs
        .edit()
        .remove("$PREF_PREFIX_URL$channelId")
        .remove("$PREF_PREFIX_TIME$channelId")
        .apply()
      AppLogger.log("Invalidated stream cache for $channelId")
    } catch (t: Throwable) {
      AppLogger.logError("invalidateCache($channelId)", t)
    }
  }

  suspend fun extractLiveStream(
    channel: Channel,
    forceRefresh: Boolean = false,
  ): Result<ExtractedStreamResult> =
    withContext(Dispatchers.IO) {
      val label = channel.nameEn.ifBlank { channel.id }
      try {
        if (!forceRefresh) {
          getValidCachedResult(channel.id)?.let { cached ->
            AppLogger.log("Using cached HLS URL for $label")
            return@withContext Result.success(cached)
          }
        } else {
          invalidateCache(channel.id)
        }

        if (!ensureNewPipeInitialized()) {
          return@withContext Result.failure(
            IllegalStateException("Stream extractor engine failed to initialize")
          )
        }

        AppLogger.log("Fetching stream for $label (${channel.id})...")
        val liveUrl =
          channel.youtubeLiveUrl.ifBlank {
            "https://www.youtube.com/channel/${channel.id}/live"
          }

        val extracted =
          withTimeout(EXTRACTION_TIMEOUT_MS) {
            val directResult = extractFromStreamPage(liveUrl, label)
            if (directResult != null && directResult.hlsUrl.isNotBlank()) {
              directResult
            } else {
              AppLogger.log("Direct /live returned no HLS for $label; checking Live tab...")
              extractFromChannelLiveTab(channel.id, label)
            }
          } ?: return@withContext Result.failure(
            IllegalStateException("No active live HLS stream found for $label")
          )

        saveToCache(channel.id, extracted)
        AppLogger.log("NewPipe extracted URL successfully for $label (${extracted.streamTitle ?: "Live"})")
        Result.success(extracted)
      } catch (t: Throwable) {
        AppLogger.logError("extractLiveStream($label)", t)
        Result.failure(t)
      }
    }

  private fun extractFromStreamPage(streamUrl: String, label: String): ExtractedStreamResult? {
    return try {
      AppLogger.log("NewPipe StreamInfo.getInfo -> $streamUrl")
      val info = StreamInfo.getInfo(ServiceList.YouTube, streamUrl)
      val hls = info.hlsUrl.orEmpty().trim()
      if (hls.isBlank()) {
        AppLogger.log("StreamInfo for $label has blank hlsUrl (streamType=${info.streamType})")
        return null
      }

      val bestAvatar =
        try {
          info.uploaderAvatars.maxByOrNull { it.width }?.url
        } catch (_: Throwable) {
          null
        }

      ExtractedStreamResult(
        hlsUrl = hls,
        streamTitle = info.name?.takeIf { it.isNotBlank() },
        avatarUrl = bestAvatar?.takeIf { it.isNotBlank() },
      )
    } catch (t: Throwable) {
      AppLogger.logError("extractFromStreamPage($label)", t)
      null
    }
  }

  private fun extractFromChannelLiveTab(channelId: String, label: String): ExtractedStreamResult? {
    return try {
      val channelUrl = "https://www.youtube.com/channel/$channelId"
      AppLogger.log("NewPipe ChannelInfo.getInfo -> $channelUrl")
      val channelInfo = ChannelInfo.getInfo(ServiceList.YouTube, channelUrl)

      val channelAvatar =
        try {
          channelInfo.avatars.maxByOrNull { it.width }?.url
        } catch (_: Throwable) {
          null
        }

      val liveTab =
        channelInfo.tabs.firstOrNull { tab ->
          tab.contentFilters.any { it.contains("live", ignoreCase = true) } ||
            tab.url.contains("/streams", ignoreCase = true) ||
            tab.url.contains("live", ignoreCase = true)
        }
      if (liveTab == null) {
        AppLogger.log("No live tab found in ChannelInfo for $label")
        return null
      }

      val tabInfo = ChannelTabInfo.getInfo(ServiceList.YouTube, liveTab)
      val liveItem =
        tabInfo.relatedItems
          .filterIsInstance<StreamInfoItem>()
          .firstOrNull { it.streamType == StreamType.LIVE_STREAM }
          ?: tabInfo.relatedItems.filterIsInstance<StreamInfoItem>().firstOrNull()

      if (liveItem == null) {
        AppLogger.log("Live tab for $label has no StreamInfoItems")
        return null
      }

      AppLogger.log("Found live item on tab for $label: ${liveItem.url}")
      val streamResult = extractFromStreamPage(liveItem.url, label) ?: return null
      streamResult.copy(avatarUrl = streamResult.avatarUrl ?: channelAvatar)
    } catch (t: Throwable) {
      AppLogger.logError("extractFromChannelLiveTab($label)", t)
      null
    }
  }

  private fun getValidCachedResult(channelId: String): ExtractedStreamResult? {
    return try {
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
      null
    } catch (t: Throwable) {
      AppLogger.logError("getValidCachedResult($channelId)", t)
      null
    }
  }

  private fun saveToCache(channelId: String, result: ExtractedStreamResult) {
    try {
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
    } catch (t: Throwable) {
      AppLogger.logError("saveToCache($channelId)", t)
    }
  }
}
