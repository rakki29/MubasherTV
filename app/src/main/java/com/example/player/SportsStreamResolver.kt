package com.example.player

import com.example.config.AppConstants
import com.example.model.Channel
import com.example.util.AppLogger
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

data class ResolvedSportsStream(
  val primaryUrl: String,
  val fallbackUrl: String,
  val discoveredBaseUrl: String = "",
)

/**
 * Dynamic HLS stream resolver & updater for built-in Sports channels whose official CDN or
 * Dailymotion/ParaTV endpoints rotate periodically (beIN SPORTS News & Infosport+).
 */
object SportsStreamResolver {
  const val KEY_BEIN_SPORTS_NEWS = "sp_beinsports_news"
  const val KEY_INFOSPORT_PLUS = "sp_infosport"

  const val BEIN_NEWS_CANONICAL_PRIMARY =
    "https://live.kwikmotion.com/beinsportsnewslive/beinsportsnews.smil/playlist.m3u8"
  const val BEIN_NEWS_CANONICAL_BACKUP =
    "https://beinsports-n-us.akamaized.net/hls/live/2033443/beINSPORTSNEWS/master.m3u8"

  const val INFOSPORT_CANONICAL_PRIMARY =
    "https://hls-m010.live-lv3.canalplus-cdn.net/live/disk/infosport-clair-hd/ios-v3-hd-clair/infosport-clair-hd.m3u8"
  const val INFOSPORT_CANONICAL_BACKUP =
    "https://raw.githubusercontent.com/Paradise-91/ParaTV/main/streams/canalplus/infosport-clair-hd.m3u8"

  private const val BEIN_NEWS_LIVE_PAGE_AR =
    "https://www.beinsports.com/ar-mena/%D8%A7%D9%84%D8%A8%D8%AB-%D8%A7%D9%84%D9%85%D8%A8%D8%A7%D8%B4%D8%B1"
  private const val BEIN_NEWS_LIVE_PAGE_EN = "https://www.beinsports.com/en-mena/live"

  private const val IPTV_ORG_SPORT_M3U = "https://iptv-org.github.io/iptv/categories/sports.m3u"
  private const val IPTV_ORG_QA_M3U = "https://iptv-org.github.io/iptv/countries/qa.m3u"
  private const val IPTV_ORG_ARA_M3U = "https://iptv-org.github.io/iptv/languages/ara.m3u"
  private const val IPTV_ORG_FR_M3U = "https://iptv-org.github.io/iptv/countries/fr.m3u"
  private const val PARATV_MAIN_M3U =
    "https://raw.githubusercontent.com/Paradise-91/ParaTV/main/playlists/paratv/main/paratv.m3u"
  private const val FREE_TV_FR_M3U =
    "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_france.m3u8"
  private const val SCHUMIJO_FR_M3U =
    "https://raw.githubusercontent.com/schumijo/iptv/main/fr.m3u8"

  private val BEIN_NEWS_FALLBACKS =
    listOf(
      BEIN_NEWS_CANONICAL_PRIMARY,
      BEIN_NEWS_CANONICAL_BACKUP,
    )

  private val INFOSPORT_FALLBACKS =
    listOf(
      INFOSPORT_CANONICAL_PRIMARY,
      INFOSPORT_CANONICAL_BACKUP,
      "https://raw.githubusercontent.com/Paradise-91/ParaTV/main/streams/canalplus/infosport-dm.m3u8",
    )

