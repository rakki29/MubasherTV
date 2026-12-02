package com.example.player

import com.example.config.AppConstants
import com.example.model.Channel
import com.example.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ResolvedFranceTntStream(
  val primaryUrl: String,
  val fallbackUrl: String,
  val discoveredBaseUrl: String = "",
)

/**
 * Dynamic HLS stream resolver & background updater for free-to-air French TNT & public channels
 * whose international/public streams are accessible without geo-blocking or resolve dynamically via
 * official broadcaster players, Dailymotion live embeds, and iptv-org's `fr.m3u`.
 */
object FranceTntStreamResolver {
  const val KEY_FRANCE24_FR = "fr_france24"
  const val KEY_ARTE_FR = "fr_arte"
  const val KEY_TV5_FBS = "fr_tv5monde_fbs"
  const val KEY_TV5_INFO = "fr_tv5monde_info"
  const val KEY_FRANCEINFO = "fr_franceinfo"
  const val KEY_BFMTV = "fr_bfmtv"
  const val KEY_CNEWS = "fr_cnews"
  const val KEY_LCP = "fr_lcp"
  const val KEY_PUBLIC_SENAT = "fr_publicsenat"
  const val KEY_EURONEWS_FR = "fr_euronews"

  const val CANONICAL_FRANCE24_FR_PRIMARY =
    "https://live.france24.com/hls/live/2037179/F24_FR_HI_HLS/master.m3u8"
  const val CANONICAL_FRANCE24_FR_BACKUP =
    "https://cdn.france24.com/hls/live/2037179/F24_FR_HI_HLS/master.m3u8"

  const val CANONICAL_ARTE_FR_PRIMARY =
    "https://artesimulcast.akamaized.net/hls/live/2031003/artelive_fr/index.m3u8"
  const val CANONICAL_ARTE_FR_BACKUP =
    "https://artelive-fr.akamaized.net/hls/live/2031003/artelive_fr/index.m3u8"

  const val CANONICAL_TV5_FBS_PRIMARY =
    "https://n-5-2.eu.cdn-redge.media/livehls/oeu/mt/live/tv5_monde_fbs/live.livx/playlist.m3u8"
  const val CANONICAL_TV5_FBS_BACKUP =
    "https://ott.tv5monde.com/Content/HLS/Live/channel(europe)/variant.m3u8"

  const val CANONICAL_TV5_INFO_PRIMARY =
    "https://ott.tv5monde.com/Content/HLS/Live/channel(info)/variant.m3u8"
  const val CANONICAL_TV5_INFO_BACKUP =
    "https://ott.tv5monde.com/Content/HLS/Live/channel(europe)/variant.m3u8"

  const val CANONICAL_BFMTV_PRIMARY =
    "https://ncdn-live-bfm.pfd.sfr.net/shls/LIVE\$BFM_TV/index.m3u8"
  const val CANONICAL_FRANCEINFO_PRIMARY =
    "https://www.dailymotion.com/embed/video/x4rdeu6"
  const val CANONICAL_CNEWS_PRIMARY =
    "https://www.cnews.fr/le-direct"
  const val CANONICAL_LCP_PRIMARY =
    "https://lcp.fr/"
  const val CANONICAL_PUBLIC_SENAT_PRIMARY =
    "https://www.publicsenat.fr/direct"
  const val CANONICAL_EURONEWS_FR_PRIMARY =
    "https://fr.euronews.com/live"

  const val IPTV_ORG_FR_M3U_URL = "https://iptv-org.github.io/iptv/countries/fr.m3u"
  private const val RESOLVED_CACHE_TTL_MS = 10L * 60L * 1000L
  private const val M3U_CACHE_TTL_MS = 15L * 60L * 1000L

  private data class ChannelSpec(
    val key: String,
    val pageUrls: List<String>,
    val dailymotionIds: List<String>,
    val staticCandidates: List<String>,
    val referer: String,
    val isFastStaticCdn: Boolean,
  )

