package com.example.data

import android.content.Context
import android.util.Xml
import com.example.R
import com.example.config.AppConstants
import com.example.i18n.AppLanguage
import com.example.i18n.AppStringsProvider
import com.example.model.Channel
import com.example.model.ChannelEpg
import com.example.model.DpadUpDownAction
import com.example.model.EpgProgram
import com.example.model.OkButtonAction
import com.example.model.PlaylistData
import com.example.model.PlaylistSource
import com.example.model.RemotePreferences
import com.example.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

class PlaylistRepository(private val context: Context) {

  data class StartupSnapshot(
    val language: AppLanguage,
    val remotePreferences: RemotePreferences,
    val playlistSources: List<PlaylistSource>,
    val activeSource: PlaylistSource,
    val playlistData: PlaylistData,
    val favorites: Set<String>,
    val lastChannelId: String?,
  )

  private val prefs by lazy {
    context.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)
  }

  private val httpClient: OkHttpClient by lazy {
    com.example.App.sharedClient(context)
  }

  // --- Language Preferences ---

  fun getLanguage(): AppLanguage =
    try {
      AppLanguage.fromCode(prefs.getString(AppConstants.KEY_APP_LANGUAGE, AppLanguage.ENGLISH.code))
    } catch (t: Throwable) {
      AppLogger.logError("getLanguage", t)
      AppLanguage.ENGLISH
    }

  fun saveLanguage(language: AppLanguage) {
    try {
      prefs.edit().putString(AppConstants.KEY_APP_LANGUAGE, language.code).apply()
    } catch (t: Throwable) {
      AppLogger.logError("saveLanguage", t)
    }
  }

  // --- Remote Control Preferences ---

  fun getRemotePreferences(): RemotePreferences =
    try {
      RemotePreferences(
        upDownAction =
          DpadUpDownAction.fromKey(
            prefs.getString(AppConstants.KEY_DPAD_UPDOWN_MODE, DpadUpDownAction.PREV_NEXT.key)
          ),
        okAction =
          OkButtonAction.fromKey(
            prefs.getString(AppConstants.KEY_OK_BUTTON_ACTION, OkButtonAction.SHOW_INFO_BAR.key)
          ),
        osdTimeoutSeconds =
          prefs.getInt(AppConstants.KEY_OSD_TIMEOUT_SECONDS, AppConstants.DEFAULT_OSD_TIMEOUT_SECONDS)
            .coerceIn(3, 30),
      )
    } catch (t: Throwable) {
      AppLogger.logError("getRemotePreferences", t)
      RemotePreferences()
    }

  fun saveRemotePreferences(remotePrefs: RemotePreferences) {
    try {
      prefs
        .edit()
        .putString(AppConstants.KEY_DPAD_UPDOWN_MODE, remotePrefs.upDownAction.key)
        .putString(AppConstants.KEY_OK_BUTTON_ACTION, remotePrefs.okAction.key)
        .putInt(AppConstants.KEY_OSD_TIMEOUT_SECONDS, remotePrefs.osdTimeoutSeconds)
        .apply()
    } catch (t: Throwable) {
      AppLogger.logError("saveRemotePreferences", t)
    }
  }

  // --- Favorites & Last Channel ---

  fun getFavoriteChannelIds(): Set<String> =
    try {
      prefs.getStringSet(AppConstants.KEY_FAVORITE_CHANNEL_IDS, emptySet())?.toSet() ?: emptySet()
    } catch (t: Throwable) {
      AppLogger.logError("getFavoriteChannelIds", t)
      emptySet()
    }

  fun saveFavoriteChannelIds(ids: Set<String>) {
    try {
      prefs.edit().putStringSet(AppConstants.KEY_FAVORITE_CHANNEL_IDS, ids.toSet()).apply()
    } catch (t: Throwable) {
      AppLogger.logError("saveFavoriteChannelIds", t)
    }
  }

  fun getLastChannelId(): String? =
    try {
      prefs.getString(AppConstants.KEY_LAST_CHANNEL_ID, null)?.takeIf { it.isNotBlank() }
    } catch (t: Throwable) {
      AppLogger.logError("getLastChannelId", t)
      null
    }

  fun saveLastChannelId(channelId: String) {
    try {
      prefs.edit().putString(AppConstants.KEY_LAST_CHANNEL_ID, channelId).apply()
    } catch (t: Throwable) {
      AppLogger.logError("saveLastChannelId", t)
    }
  }

  // --- Playlist Sources (Built-in Gist + Custom M3U) ---

  fun getDefaultPlaylistSource(language: AppLanguage = getLanguage()): PlaylistSource {
    val overrideUrl =
      try {
        prefs.getString(AppConstants.KEY_DEFAULT_PLAYLIST_URL_OVERRIDE, null)?.trim()
      } catch (_: Throwable) {
        null
      }
    val effectiveUrl =
      if (!overrideUrl.isNullOrBlank()) overrideUrl else AppConstants.DEFAULT_PLAYLIST_URL
    return PlaylistSource(
      id = AppConstants.DEFAULT_PLAYLIST_ID,
      name = AppStringsProvider.forLanguage(language).defaultPlaylistName,
      url = effectiveUrl,
      isDefault = true,
    )
  }

  fun getCustomPlaylists(): List<PlaylistSource> {
    return try {
      val raw = prefs.getString(AppConstants.KEY_CUSTOM_PLAYLISTS_JSON, null) ?: return emptyList()
      val arr = JSONArray(raw)
      val list = mutableListOf<PlaylistSource>()
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val id = obj.optString("id", "").trim()
        val name = obj.optString("name", "").trim()
        val url = obj.optString("url", "").trim()
        if (id.isNotEmpty() && name.isNotEmpty() && url.isNotEmpty()) {
          list.add(PlaylistSource(id = id, name = name, url = url, isDefault = false))
        }
      }
      list
    } catch (t: Throwable) {
      AppLogger.logError("getCustomPlaylists", t)
      emptyList()
    }
  }

  fun getAllPlaylistSources(language: AppLanguage = getLanguage()): List<PlaylistSource> =
    listOf(getDefaultPlaylistSource(language)) + getCustomPlaylists()

  fun getActivePlaylistId(): String =
    try {
      prefs.getString(AppConstants.KEY_ACTIVE_PLAYLIST_ID, AppConstants.DEFAULT_PLAYLIST_ID)
        ?: AppConstants.DEFAULT_PLAYLIST_ID
    } catch (_: Throwable) {
      AppConstants.DEFAULT_PLAYLIST_ID
    }

  fun getActivePlaylistSource(language: AppLanguage = getLanguage()): PlaylistSource {
    val activeId = getActivePlaylistId()
    val all = getAllPlaylistSources(language)
    return all.firstOrNull { it.id == activeId } ?: all.first()
  }

  fun setActivePlaylistId(playlistId: String) {
    try {
      prefs.edit().putString(AppConstants.KEY_ACTIVE_PLAYLIST_ID, playlistId).apply()
    } catch (t: Throwable) {
      AppLogger.logError("setActivePlaylistId", t)
    }
  }

  fun addCustomPlaylist(name: String, url: String): PlaylistSource {
    val source =
      PlaylistSource(
        id = "custom_${UUID.randomUUID().toString().take(8)}",
        name = name.trim(),
        url = url.trim(),
        isDefault = false,
      )
    val updated = getCustomPlaylists() + source
    saveCustomPlaylists(updated)
    setActivePlaylistId(source.id)
    return source
  }

  fun removeCustomPlaylist(playlistId: String) {
    val updated = getCustomPlaylists().filterNot { it.id == playlistId }
    saveCustomPlaylists(updated)
    if (getActivePlaylistId() == playlistId) {
      setActivePlaylistId(AppConstants.DEFAULT_PLAYLIST_ID)
    }
    try {
      prefs.edit().remove("${AppConstants.KEY_CACHED_PLAYLIST_RAW}$playlistId").apply()
    } catch (_: Throwable) {
    }
  }

  fun updateActivePlaylistUrl(newUrl: String) {
    val cleanUrl = newUrl.trim()
    val activeId = getActivePlaylistId()
    if (activeId == AppConstants.DEFAULT_PLAYLIST_ID) {
      prefs.edit().putString(AppConstants.KEY_DEFAULT_PLAYLIST_URL_OVERRIDE, cleanUrl).apply()
    } else {
      val updated =
        getCustomPlaylists().map {
          if (it.id == activeId) it.copy(url = cleanUrl) else it
        }
      saveCustomPlaylists(updated)
    }
    try {
      prefs.edit().remove("${AppConstants.KEY_CACHED_PLAYLIST_RAW}$activeId").apply()
    } catch (_: Throwable) {
    }
  }

  fun resetToDefaultPlaylist() {
    try {
      prefs
        .edit()
        .putString(AppConstants.KEY_ACTIVE_PLAYLIST_ID, AppConstants.DEFAULT_PLAYLIST_ID)
        .remove(AppConstants.KEY_DEFAULT_PLAYLIST_URL_OVERRIDE)
        .remove(AppConstants.KEY_CHANNEL_OVERRIDES_JSON)
        .remove("${AppConstants.KEY_CACHED_PLAYLIST_RAW}${AppConstants.DEFAULT_PLAYLIST_ID}")
        .apply()
      AppLogger.log("Reset playlist & channel links to built-in default Gist.")
    } catch (t: Throwable) {
      AppLogger.logError("resetToDefaultPlaylist", t)
    }
  }

  private fun saveCustomPlaylists(list: List<PlaylistSource>) {
    try {
      val arr = JSONArray()
      list.forEach { item ->
        arr.put(
          JSONObject().apply {
            put("id", item.id)
            put("name", item.name)
            put("url", item.url)
          }
        )
      }
      prefs.edit().putString(AppConstants.KEY_CUSTOM_PLAYLISTS_JSON, arr.toString()).apply()
    } catch (t: Throwable) {
      AppLogger.logError("saveCustomPlaylists", t)
    }
  }

  // --- Individual Channel Link Overrides ---

  fun getChannelOverrides(): Map<String, String> {
    return try {
      val raw = prefs.getString(AppConstants.KEY_CHANNEL_OVERRIDES_JSON, null) ?: return emptyMap()
      val obj = JSONObject(raw)
      val map = mutableMapOf<String, String>()
      obj.keys().forEach { key ->
        val value = obj.optString(key, "").trim()
        if (value.isNotEmpty()) map[key] = value
      }
      map
    } catch (t: Throwable) {
      AppLogger.logError("getChannelOverrides", t)
      emptyMap()
    }
  }

  fun saveChannelOverride(channelId: String, newStreamUrl: String) {
    try {
      val map = getChannelOverrides().toMutableMap()
      val clean = newStreamUrl.trim()
      if (clean.isEmpty()) map.remove(channelId) else map[channelId] = clean
      val obj = JSONObject()
      map.forEach { (k, v) -> obj.put(k, v) }
      prefs.edit().putString(AppConstants.KEY_CHANNEL_OVERRIDES_JSON, obj.toString()).apply()
    } catch (t: Throwable) {
      AppLogger.logError("saveChannelOverride", t)
    }
  }

  private fun applyChannelOverrides(data: PlaylistData): PlaylistData {
    val overrides = getChannelOverrides()
    if (overrides.isEmpty()) return data
    return data.copy(
      channels =
        data.channels.map { ch ->
          val overrideUrl = overrides[ch.id]
          if (!overrideUrl.isNullOrBlank()) ch.copy(streamUrl = overrideUrl) else ch
        }
    )
  }

  // --- Loading & Parsing ---

  suspend fun loadStartupSnapshot(): StartupSnapshot =
    withContext(Dispatchers.IO) {
      val lang = getLanguage()
      val remotePrefs = getRemotePreferences()
      val sources = getAllPlaylistSources(lang)
      val activeSource = getActivePlaylistSource(lang)
      val playlist = loadCachedOrBundledPlaylist(activeSource.id)
      val favorites = getFavoriteChannelIds()
      val lastChannelId = getLastChannelId()
      StartupSnapshot(
        language = lang,
        remotePreferences = remotePrefs,
        playlistSources = sources,
        activeSource = activeSource,
        playlistData = playlist,
        favorites = favorites,
        lastChannelId = lastChannelId,
      )
    }

  suspend fun loadCachedOrBundledPlaylist(playlistId: String = getActivePlaylistId()): PlaylistData =
    withContext(Dispatchers.IO) {
      try {
        val cachedRaw = prefs.getString("${AppConstants.KEY_CACHED_PLAYLIST_RAW}$playlistId", null)
        if (!cachedRaw.isNullOrBlank()) {
          val parsed = parsePlaylistContent(cachedRaw)
          if (parsed.channels.isNotEmpty()) {
            AppLogger.log("Loaded ${parsed.channels.size} channels from cache ($playlistId)")
            return@withContext applyChannelOverrides(parsed)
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
        val bundled = parsePlaylistContent(bundledJson)
        AppLogger.log("Loaded ${bundled.channels.size} fallback channels from default_playlist.json")
        applyChannelOverrides(bundled)
      } catch (t: Throwable) {
        AppLogger.logError("loadBundledPlaylist", t)
        PlaylistData(updatedAt = "", epgUrl = "", channels = INSTANT_FALLBACK_CHANNELS)
      }
    }

  suspend fun fetchPlaylist(source: PlaylistSource = getActivePlaylistSource()): Result<PlaylistData> =
    withContext(Dispatchers.IO) {
      val targetUrl = source.url.trim()
      if (targetUrl.isEmpty()) {
        return@withContext Result.failure(IllegalArgumentException("Playlist URL is empty"))
      }

      try {
        AppLogger.log("Fetching playlist '${source.name}' -> $targetUrl")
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

          val parsed = parsePlaylistContent(body)
          if (parsed.channels.isEmpty()) {
            val msg = "Playlist parsed 0 channels"
            AppLogger.log(msg)
            return@withContext Result.failure(IllegalStateException(msg))
          }

          prefs
            .edit()
            .putString("${AppConstants.KEY_CACHED_PLAYLIST_RAW}${source.id}", body)
            .apply()

          AppLogger.log("Synced '${source.name}' (${parsed.channels.size} channels)")
          Result.success(applyChannelOverrides(parsed))
        }
      } catch (t: Throwable) {
        AppLogger.logError("fetchPlaylist(${source.name})", t)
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

  fun buildHourlyScheduleEpg(
    channel: Channel,
    language: AppLanguage,
    nowMillis: Long = System.currentTimeMillis(),
  ): ChannelEpg {
    val strings = AppStringsProvider.forLanguage(language)
    val cal = Calendar.getInstance().apply {
      timeInMillis = nowMillis
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val dayStart = cal.timeInMillis
    val hourMs = 60L * 60L * 1000L
    val currentHourIndex = ((nowMillis - dayStart) / hourMs).toInt().coerceIn(0, 23)

    val epgKey = channel.epgId.ifBlank { channel.id }
    val titles = strings.epgHourlyTitles
    val channelsSlotOffset = (channel.number - 1).coerceAtLeast(0)

    val fullDaySchedule =
      (0 until 24).map { hour ->
        val start = dayStart + hour * hourMs
        val end = start + hourMs
        val isCurrent = hour == currentHourIndex
        val title =
          if (isCurrent && channel.programTitle.isNotBlank()) {
            channel.programTitle
          } else {
            titles[(hour + channelsSlotOffset) % titles.size]
          }
        val desc =
          if (hour % 2 == 0) strings.defaultCurrentDesc else strings.defaultNextDesc
        EpgProgram(
          channelId = epgKey,
          title = title,
          description = desc,
          startMillis = start,
          endMillis = end,
        )
      }

    val currentProgram = fullDaySchedule[currentHourIndex]
    val nextProgram =
      if (currentHourIndex + 1 < 24) {
        fullDaySchedule[currentHourIndex + 1]
      } else {
        EpgProgram(
          channelId = epgKey,
          title = titles[(channelsSlotOffset) % titles.size],
          description = strings.defaultNextDesc,
          startMillis = dayStart + 24 * hourMs,
          endMillis = dayStart + 25 * hourMs,
        )
      }

    return ChannelEpg(
      current = currentProgram,
      next = nextProgram,
      upcoming = fullDaySchedule,
    )
  }

  internal fun parsePlaylistContent(rawContent: String): PlaylistData {
    val trimmed = rawContent.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
    return if (trimmed.startsWith("{")) {
      parsePlaylistJson(trimmed)
    } else {
      parseM3uPlaylist(trimmed)
    }
  }

  internal fun parseM3uPlaylist(m3uContent: String): PlaylistData {
    val channels = mutableListOf<Channel>()
    var epgUrl = ""

    var pendingId = ""
    var pendingName = ""
    var pendingLogo = ""
    var pendingGroup = "News"
    var hasPendingExtInf = false

    val attrRegex = Regex("""([\w-]+)="([^"]*)"""")

    m3uContent.lineSequence().forEach { rawLine ->
      val line = rawLine.trim()
      if (line.isEmpty()) return@forEach

      when {
        line.startsWith("#EXTM3U", ignoreCase = true) -> {
          attrRegex.findAll(line).forEach { match ->
            val key = match.groupValues[1].lowercase(Locale.US)
            val value = match.groupValues[2].trim()
            if ((key == "url-tvg" || key == "x-tvg-url") && value.isNotEmpty()) {
              epgUrl = value
            }
          }
        }

        line.startsWith("#EXTINF", ignoreCase = true) -> {
          hasPendingExtInf = true
          pendingId = ""
          pendingLogo = ""
          pendingGroup = "News"
          pendingName = ""

          val headerPart = line.substringBeforeLast(",", line)
          val commaPart = line.substringAfterLast(",", "").trim()
          var tvgName = ""

          attrRegex.findAll(headerPart).forEach { match ->
            val key = match.groupValues[1].lowercase(Locale.US)
            val value = match.groupValues[2].trim()
            when (key) {
              "tvg-id" -> pendingId = value
              "tvg-name" -> tvgName = value
              "tvg-logo" -> pendingLogo = value
              "group-title" -> if (value.isNotEmpty()) pendingGroup = value
            }
          }
          pendingName = commaPart.ifBlank { tvgName }.ifBlank { "Channel ${channels.size + 1}" }
        }

        line.startsWith("#") -> {
          // Skip other M3U metadata tags (#EXTVLCOPT, #KODIPROP, #EXTGRP, comments)
        }

        line.startsWith("http://", ignoreCase = true) ||
          line.startsWith("https://", ignoreCase = true) ||
          line.startsWith("rtmp://", ignoreCase = true) -> {
          val index = channels.size + 1
          val displayTitle =
            if (hasPendingExtInf && pendingName.isNotBlank()) pendingName
            else "Channel $index"

          val derivedId =
            pendingId.ifBlank {
              displayTitle.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "ch_$index" }
            } + "_$index"

          // Extract clean Arabic / English names if formatted as "NameAr (NameEn)" or single string
          val arMatch = Regex("""[\u0600-\u06FF]""").containsMatchIn(displayTitle)
          val nameEn: String
          val nameAr: String
          if (displayTitle.contains("(") && displayTitle.contains(")")) {
            val beforeParen = displayTitle.substringBefore("(").trim()
            val insideParen = displayTitle.substringAfter("(").substringBeforeLast(")").trim()
            if (Regex("""[\u0600-\u06FF]""").containsMatchIn(beforeParen)) {
              nameAr = beforeParen
              nameEn = insideParen.ifBlank { beforeParen }
            } else {
              nameEn = beforeParen
              nameAr = insideParen.ifBlank { beforeParen }
            }
          } else if (arMatch) {
            nameAr = displayTitle
            nameEn = pendingId.substringBefore(".").ifBlank { displayTitle }
          } else {
            nameEn = displayTitle
            nameAr = displayTitle
          }

          channels.add(
            Channel(
              number = index,
              id = derivedId,
              nameAr = nameAr,
              nameEn = nameEn,
              logoUrl = pendingLogo,
              streamUrl = line,
              backupStreamUrl = "",
              programTitle = "",
              epgId = pendingId.ifBlank { derivedId },
              category = pendingGroup.ifBlank { "News" },
              country = "",
              status = "online",
            )
          )

          hasPendingExtInf = false
          pendingId = ""
          pendingName = ""
          pendingLogo = ""
          pendingGroup = "News"
        }
      }
    }

    return PlaylistData(
      updatedAt = SimpleDateFormat("HH:mm", Locale.US).format(System.currentTimeMillis()),
      epgUrl = epgUrl,
      channels = channels,
    )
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
            backupStreamUrl = obj.optString("backup_stream_url", "").trim(),
            programTitle = obj.optString("program_title", "").trim(),
            epgId = obj.optString("epg_id", id),
            category = obj.optString("category", "News"),
            country = obj.optString("country", ""),
            status = obj.optString("status", "online"),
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
      val upcoming = sorted.filter { it.endMillis >= now - 3_600_000L }.take(48)
      ChannelEpg(current = current, next = next, upcoming = upcoming)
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

  companion object {
    val INSTANT_FALLBACK_CHANNELS: List<Channel> =
      listOf(
        Channel(
          number = 1,
          id = "aljazeera_ar",
          nameAr = "الجزيرة",
          nameEn = "Al Jazeera Arabic",
          logoUrl = "https://upload.wikimedia.org/wikipedia/ar/thumb/7/71/Aljazeera.svg/240px-Aljazeera.svg.png",
          streamUrl = "https://live-hls-web-aja.getaj.net/AJA/index.m3u8",
          backupStreamUrl = "https://live-hls-web-aja-cdn.getaj.net/AJA/index.m3u8",
          programTitle = "24/7 Live News Coverage",
          epgId = "AlJazeera.qa",
          category = "News",
        ),
        Channel(
          number = 2,
          id = "alarabiya",
          nameAr = "العربية",
          nameEn = "Al Arabiya",
          logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/e/e0/Al-Arabiya_new_logo.svg/250px-Al-Arabiya_new_logo.svg.png",
          streamUrl = "https://live.alarabiya.net/alarabiapublish/alarabiya.smil/playlist.m3u8",
          backupStreamUrl = "https://live.alarabiya.net/alarabiapublish/alarabiya.smil/playlist_1080p.m3u8",
          programTitle = "Main News Bulletin",
          epgId = "AlArabiya.ae",
          category = "News",
        ),
        Channel(
          number = 3,
          id = "alhadath",
          nameAr = "الحدث",
          nameEn = "Al Hadath",
          logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/3/3e/Al_Hadath_TV_logo_2023.svg/250px-Al_Hadath_TV_logo_2023.svg.png",
          streamUrl = "https://av.alarabiya.net/alarabiapublish/alhadath.smil/playlist.m3u8",
          backupStreamUrl = "https://live.alarabiya.net/alarabiapublish/alhadath.smil/playlist.m3u8",
          programTitle = "Breaking News & Analysis",
          epgId = "AlHadath.ae",
          category = "News",
        ),
        Channel(
          number = 4,
          id = "skynews_arabia",
          nameAr = "سكاي نيوز عربية",
          nameEn = "Sky News Arabia",
          logoUrl = "https://upload.wikimedia.org/wikipedia/en/thumb/f/fd/Sky_News_Arabia_2022_logo.svg/320px-Sky_News_Arabia_2022_logo.svg.png",
          streamUrl = "https://stream.skynewsarabia.com/ott/ott.m3u8",
          backupStreamUrl = "https://live-stream.skynewsarabia.com/c-horizontal-channel/horizontal-stream/index.m3u8",
          programTitle = "Live Newsroom",
          epgId = "SkyNewsArabia.ae",
          category = "News",
        ),
        Channel(
          number = 5,
          id = "france24_ar",
          nameAr = "فرانس 24",
          nameEn = "France 24 Arabic",
          logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/c/c1/France_24_logo_%282013%29.svg/250px-France_24_logo_%282013%29.svg.png",
          streamUrl = "https://live.france24.com/hls/live/2037222/F24_AR_HI_HLS/master_5000.m3u8",
          backupStreamUrl = "https://cdn.france24.com/hls/live/2037222/F24_AR_HI_HLS/master.m3u8",
          programTitle = "World News 24/7",
          epgId = "France24Arabic.fr",
          category = "News",
        ),
      )
  }
}