  private val M3U8_REGEX =
    Regex("""https?://[^\s"'<>\\]+\.m3u8(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
  private val DAILYMOTION_ID_REGEX =
    Regex(
      """(?:dailymotion\.com/(?:embed/)?video/|dailymotion[_-]?id["'\s:=]+)([a-z0-9]{5,12})""",
      RegexOption.IGNORE_CASE,
    )
  private val JSON_URL_REGEX = Regex(""""url"\s*:\s*"([^"]+\.m3u8[^"]*)"""", RegexOption.IGNORE_CASE)
  private val ATTR_REGEX = Regex("""([\w-]+)="([^"]*)"""")

  private const val M3U_CACHE_TTL_MS = 12L * 60L * 1000L

  @Volatile private var cachedSportsM3u: Map<String, List<String>> = emptyMap()
  @Volatile private var cachedSportsM3uAtMs: Long = 0L

  fun canonicalKeyFor(channel: Channel): String? {
    val id = channel.id.trim().lowercase(Locale.US)
    val epg = channel.epgId.trim().lowercase(Locale.US)
    val url = channel.streamUrl.trim().lowercase(Locale.US)
    val nameEn = channel.nameEn.trim().lowercase(Locale.US)
    val nameAr = channel.nameAr.trim()

    if (
      id == KEY_BEIN_SPORTS_NEWS ||
      epg == "beinsportsnews.qa" ||
      url.contains("beinsportsnews") ||
      nameEn.contains("bein sports news") ||
      nameAr.contains("بين سبور الإخبارية") ||
      nameAr.contains("بي إن سبورتس الإخبارية")
    ) {
      return KEY_BEIN_SPORTS_NEWS
    }

    if (
      id == KEY_INFOSPORT_PLUS ||
      epg == "infosportplus.fr" ||
      epg == "infosport.fr" ||
      url.contains("infosport") ||
      nameEn.contains("infosport") ||
      nameAr.contains("إنفوسبور") ||
      nameAr.contains("انفوسبور")
    ) {
      return KEY_INFOSPORT_PLUS
    }

    return null
  }

  fun needsDynamicResolution(channel: Channel): Boolean = canonicalKeyFor(channel) != null

  private fun unescapeHtmlAndJson(raw: String): String =
    raw
      .replace("\\/", "/")
      .replace("\\u002F", "/", ignoreCase = true)
      .replace("\\u0026", "&", ignoreCase = true)
      .replace("\\u003A", ":", ignoreCase = true)
      .replace("&amp;", "&", ignoreCase = true)

  private fun cleanUrl(raw: String): String =
    unescapeHtmlAndJson(raw).trim().trimEnd(',', ';', '"', '\'', ')', ']')

  internal fun parseM3uEntriesForSports(m3uText: String): Map<String, List<String>> {
    if (m3uText.isBlank()) return emptyMap()
    val result = linkedMapOf<String, MutableList<String>>(
      KEY_BEIN_SPORTS_NEWS to mutableListOf(),
      KEY_INFOSPORT_PLUS to mutableListOf(),
    )
    var pendingMeta = ""
    m3uText.lineSequence().forEach { rawLine ->
      val line = rawLine.trim()
      if (line.isEmpty()) return@forEach
      if (line.startsWith("#EXTINF", ignoreCase = true)) {
        pendingMeta = line
      } else if (!line.startsWith("#") && line.startsWith("http", ignoreCase = true)) {
        val metaLower = pendingMeta.lowercase(Locale.US)
        val attrs =
          ATTR_REGEX.findAll(pendingMeta).associate {
            it.groupValues[1].lowercase(Locale.US) to it.groupValues[2].lowercase(Locale.US)
          }
        val tvgId = attrs["tvg-id"].orEmpty()
        val tvgName = attrs["tvg-name"].orEmpty()
        val combined = "$tvgId $tvgName $metaLower ${line.lowercase(Locale.US)}"

        when {
          combined.contains("beinsportsnews") ||
            combined.contains("bein sports news") ||
            combined.contains("bein_news") ||
            combined.contains("بين سبور الإخبارية") -> {
            if (!result.getValue(KEY_BEIN_SPORTS_NEWS).contains(line)) {
              result.getValue(KEY_BEIN_SPORTS_NEWS).add(line)
            }
          }
          combined.contains("infosport") -> {
            if (!result.getValue(KEY_INFOSPORT_PLUS).contains(line)) {
              result.getValue(KEY_INFOSPORT_PLUS).add(line)
            }
          }
        }
        pendingMeta = ""
      }
    }
    return result
  }

  internal fun extractM3u8Candidates(text: String): List<String> {
    if (text.isBlank()) return emptyList()
    val unescaped = unescapeHtmlAndJson(text)
    return M3U8_REGEX.findAll(unescaped)
      .map { cleanUrl(it.value) }
      .filter { it.startsWith("http", ignoreCase = true) }
      .distinct()
      .toList()
  }

  private fun fetchText(client: OkHttpClient, url: String, referer: String? = null): String? {
    val reqBuilder =
      Request.Builder()
        .url(url)
        .header("User-Agent", AppConstants.STREAM_USER_AGENT)
        .header("Accept", "*/*")
    if (!referer.isNullOrBlank()) {
      reqBuilder.header("Referer", referer)
    }
    return runCatching {
      client.newCall(reqBuilder.build()).execute().use { resp ->
        if (!resp.isSuccessful) null else resp.body?.string()
      }
    }.getOrNull()
  }

  private fun probePlayableStream(
    client: OkHttpClient,
    url: String,
    referer: String? = null,
  ): Boolean {
    if (!FranceTntStreamResolver.isPlayableStreamUrl(url)) return false
    val shortClient =
      client.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()
    val reqBuilder =
      Request.Builder()
        .url(url)
        .header("User-Agent", AppConstants.STREAM_USER_AGENT)
        .header("Accept", "application/vnd.apple.mpegurl, application/x-mpegurl, */*")
    if (!referer.isNullOrBlank()) {
      reqBuilder.header("Referer", referer)
    }
    return runCatching {
      shortClient.newCall(reqBuilder.build()).execute().use { resp ->
        if (!resp.isSuccessful) return@use false
        val body = resp.body?.string().orEmpty()
        body.contains("#EXTM3U", ignoreCase = true) || body.contains(".ts", ignoreCase = true) || body.contains(".m3u8", ignoreCase = true)
      }
    }.getOrDefault(false)
  }

  private fun resolveDailymotionHls(client: OkHttpClient, htmlOrM3u: String): String? {
    val dmId = DAILYMOTION_ID_REGEX.find(htmlOrM3u)?.groupValues?.getOrNull(1)?.trim() ?: return null
    val metaUrl = "https://www.dailymotion.com/player/metadata/video/$dmId"
    val json = fetchText(client, metaUrl, referer = "https://www.dailymotion.com/") ?: return null
    val unescaped = unescapeHtmlAndJson(json)
    return JSON_URL_REGEX.find(unescaped)?.groupValues?.getOrNull(1)?.let(::cleanUrl)
  }

  private suspend fun getCommunitySportsCandidates(client: OkHttpClient): Map<String, List<String>> {
    val now = System.currentTimeMillis()
    if (cachedSportsM3u.isNotEmpty() && now - cachedSportsM3uAtMs < M3U_CACHE_TTL_MS) {
      return cachedSportsM3u
    }
    val sources =
      listOf(
        PARATV_MAIN_M3U,
        IPTV_ORG_SPORT_M3U,
        IPTV_ORG_QA_M3U,
        IPTV_ORG_FR_M3U,
        FREE_TV_FR_M3U,
        SCHUMIJO_FR_M3U,
        IPTV_ORG_ARA_M3U,
      )
    val merged = linkedMapOf<String, MutableList<String>>(
      KEY_BEIN_SPORTS_NEWS to mutableListOf(),
      KEY_INFOSPORT_PLUS to mutableListOf(),
    )
    coroutineScope {
      sources.map { src ->
        async(Dispatchers.IO) {
          withTimeoutOrNull(4_000L) {
            fetchText(client, src)?.let(::parseM3uEntriesForSports)
          }
        }
      }.awaitAll().filterNotNull().forEach { map ->
        map.forEach { (key, list) ->
          val target = merged.getOrPut(key) { mutableListOf() }
          list.forEach { url -> if (!target.contains(url)) target.add(url) }
        }
      }
    }
    if (merged.values.any { it.isNotEmpty() }) {
      cachedSportsM3u = merged
      cachedSportsM3uAtMs = now
    }
    return merged
  }

  suspend fun resolveStream(
    channel: Channel,
    client: OkHttpClient,
    forceRefresh: Boolean = false,
  ): ResolvedSportsStream =
    withContext(Dispatchers.IO) {
      val key = canonicalKeyFor(channel)
        ?: return@withContext ResolvedSportsStream(
          primaryUrl = channel.streamUrl,
          fallbackUrl = channel.backupStreamUrl,
        )

      val shortClient =
        client.newBuilder()
          .connectTimeout(5, TimeUnit.SECONDS)
          .readTimeout(6, TimeUnit.SECONDS)
          .build()

      val candidates = linkedSetOf<String>()
      if (channel.streamUrl.isNotBlank()) candidates.add(channel.streamUrl.trim())
      if (channel.backupStreamUrl.isNotBlank()) candidates.add(channel.backupStreamUrl.trim())

      if (key == KEY_BEIN_SPORTS_NEWS) {
        candidates.addAll(BEIN_NEWS_FALLBACKS)
      } else {
        candidates.addAll(INFOSPORT_FALLBACKS)
      }

      val community =
        withTimeoutOrNull(4_500L) {
          if (forceRefresh) cachedSportsM3uAtMs = 0L
          getCommunitySportsCandidates(shortClient)
        }.orEmpty()
      candidates.addAll(community[key].orEmpty())

      if (key == KEY_BEIN_SPORTS_NEWS) {
        coroutineScope {
          listOf(BEIN_NEWS_LIVE_PAGE_AR, BEIN_NEWS_LIVE_PAGE_EN).map { pageUrl ->
            async(Dispatchers.IO) {
              withTimeoutOrNull(4_000L) {
                fetchText(shortClient, pageUrl)?.let { html ->
                  extractM3u8Candidates(html).filter {
                    it.contains("bein", ignoreCase = true) || it.contains("kwikmotion", ignoreCase = true)
                  }
                }
              }
            }
          }.awaitAll().filterNotNull().flatten().forEach { candidates.add(it) }
        }
      }

      val probed = mutableListOf<String>()
      for (candidate in candidates) {
        val cleaned = candidate.trim()
        if (!FranceTntStreamResolver.isPlayableStreamUrl(cleaned)) continue
        val resolvedCandidate =
          if (cleaned.contains("dailymotion.com", ignoreCase = true)) {
            resolveDailymotionHls(shortClient, cleaned) ?: continue
          } else {
            cleaned
          }
        val ref =
          if (resolvedCandidate.contains("kwikmotion", ignoreCase = true)) "https://www.beinsports.com/"
          else null
        if (probePlayableStream(shortClient, resolvedCandidate, referer = ref)) {
          probed.add(resolvedCandidate)
          break
        }
      }

      val fallbackDefaults =
        if (key == KEY_BEIN_SPORTS_NEWS) BEIN_NEWS_FALLBACKS else INFOSPORT_FALLBACKS
      val primary =
        probed.firstOrNull()
          ?: channel.streamUrl.trim().ifBlank { fallbackDefaults.first() }
      val backup =
        candidates
          .firstOrNull { !it.equals(primary, ignoreCase = true) && FranceTntStreamResolver.isPlayableStreamUrl(it) }
          ?: fallbackDefaults.firstOrNull { !it.equals(primary, ignoreCase = true) }.orEmpty()

      AppLogger.log("SportsStreamResolver($key) -> primary=$primary")
      ResolvedSportsStream(
        primaryUrl = primary,
        fallbackUrl = backup,
        discoveredBaseUrl = probed.firstOrNull().orEmpty(),
      )
    }

  suspend fun fetchLatestSportsUpdatesFromSources(
    client: OkHttpClient,
    currentChannels: List<Channel>,
  ): Map<String, String> =
    withContext(Dispatchers.IO) {
      val updates = linkedMapOf<String, String>()
      val sportsChannels = currentChannels.filter { needsDynamicResolution(it) }
      if (sportsChannels.isEmpty()) return@withContext updates

      coroutineScope {
        sportsChannels.map { ch ->
          async(Dispatchers.IO) {
            runCatching {
              val resolved = resolveStream(ch, client, forceRefresh = false)
              val key = canonicalKeyFor(ch)
              if (resolved.discoveredBaseUrl.isNotBlank() && key != null) {
                key to resolved.discoveredBaseUrl
              } else {
                null
              }
            }.getOrNull()
          }
        }.awaitAll().filterNotNull().forEach { (k, url) ->
          updates[k] = url
        }
      }
      updates
    }
}