  private val SPECS: Map<String, ChannelSpec> =
    listOf(
      ChannelSpec(
        key = KEY_FRANCE24_FR,
        pageUrls = listOf("https://www.france24.com/fr/direct"),
        dailymotionIds = emptyList(),
        staticCandidates = listOf(
          CANONICAL_FRANCE24_FR_PRIMARY,
          CANONICAL_FRANCE24_FR_BACKUP,
          "https://live.france24.com/hls/live/2037179/F24_FR_LO_HLS/master.m3u8",
        ),
        referer = "https://www.france24.com/",
        isFastStaticCdn = true,
      ),
      ChannelSpec(
        key = KEY_ARTE_FR,
        pageUrls = listOf("https://www.arte.tv/fr/direct/"),
        dailymotionIds = emptyList(),
        staticCandidates = listOf(
          CANONICAL_ARTE_FR_PRIMARY,
          CANONICAL_ARTE_FR_BACKUP,
        ),
        referer = "https://www.arte.tv/",
        isFastStaticCdn = true,
      ),
      ChannelSpec(
        key = KEY_TV5_FBS,
        pageUrls = listOf("https://www.tv5monde.com/"),
        dailymotionIds = emptyList(),
        staticCandidates = listOf(
          CANONICAL_TV5_FBS_PRIMARY,
          CANONICAL_TV5_FBS_BACKUP,
        ),
        referer = "https://www.tv5monde.com/",
        isFastStaticCdn = true,
      ),
      ChannelSpec(
        key = KEY_TV5_INFO,
        pageUrls = listOf("https://www.tv5monde.com/"),
        dailymotionIds = emptyList(),
        staticCandidates = listOf(
          CANONICAL_TV5_INFO_PRIMARY,
          CANONICAL_TV5_INFO_BACKUP,
        ),
        referer = "https://www.tv5monde.com/",
        isFastStaticCdn = true,
      ),
      ChannelSpec(
        key = KEY_FRANCEINFO,
        pageUrls = listOf("https://www.francetvinfo.fr/en-direct/tv.html"),
        dailymotionIds = listOf("x4rdeu6"),
        staticCandidates = emptyList(),
        referer = "https://www.francetvinfo.fr/",
        isFastStaticCdn = false,
      ),
      ChannelSpec(
        key = KEY_BFMTV,
        pageUrls = listOf("https://www.bfmtv.com/mediaplayer/live-video/"),
        dailymotionIds = listOf("xgz4t1", "x843t8y"),
        staticCandidates = listOf(CANONICAL_BFMTV_PRIMARY),
        referer = "https://www.bfmtv.com/",
        isFastStaticCdn = false,
      ),
      ChannelSpec(
        key = KEY_CNEWS,
        pageUrls = listOf("https://www.cnews.fr/le-direct", "https://www.dailymotion.com/CNEWS"),
        dailymotionIds = listOf("x8c1h7s", "x3b68jn"),
        staticCandidates = emptyList(),
        referer = "https://www.cnews.fr/",
        isFastStaticCdn = false,
      ),
      ChannelSpec(
        key = KEY_LCP,
        pageUrls = listOf("https://lcp.fr/", "https://lcp.fr/direct"),
        dailymotionIds = listOf("x7b2p4f", "x8v4d9v"),
        staticCandidates = emptyList(),
        referer = "https://lcp.fr/",
        isFastStaticCdn = false,
      ),
      ChannelSpec(
        key = KEY_PUBLIC_SENAT,
        pageUrls = listOf("https://www.publicsenat.fr/direct", "https://www.publicsenat.fr/"),
        dailymotionIds = listOf("x82599a"),
        staticCandidates = emptyList(),
        referer = "https://www.publicsenat.fr/",
        isFastStaticCdn = false,
      ),
      ChannelSpec(
        key = KEY_EURONEWS_FR,
        pageUrls = listOf("https://fr.euronews.com/live"),
        dailymotionIds = emptyList(),
        staticCandidates = emptyList(),
        referer = "https://fr.euronews.com/",
        isFastStaticCdn = false,
      ),
    ).associateBy { it.key }

  private data class CachedEntry(
    val result: ResolvedFranceTntStream,
    val timestampMs: Long,
  )

  private val resolvedCache = ConcurrentHashMap<String, CachedEntry>()

  @Volatile private var cachedFrM3u: Map<String, List<String>> = emptyMap()
  @Volatile private var cachedFrM3uAtMs: Long = 0L

