package com.example.data

import android.content.Context
import android.util.Xml
import com.example.R
import com.example.config.AppConstants
import com.example.model.Channel
import com.example.model.ChannelEpg
import com.example.model.EpgProgram
import com.example.model.PlaylistData
import com.example.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class PlaylistRepository(private val context: Context) {

  private val prefs by lazy {
    context.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)
  }

  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(12, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()
  }

  fun getActivePlaylistUrl(): String {
    return try {
      val custom = prefs.getString(AppConstants.KEY_CUSTOM_PLAYLIST_URL, null)?.trim()
      if (!custom.isNullOrEmpty()) custom else AppConstants.RAW_GITHUB_PLAYLIST_URL
    } catch (t: Throwable) {
      AppLogger.logError("getActivePlaylistUrl", t)
      AppConstants.RAW_GITHUB_PLAYLIST_URL
    }
  }

  suspend fun loadCachedOrBundledPlaylist(): PlaylistData =
    withContext(Dispatchers.IO) {
      try {
        val cachedJson = prefs.getString(AppConstants.KEY_CACHED_PLAYLIST_JSON, null)
        if (!cachedJson.isNullOrBlank()) {
          val parsed = parsePlaylistJson(cachedJson)
          if (parsed.channels.isNotEmpty()) {
            AppLogger.log("Loaded ${parsed.channels.size} channels from SharedPreferences cache")
            return@withContext parsed
          }
        }
      } catch (t: Throwable) {
        AppLogger.logError("loadCachedPlaylist", t)
      }

      return@withContext try {
        val bundledJson =
          context.resources.openRawResource(R.raw.default_playlist).bufferedReader().use {
            it.readText()
          }
        val bundled = parsePlaylistJson(bundledJson)
        AppLogger.log("Loaded ${bundled.channels.size} channels from bundled default_playlist.json")
        bundled
      } catch (t: Throwable) {
        AppLogger.logError("loadBundledPlaylist", t)
        PlaylistData(updatedAt = "", epgUrl = "", channels = emptyList())
      }
    }

  suspend fun fetchRemotePlaylist(): Result<PlaylistData> =
    withContext(Dispatchers.IO) {
      val targetUrl = getActivePlaylistUrl()
      if (targetUrl.contains("YOUR_GITHUB_USER")) {
        return@withContext Result.failure(
          IllegalStateException("RAW_GITHUB_PLAYLIST_URL is still using placeholder slug")
        )
      }

      try {
        AppLogger.log("Fetching remote playlist: $targetUrl")
        val request =
          Request.Builder()
            .url(targetUrl)
            .header("User-Agent", AppConstants.STREAM_USER_AGENT)
            .header("Cache-Control", "no-cache")
            .build()

        httpClient.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            val msg = "HTTP ${response.code} fetching playlist"
            AppLogger.log(msg)
            return@withContext Result.failure(IllegalStateException(msg))
          }
          val body = response.body?.string().orEmpty()
          if (body.isBlank()) {
            val msg = "Empty playlist response"
            AppLogger.log(msg)
            return@withContext Result.failure(IllegalStateException(msg))
          }

          val parsed = parsePlaylistJson(body)
          if (parsed.channels.isEmpty()) {
            val msg = "Playlist contains 0 channels"
            AppLogger.log(msg)
            return@withContext Result.failure(IllegalStateException(msg))
          }

          prefs
            .edit()
            .putString(AppConstants.KEY_CACHED_PLAYLIST_JSON, body)
            .putLong(AppConstants.KEY_CACHED_PLAYLIST_TIME, System.currentTimeMillis())
            .apply()

          AppLogger.log("Remote playlist synced (${parsed.channels.size} channels)")
          Result.success(parsed)
        }
      } catch (t: Throwable) {
        AppLogger.logError("fetchRemotePlaylist", t)
        Result.failure(t)
      }
    }

  suspend fun fetchEpg(epgUrlOverride: String): Map<String, ChannelEpg> =
    withContext(Dispatchers.IO) {
      val effectiveUrl =
        epgUrlOverride.ifBlank { AppConstants.OPTIONAL_XMLTV_EPG_URL }.trim()

      if (effectiveUrl.isBlank()) {
        return@withContext try {
          val cachedXml = prefs.getString(AppConstants.KEY_CACHED_EPG_XML, null)
          if (!cachedXml.isNullOrBlank()) parseXmlTv(cachedXml) else emptyMap()
        } catch (t: Throwable) {
          AppLogger.logError("loadCachedEpg", t)
          emptyMap()
        }
      }

      try {
        AppLogger.log("Fetching XMLTV EPG: $effectiveUrl")
        val request =
          Request.Builder()
            .url(effectiveUrl)
            .header("User-Agent", AppConstants.STREAM_USER_AGENT)
            .build()
        httpClient.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            AppLogger.log("EPG HTTP ${response.code}")
            return@withContext emptyMap()
          }
          val xml = response.body?.string().orEmpty()
          if (xml.isBlank()) return@withContext emptyMap()
          prefs.edit().putString(AppConstants.KEY_CACHED_EPG_XML, xml).apply()
          val parsed = parseXmlTv(xml)
          AppLogger.log("Parsed EPG for ${parsed.size} channels")
          parsed
        }
      } catch (t: Throwable) {
        AppLogger.logError("fetchEpg", t)
        emptyMap()
      }
    }

  internal fun parsePlaylistJson(jsonString: String): PlaylistData {
    val root = JSONObject(jsonString)
    val updatedAt = root.optString("updated_at", "")
    val epgUrl = root.optString("epg_url", "")
    val channelsArray = root.optJSONArray("channels")
    val list = mutableListOf<Channel>()

    if (channelsArray != null) {
      for (i in 0 until channelsArray.length()) {
        val obj = channelsArray.optJSONObject(i) ?: continue
        val id = obj.optString("id", "").trim()
        if (id.isEmpty()) continue
        list.add(
          Channel(
            number = obj.optInt("number", i + 1),
            id = id,
            nameAr = obj.optString("name_ar", ""),
            nameEn = obj.optString("name_en", ""),
            logoUrl = obj.optString("logo_url", ""),
            streamUrl = obj.optString("stream_url", "").trim(),
            youtubeLiveUrl =
              obj.optString(
                "youtube_live_url",
                "https://www.youtube.com/channel/$id/live",
              ),
            epgId = obj.optString("epg_id", id),
            category = obj.optString("category", "News"),
            country = obj.optString("country", ""),
            status = obj.optString("status", "offline"),
          )
        )
      }
    }

    return PlaylistData(
      updatedAt = updatedAt,
      epgUrl = epgUrl,
      channels = list,
    )
  }

  internal fun parseXmlTv(xmlContent: String): Map<String, ChannelEpg> {
    val now = System.currentTimeMillis()
    val programsByChannel = mutableMapOf<String, MutableList<EpgProgram>>()

    val parser = Xml.newPullParser()
    parser.setInput(StringReader(xmlContent))

    var currentChannelId = ""
    var currentStart = 0L
    var currentStop = 0L
    var currentTitle = ""
    var currentDesc = ""
    var insideProgramme = false
    var currentTag = ""

    var eventType = parser.eventType
    while (eventType != XmlPullParser.END_DOCUMENT) {
      when (eventType) {
        XmlPullParser.START_TAG -> {
          currentTag = parser.name.orEmpty().lowercase(Locale.US)
          if (currentTag == "programme") {
            insideProgramme = true
            currentChannelId = parser.getAttributeValue(null, "channel").orEmpty()
            currentStart = parseXmlTvTime(parser.getAttributeValue(null, "start").orEmpty())
            currentStop = parseXmlTvTime(parser.getAttributeValue(null, "stop").orEmpty())
            currentTitle = ""
            currentDesc = ""
          }
        }
        XmlPullParser.TEXT -> {
          if (insideProgramme) {
            val text = parser.text.orEmpty().trim()
            if (text.isNotEmpty()) {
              when (currentTag) {
                "title" -> if (currentTitle.isEmpty()) currentTitle = text
                "desc" -> if (currentDesc.isEmpty()) currentDesc = text
              }
            }
          }
        }
        XmlPullParser.END_TAG -> {
          val tagName = parser.name.orEmpty().lowercase(Locale.US)
          if (tagName == "programme" && insideProgramme) {
            if (currentChannelId.isNotEmpty() && currentTitle.isNotEmpty() && currentStop >= now) {
              val list = programsByChannel.getOrPut(currentChannelId) { mutableListOf() }
              list.add(
                EpgProgram(
                  channelId = currentChannelId,
                  title = currentTitle,
                  description = currentDesc,
                  startMillis = currentStart,
                  endMillis = currentStop,
                )
              )
            }
            insideProgramme = false
          }
          currentTag = ""
        }
      }
      eventType = parser.next()
    }

    return programsByChannel.mapValues { (_, list) ->
      val sorted = list.sortedBy { it.startMillis }
      val current = sorted.firstOrNull { now in it.startMillis..it.endMillis }
      val next = sorted.firstOrNull { it.startMillis > now }
      ChannelEpg(current = current, next = next)
    }
  }

  private fun parseXmlTvTime(raw: String): Long {
    val clean = raw.trim()
    if (clean.isEmpty()) return 0L
    val formats =
      listOf(
        "yyyyMMddHHmmss Z",
        "yyyyMMddHHmmssZ",
        "yyyyMMddHHmmss",
      )
    for (pattern in formats) {
      runCatching {
        val sdf = SimpleDateFormat(pattern, Locale.US)
        if (!pattern.contains("Z")) sdf.timeZone = TimeZone.getTimeZone("UTC")
        sdf.parse(clean)?.time?.let { return it }
      }
    }
    return 0L
  }
}