  private val RAW_IP_HOST_REGEX = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")
  private val M3U8_REGEX =
    Regex("""https?://[^\s"'<>\\]+\.m3u8(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
  private val PROTOCOL_REL_M3U8_REGEX =
    Regex("""//[^\s"'<>\\]+\.m3u8(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
  private val DAILYMOTION_ID_REGEX =
    Regex(
      """(?:dailymotion\.com/(?:embed/)?video/|dailymotion[_-]?id["'\s:=]+|dmPlayer[^"']{0,40}video["'\s:=]+)([a-z0-9]{5,12})""",
      RegexOption.IGNORE_CASE,
    )
  private val ATTR_REGEX = Regex("""([\w-]+)="([^"]*)"""")

  fun canonicalKeyFor(channel: Channel): String? {
    val id = channel.id.trim().lowercase(Locale.US)
    val epg = channel.epgId.trim().lowercase(Locale.US)
    val url = channel.streamUrl.trim().lowercase(Locale.US)
    val nameEn = channel.nameEn.trim().lowercase(Locale.US)

    if (id in SPECS) return id

    return when {
      epg.startsWith("france24.") && (id.contains("fr") || url.contains("f24_fr") || nameEn.contains("français")) ->
        KEY_FRANCE24_FR
      url.contains("f24_fr") -> KEY_FRANCE24_FR
      id.contains("arte") || epg.startsWith("arte.") || url.contains("artelive_fr") || nameEn == "arte" || nameEn.startsWith("arte ") ->
        KEY_ARTE_FR
      id.contains("tv5monde_info") || url.contains("channel(info)") -> KEY_TV5_INFO
      id.contains("tv5") || epg.contains("tv5monde") || url.contains("tv5_monde") || url.contains("tv5monde") || nameEn.contains("tv5monde") ->
        KEY_TV5_INFO.takeIf { nameEn.contains("info") } ?: KEY_TV5_FBS
      id.contains("franceinfo") || epg.contains("franceinfo") || url.contains("x4rdeu6") || nameEn.contains("franceinfo") ->
        KEY_FRANCEINFO
      id.contains("bfmtv") || epg.startsWith("bfmtv.") || url.contains("bfm_tv") || nameEn == "bfmtv" ->
        KEY_BFMTV
      id.contains("cnews") || epg.startsWith("cnews.") || url.contains("cnews") || nameEn == "cnews" ->
        KEY_CNEWS
      id.contains("lcp") || epg.startsWith("lcp.") || url.contains("lcp.fr") || nameEn.startsWith("lcp") ->
        KEY_LCP
      id.contains("publicsenat") || epg.contains("publicsenat") || url.contains("publicsenat") || nameEn.contains("public sénat") ->
        KEY_PUBLIC_SENAT
      id.contains("euronews") || epg.contains("euronews") || url.contains("euronews") || nameEn.contains("euronews") ->
        KEY_EURONEWS_FR
      else -> null
    }
  }

  fun needsDynamicResolution(channel: Channel): Boolean = canonicalKeyFor(channel) != null

  fun clearCacheFor(channel: Channel) {
    canonicalKeyFor(channel)?.let { resolvedCache.remove(it) }
  }

  private fun isRawIpUrl(url: String): Boolean {
    val host =
      runCatching { URI(url).host.orEmpty() }
        .getOrDefault("")
        .ifBlank { url.substringAfter("://", "").substringBefore("/").substringBefore(":") }
    return RAW_IP_HOST_REGEX.matches(host)
  }

  private fun isDirectHlsUrl(url: String): Boolean {
    val lower = url.lowercase(Locale.US)
    if (!lower.startsWith("https://") && !lower.startsWith("http://")) return false
    if (isRawIpUrl(lower)) return false
    if (lower.contains(".mp3") || lower.contains(".aac") || lower.contains("radiofrance")) return false
    return lower.contains(".m3u8")
  }

  private fun unescapeText(raw: String): String =
    raw
      .replace("\\/", "/")
      .replace("\\u002F", "/", ignoreCase = true)
      .replace("\\u0026", "&", ignoreCase = true)
      .replace("\\u003A", ":", ignoreCase = true)
      .replace("&amp;", "&", ignoreCase = true)

  private fun cleanUrl(raw: String): String = raw.trim().trimEnd(',', ';', '\'', '"', ')')

  data class PageHints(
    val directM3u8s: List<String>,
    val dailymotionIds: List<String>,
  )

  internal fun extractPageHints(html: String): PageHints {
    if (html.isBlank()) return PageHints(emptyList(), emptyList())
    val unescaped = unescapeText(html)
    val direct = LinkedHashSet<String>()
    M3U8_REGEX.findAll(unescaped).forEach { m ->
      val url = cleanUrl(m.value)
      if (isDirectHlsUrl(url)) direct.add(url)
    }
    PROTOCOL_REL_M3U8_REGEX.findAll(unescaped).forEach { m ->
      val url = cleanUrl("https:${m.value}")
      if (isDirectHlsUrl(url)) direct.add(url)
    }
    val dmIds =
      DAILYMOTION_ID_REGEX.findAll(unescaped)
        .map { it.groupValues[1].trim() }
        .filter { it.length in 5..12 && it.startsWith("x", ignoreCase = true) }
        .distinct()
        .take(3)
        .toList()
    return PageHints(directM3u8s = direct.toList(), dailymotionIds = dmIds)
  }

  internal fun parseFranceUpdatesFromM3u(m3uContent: String): Map<String, List<String>> {
    if (m3uContent.isBlank()) return emptyMap()
    val results = mutableMapOf<String, LinkedHashSet<String>>()
    var currentTvgId = ""
    var currentName = ""

    m3uContent.lineSequence().forEach { rawLine ->
      val line = rawLine.trim()
      if (line.isEmpty()) return@forEach
      when {
        line.startsWith("#EXTINF", ignoreCase = true) -> {
          currentTvgId = ""
          var tvgName = ""
          val headerPart = line.substringBeforeLast(",", line)
          val commaPart = line.substringAfterLast(",", "").trim()
          ATTR_REGEX.findAll(headerPart).forEach { match ->
            val key = match.groupValues[1].lowercase(Locale.US)
            val value = match.groupValues[2].trim()
            when (key) {
              "tvg-id" -> currentTvgId = value
              "tvg-name" -> tvgName = value
            }
          }
          currentName = commaPart.ifBlank { tvgName }
        }

        line.startsWith("https://", ignoreCase = true) || line.startsWith("http://", ignoreCase = true) -> {
          val streamUrl = line.substringBefore("|").trim()
          if (isDirectHlsUrl(streamUrl)) {
            val matchedKey = matchFranceM3uKey(currentTvgId, currentName, streamUrl)
            if (matchedKey != null) {
              results.getOrPut(matchedKey) { LinkedHashSet() }.add(streamUrl)
            }
          }
          currentTvgId = ""
          currentName = ""
        }
      }
    }
    return results.mapValues { (_, set) -> set.toList() }
  }

  private fun matchFranceM3uKey(tvgId: String, name: String, streamUrl: String): String? {
    val normId = tvgId.trim().lowercase(Locale.US)
    val normName =
      name.lowercase(Locale.US)
        .replace(Regex("""\([^)]*\)"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
    val normUrl = streamUrl.lowercase(Locale.US)

    return when {
      normId.startsWith("france24french") || normUrl.contains("f24_fr") || normName == "france 24 french" || normName == "france 24 français" ->
        KEY_FRANCE24_FR
      normId.startsWith("arte.fr") || normUrl.contains("artelive_fr") || normName == "arte" || normName == "arte français" ->
        KEY_ARTE_FR
      normId.startsWith("tv5mondeinfo") || normUrl.contains("channel(info)") || normName.contains("tv5monde info") ->
        KEY_TV5_INFO
      normId.startsWith("tv5mondefbs") || normId.startsWith("tv5mondeeurope") || normUrl.contains("tv5_monde") || normName.contains("tv5monde") ->
        KEY_TV5_FBS
      normId.startsWith("franceinfo") || normName == "franceinfo" || normName.startsWith("franceinfo:") || normName == "france info" ->
        KEY_FRANCEINFO
      normId.startsWith("bfmtv") || normUrl.contains("bfm_tv") || normName == "bfmtv" || normName == "bfm tv" ->
        KEY_BFMTV
      normId.startsWith("cnews") || normName == "cnews" || normName == "c news" ->
        KEY_CNEWS
      normId.startsWith("lcp.") || normName == "lcp" || normName.startsWith("lcp ") ->
        KEY_LCP
      normId.startsWith("publicsenat") || normName.contains("public sénat") || normName.contains("public senat") ->
        KEY_PUBLIC_SENAT
      (normId.startsWith("euronews") && normId.contains("fr")) || normUrl.contains("euronews-fr") || normName == "euronews french" || normName == "euronews français" ->
        KEY_EURONEWS_FR
      else -> null
    }
  }

  suspend fun resolveStream(
    channel: Channel,
    client: OkHttpClient,
    forceRefresh: Boolean = false,
  ): ResolvedFranceTntStream =
    withContext(Dispatchers.IO) {
      val key = canonicalKeyFor(channel)
      val configuredPrimary = channel.streamUrl.ifBlank { channel.backupStreamUrl }.trim()
      val configuredBackup = channel.backupStreamUrl.trim()

      if (key == null) {
        return@withContext ResolvedFranceTntStream(configuredPrimary, configuredBackup)
      }

      val spec = SPECS[key]
      if (!forceRefresh) {
        val cached = resolvedCache[key]
        if (cached != null && System.currentTimeMillis() - cached.timestampMs <= RESOLVED_CACHE_TTL_MS) {
          return@withContext cached.result
        }
        // Static CDN channels (France 24 FR, ARTE, TV5Monde) start immediately with zero pre-probe delay
        if (spec?.isFastStaticCdn == true && isDirectHlsUrl(configuredPrimary)) {
          val fast = ResolvedFranceTntStream(configuredPrimary, configuredBackup.ifBlank { spec.staticCandidates.getOrElse(1) { "" } })
          resolvedCache[key] = CachedEntry(fast, System.currentTimeMillis())
          return@withContext fast
        }
      } else {
        resolvedCache.remove(key)
      }

      val probeClient =
        client.newBuilder()
          .connectTimeout(4, TimeUnit.SECONDS)
          .readTimeout(5, TimeUnit.SECONDS)
          .build()

      val candidates = LinkedHashSet<String>()
      if (isDirectHlsUrl(configuredPrimary)) candidates.add(configuredPrimary)
      spec?.staticCandidates?.forEach { candidates.add(it) }

      val referer = spec?.referer ?: "https://www.france24.com/"
      if (candidates.isNotEmpty() && !forceRefresh) {
        val fastDirect = probeFastestParallel(candidates.toList(), probeClient, referer, timeoutMs = 2_200L)
        if (fastDirect != null) {
          val fallback = candidates.firstOrNull { it != fastDirect } ?: configuredBackup
          val res = ResolvedFranceTntStream(fastDirect, fallback, fastDirect)
          resolvedCache[key] = CachedEntry(res, System.currentTimeMillis())
          AppLogger.log("Resolved $key fast CDN -> $fastDirect")
          return@withContext res
        }
      }

      // Parallel resolution: Dailymotion metadata + official broadcaster page + iptv-org fr.m3u
      val dynamicCandidates = LinkedHashSet<String>()
      coroutineScope {
        val dmJob = async {
          val dmFound = mutableListOf<String>()
          spec?.dailymotionIds?.forEach { dmId ->
            resolveDailymotionHls(dmId, probeClient).forEach { dmFound.add(it) }
          }
          dmFound
        }
        val pageJob = async {
          val pageFound = mutableListOf<String>()
          for (pageUrl in spec?.pageUrls.orEmpty()) {
            val html = fetchTextUrl(pageUrl, probeClient, referer) ?: continue
            val hints = extractPageHints(html)
            pageFound.addAll(hints.directM3u8s)
            hints.dailymotionIds.forEach { dmId ->
              resolveDailymotionHls(dmId, probeClient).forEach { pageFound.add(it) }
            }
            if (pageFound.isNotEmpty()) break
          }
          pageFound
        }
        val m3uJob = async {
          withTimeoutOrNull(3_500L) {
            fetchFrM3uCached(probeClient, forceRefresh)[key].orEmpty()
          }.orEmpty()
        }

        withTimeoutOrNull(4_000L) {
          dmJob.await().forEach { dynamicCandidates.add(it) }
          pageJob.await().forEach { dynamicCandidates.add(it) }
          m3uJob.await().forEach { dynamicCandidates.add(it) }
        }
      }

      val allCandidates = (dynamicCandidates + candidates).distinct()
      val winner = probeFastestParallel(allCandidates, probeClient, referer, timeoutMs = 2_600L)
      if (winner != null) {
        val fallback =
          allCandidates.firstOrNull { !it.equals(winner, ignoreCase = true) && isDirectHlsUrl(it) }
            ?: configuredBackup
        val res = ResolvedFranceTntStream(winner, fallback, winner)
        resolvedCache[key] = CachedEntry(res, System.currentTimeMillis())
        AppLogger.log("Resolved $key official/TNT stream -> $winner")
        return@withContext res
      }

      val fallbackBest = allCandidates.firstOrNull { isDirectHlsUrl(it) } ?: configuredPrimary
      ResolvedFranceTntStream(fallbackBest, configuredBackup)
    }

  suspend fun fetchLatestFranceUpdatesFromSources(
    client: OkHttpClient,
    currentChannels: List<Channel>,
  ): Map<String, String> =
    withContext(Dispatchers.IO) {
      val probeClient =
        client.newBuilder()
          .connectTimeout(4, TimeUnit.SECONDS)
          .readTimeout(6, TimeUnit.SECONDS)
          .build()

      val frM3u = withTimeoutOrNull(5_000L) { fetchFrM3uCached(probeClient, forceRefresh = true) }.orEmpty()
      val targetChannels = currentChannels.mapNotNull { ch -> canonicalKeyFor(ch)?.let { it to ch } }.toMap()

      coroutineScope {
        targetChannels.entries.map { (key, ch) ->
          async {
            try {
              val spec = SPECS[key] ?: return@async null
              val candidates = LinkedHashSet<String>()
              if (spec.isFastStaticCdn && isDirectHlsUrl(ch.streamUrl)) {
                candidates.add(ch.streamUrl)
              }
              spec.staticCandidates.forEach { candidates.add(it) }
              frM3u[key]?.forEach { candidates.add(it) }
              if (candidates.isEmpty()) {
                spec.dailymotionIds.forEach { dmId ->
                  resolveDailymotionHls(dmId, probeClient).forEach { candidates.add(it) }
                }
              }
              val winner = probeFastestParallel(candidates.toList(), probeClient, spec.referer, timeoutMs = 2_500L)
              if (winner != null) {
                resolvedCache[key] =
                  CachedEntry(
                    ResolvedFranceTntStream(winner, ch.backupStreamUrl, winner),
                    System.currentTimeMillis(),
                  )
                key to winner
              } else {
                null
              }
            } catch (_: Throwable) {
              null
            }
          }
        }.awaitAll().filterNotNull().toMap()
      }
    }

  private suspend fun probeFastestParallel(
    candidates: List<String>,
    client: OkHttpClient,
    referer: String,
    timeoutMs: Long,
  ): String? {
    val clean = candidates.filter { isDirectHlsUrl(it) }.distinct()
    if (clean.isEmpty()) return null
    return withTimeoutOrNull(timeoutMs) {
      coroutineScope {
        clean.take(5).mapIndexed { index, url ->
          async {
            if (probeM3u8Quick(url, client, referer)) index to url else null
          }
        }.awaitAll().filterNotNull().minByOrNull { it.first }?.second
      }
    }
  }

  private fun probeM3u8Quick(url: String, client: OkHttpClient, referer: String): Boolean {
    return try {
      val req =
        Request.Builder()
          .url(url)
          .header("User-Agent", AppConstants.STREAM_USER_AGENT)
          .header("Referer", referer)
          .header("Accept", "application/vnd.apple.mpegurl, application/x-mpegurl, */*")
          .build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return false
        val body = resp.body?.string().orEmpty()
        body.contains("#EXTM3U", ignoreCase = true)
      }
    } catch (_: Throwable) {
      false
    }
  }

  private fun resolveDailymotionHls(dmId: String, client: OkHttpClient): List<String> {
    val metaJson =
      fetchTextUrl(
        url = "https://www.dailymotion.com/player/metadata/video/$dmId",
        client = client,
        referer = "https://www.dailymotion.com/",
      ) ?: return emptyList()
    return NewsStreamResolver.extractDailymotionHlsFromMetadataJson(metaJson)
  }

  private fun fetchFrM3uCached(
    client: OkHttpClient,
    forceRefresh: Boolean = false,
  ): Map<String, List<String>> {
    val now = System.currentTimeMillis()
    if (!forceRefresh && cachedFrM3u.isNotEmpty() && now - cachedFrM3uAtMs <= M3U_CACHE_TTL_MS) {
      return cachedFrM3u
    }
    val body = fetchTextUrl(IPTV_ORG_FR_M3U_URL, client, referer = "https://iptv-org.github.io/")
    if (body.isNullOrBlank()) return cachedFrM3u
    val parsed = parseFranceUpdatesFromM3u(body)
    if (parsed.isNotEmpty()) {
      cachedFrM3u = parsed
      cachedFrM3uAtMs = now
      AppLogger.log("France TNT fr.m3u synced keys=${parsed.keys}")
    }
    return cachedFrM3u
  }

  private fun fetchTextUrl(url: String, client: OkHttpClient, referer: String): String? {
    return try {
      val req =
        Request.Builder()
          .url(url)
          .header("User-Agent", AppConstants.STREAM_USER_AGENT)
          .header("Referer", referer)
          .header("Accept", "text/html,application/xhtml+xml,application/json,*/*")
          .build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return null
        resp.body?.string()
      }
    } catch (_: Throwable) {
      null
    }
  }
}
