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
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ResolvedMoroccanPartnerStream(
  val primaryUrl: String,
  val fallbackUrl: String,
  val discoveredBaseUrl: String = "",
)

/**
 * Dynamic HLS stream resolver & official-source auto-updater for free Moroccan national channels
 * outside SNRT:
 * - 2M Maroc (`2m.ma` official live portal, `my2m` API/player hints, Globecast/Akamai & ma.m3u)
 * - Medi1 TV (`medi1tv.com` official live portal, EasyBroadcast `83_medi1tv*` token signing, and origin HLS)
 */
object MoroccanPartnerResolver {
  const val KEY_2M = "ma_2m"
  const val KEY_MEDI1TV = "ma_medi1tv"

  const val REFERER_2M = "https://www.2m.ma/"
  const val ORIGIN_2M = "https://www.2m.ma"
  const val REFERER_MEDI1TV = "https://www.medi1tv.com/"
  const val ORIGIN_MEDI1TV = "https://www.medi1tv.com"

  const val CANONICAL_2M_PRIMARY =
    "https://cdnamd-hls-globecast.akamaized.net/live/ramdisk/2m_monde/hls_video_ts/2m_monde.m3u8"
  const val CANONICAL_2M_BACKUP =
    "https://cdn-globecast.akamaized.net/live/eds/2m_monde/hls_video_ts_tuhawxpiemz257adfc/2m_monde.m3u8"

  const val CANONICAL_MEDI1TV_PRIMARY =
    "https://cdn.live.easybroadcast.io/abr_corp/83_medi1tv-arabic_g90v4ec/playlist_dvr.m3u8"
  const val CANONICAL_MEDI1TV_BACKUP =
    "https://streaming1.medi1tv.com/live/smil:medi1ar.smil/playlist.m3u8"

  private val TWO_M_PAGE_URLS =
    listOf(
      "https://www.2m.ma/ar/live",
      "https://www.2m.ma/fr/live",
      "https://www.2m.ma/",
      "https://my2m.ma/",
    )

  private val MEDI1_PAGE_URLS =
    listOf(
      "https://www.medi1tv.com/ar/live",
      "https://www.medi1tv.com/fr/live",
      "https://www.medi1tv.com/ar/%D8%A7%D9%84%D8%A8%D8%AB-%D8%A7%D9%84%D9%85%D8%A8%D8%A7%D8%B4%D8%B1",
      "https://www.medi1tv.com/",
    )

  private val TWO_M_FALLBACK_CANDIDATES =
    listOf(
      CANONICAL_2M_PRIMARY,
      CANONICAL_2M_BACKUP,
      "http://livecdnh2.tvanywhere.ae/hls/2m_maroc/04.m3u8",
    )

  private val MEDI1_FALLBACK_CANDIDATES =
    listOf(
      CANONICAL_MEDI1TV_PRIMARY,
      "https://cdn.live.easybroadcast.io/abr_corp/83_medi1tv-arabic_g90v4ec/playlist.m3u8",
      "https://cdn.live.easybroadcast.io/ts_corp/83_medi1tv-arabic_g90v4ec/playlist_dvr.m3u8",
      CANONICAL_MEDI1TV_BACKUP,
      "https://streaming.medi1tv.com/live/Medi1tvArabia.sdp/playlist.m3u8",
      "https://cdn.live.easybroadcast.io/abr_corp/83_medi1tv-maghreb_jnbspmg/playlist_dvr.m3u8",
      "https://streaming2.medi1tv.com/live/smil:medi1fr.smil/playlist.m3u8",
    )

  private const val IPTV_ORG_MA_M3U_URL = SnrtStreamResolver.IPTV_ORG_MA_M3U_URL
  private const val M3U_CACHE_TTL_MS = 10L * 60L * 1000L

  private val M3U8_REGEX =
    Regex("""https?://[^\s"'<>\\]+\.m3u8(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
  private val PROTOCOL_REL_M3U8_REGEX =
    Regex("""//[^\s"'<>\\]+\.m3u8(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
  private val BASE64_M3U8_TOKEN_REGEX =
    Regex("""\b(aHR0c[A-Za-z0-9+/=_-]{16,})\b""")
  private val EASYBROADCAST_ID_REGEX =
    Regex("""\b(\d+_[a-z0-9-]{3,}_[a-z0-9]{4,})\b""", RegexOption.IGNORE_CASE)
  private val PLAYER_IFRAME_REGEX =
    Regex(
      """(?:https?:)?//(?:[a-z0-9.-]*(?:easybroadcast\.io|dailymotion\.com|2m\.ma|my2m\.ma|soread\.ma|medi1tv\.com))[^\s"'<>\\]+""",
      RegexOption.IGNORE_CASE,
    )
  private val DAILYMOTION_ID_REGEX =
    Regex(
      """(?:dailymotion\.com/(?:embed/)?video/|dailymotion[_-]?id["'\s:=]+)([a-z0-9]{5,12})""",
      RegexOption.IGNORE_CASE,
    )
  private val TWO_M_API_REGEX =
    Regex(
      """https?://(?:[a-z0-9.-]*\.)?(?:2m\.ma|my2m\.ma|soread\.ma)/[^\s"'<>\\]*(?:live|stream|channel|tv|json)[^\s"'<>\\]*""",
      RegexOption.IGNORE_CASE,
    )
  private val ATTR_REGEX = Regex("""([\w-]+)="([^"]*)"""")

  @Volatile private var cachedMaM3u: Map<String, List<String>> = emptyMap()
  @Volatile private var cachedMaM3uAtMs: Long = 0L

  fun canonicalKeyFor(channel: Channel): String? {
    val id = channel.id.trim().lowercase(Locale.US)
    val epg = channel.epgId.trim().lowercase(Locale.US)
    val url = channel.streamUrl.trim().lowercase(Locale.US)
    val backup = channel.backupStreamUrl.trim().lowercase(Locale.US)
    val nameEn = channel.nameEn.trim().lowercase(Locale.US)
    val nameAr = channel.nameAr.trim()

    if (
      id == KEY_2M ||
      id.startsWith("2m") ||
      id.contains("_2m") ||
      epg.startsWith("2m.") ||
      epg.startsWith("2mmonde") ||
      epg.startsWith("2mmaroc") ||
      url.contains("2m_monde") ||
      url.contains("2m_maroc") ||
      url.contains("2m.ma") ||
      backup.contains("2m_monde") ||
      nameEn == "2m" ||
      nameEn.startsWith("2m ") ||
      nameAr.contains("دوزيم") ||
      nameAr.contains("2M")
    ) {
      return KEY_2M
    }

    if (
      id == KEY_MEDI1TV ||
      id.contains("medi1") ||
      epg.contains("medi1") ||
      url.contains("medi1tv") ||
      url.contains("83_medi1") ||
      backup.contains("medi1tv") ||
      nameEn.contains("medi1") ||
      nameEn.contains("medi 1") ||
      nameAr.contains("ميدي 1") ||
      nameAr.contains("ميدي1")
    ) {
      return KEY_MEDI1TV
    }

    return null
  }

  fun needsDynamicResolution(channel: Channel): Boolean = canonicalKeyFor(channel) != null

  private fun unescapeText(raw: String): String =
    raw
      .replace("\\/", "/")
      .replace("\\u002F", "/", ignoreCase = true)
      .replace("\\u0026", "&", ignoreCase = true)
      .replace("\\u003A", ":", ignoreCase = true)
      .replace("&amp;", "&", ignoreCase = true)

  private fun cleanUrl(raw: String): String = raw.trim().trimEnd(',', ';', '\'', '"', ')')

  private fun isPlayableVideoHls(url: String): Boolean {
    val lower = url.lowercase(Locale.US)
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
    if (lower.contains("radio") || lower.contains(".mp3") || lower.contains(".aac")) return false
    return lower.contains(".m3u8")
  }

  data class PageHints(
    val directM3u8s: List<String>,
    val iframeUrls: List<String>,
    val dailymotionIds: List<String>,
    val apiUrls: List<String> = emptyList(),
  )

  internal fun extract2mPageHints(html: String): PageHints {
    if (html.isBlank()) return PageHints(emptyList(), emptyList(), emptyList(), emptyList())
    val unescaped = unescapeText(html)
    val direct = LinkedHashSet<String>()

    M3U8_REGEX.findAll(unescaped).forEach { m ->
      val url = cleanUrl(m.value)
      if (isPlayableVideoHls(url)) direct.add(url)
    }
    PROTOCOL_REL_M3U8_REGEX.findAll(unescaped).forEach { m ->
      val url = cleanUrl("https:${m.value}")
      if (isPlayableVideoHls(url)) direct.add(url)
    }
    BASE64_M3U8_TOKEN_REGEX.findAll(unescaped).forEach { m ->
      runCatching {
        val decoded =
          String(
            Base64.getDecoder().decode(m.groupValues[1].replace('-', '+').replace('_', '/')),
            Charsets.UTF_8,
          )
        if (decoded.startsWith("http") && decoded.contains(".m3u8", ignoreCase = true)) {
          val url = cleanUrl(decoded)
          if (isPlayableVideoHls(url)) direct.add(url)
        }
      }
    }

    val sortedDirect =
      direct.sortedBy { url ->
        val l = url.lowercase(Locale.US)
        when {
          l.contains("2m_monde") || l.contains("2m_maroc") -> 0
          l.contains("globecast") || l.contains("soread") || l.contains("2m") -> 1
          else -> 2
        }
      }

    val iframes =
      PLAYER_IFRAME_REGEX.findAll(unescaped)
        .map { cleanUrl(if (it.value.startsWith("//")) "https:${it.value}" else it.value) }
        .filter { u ->
          val l = u.lowercase(Locale.US)
          !l.endsWith(".m3u8") &&
            !l.endsWith(".js") &&
            !l.endsWith(".css") &&
            !l.endsWith(".png") &&
            !l.endsWith(".jpg") &&
            !l.endsWith(".svg") &&
            !l.contains("token.easybroadcast.io")
        }
        .distinct()
        .take(3)
        .toList()

    val dmIds =
      DAILYMOTION_ID_REGEX.findAll(unescaped)
        .map { it.groupValues[1].trim() }
        .filter { it.length >= 5 }
        .distinct()
        .take(3)
        .toList()

    val apis =
      TWO_M_API_REGEX.findAll(unescaped)
        .map { cleanUrl(it.value) }
        .filter { !it.endsWith(".m3u8", ignoreCase = true) && !it.endsWith(".png", ignoreCase = true) }
        .distinct()
        .take(3)
        .toList()

    return PageHints(
      directM3u8s = sortedDirect,
      iframeUrls = iframes,
      dailymotionIds = dmIds,
      apiUrls = apis,
    )
  }

  internal fun extractMedi1PageHints(html: String): PageHints {
    if (html.isBlank()) return PageHints(emptyList(), emptyList(), emptyList(), emptyList())
    val unescaped = unescapeText(html)
    val direct = LinkedHashSet<String>()

    M3U8_REGEX.findAll(unescaped).forEach { m ->
      val url = cleanUrl(m.value)
      if (isPlayableVideoHls(url)) direct.add(url)
    }
    PROTOCOL_REL_M3U8_REGEX.findAll(unescaped).forEach { m ->
      val url = cleanUrl("https:${m.value}")
      if (isPlayableVideoHls(url)) direct.add(url)
    }
    BASE64_M3U8_TOKEN_REGEX.findAll(unescaped).forEach { m ->
      runCatching {
        val decoded =
          String(
            Base64.getDecoder().decode(m.groupValues[1].replace('-', '+').replace('_', '/')),
            Charsets.UTF_8,
          )
        if (decoded.startsWith("http") && decoded.contains(".m3u8", ignoreCase = true)) {
          val url = cleanUrl(decoded)
          if (isPlayableVideoHls(url)) direct.add(url)
        }
      }
    }

    EASYBROADCAST_ID_REGEX.findAll(unescaped).forEach { m ->
      val streamId = m.groupValues[1].trim()
      if (streamId.contains("medi1", ignoreCase = true) && !streamId.contains("radio", ignoreCase = true)) {
        SnrtStreamResolver.buildArryadiaStyleUrls(streamId).forEach { direct.add(it) }
      }
    }

    val sortedDirect =
      direct.sortedBy { url ->
        val l = url.lowercase(Locale.US)
        when {
          l.contains("medi1tv-arabic") || l.contains("medi1ar") || l.contains("arabia") -> 0
          l.contains("easybroadcast.io") -> 1
          l.contains("medi1tv") -> 2
          else -> 3
        }
      }

    val iframes =
      PLAYER_IFRAME_REGEX.findAll(unescaped)
        .map { cleanUrl(if (it.value.startsWith("//")) "https:${it.value}" else it.value) }
        .filter { u ->
          val l = u.lowercase(Locale.US)
          !l.endsWith(".m3u8") &&
            !l.endsWith(".js") &&
            !l.endsWith(".css") &&
            !l.endsWith(".png") &&
            !l.contains("token.easybroadcast.io")
        }
        .distinct()
        .take(3)
        .toList()

    val dmIds =
      DAILYMOTION_ID_REGEX.findAll(unescaped)
        .map { it.groupValues[1].trim() }
        .filter { it.length >= 5 }
        .distinct()
        .take(2)
        .toList()

    return PageHints(
      directM3u8s = sortedDirect,
      iframeUrls = iframes,
      dailymotionIds = dmIds,
    )
  }

  internal fun parsePartnerUpdatesFromM3u(m3uContent: String): Map<String, List<String>> {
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

        line.startsWith("http://", ignoreCase = true) || line.startsWith("https://", ignoreCase = true) -> {
          val streamUrl = line.substringBefore("|").trim()
          if (isPlayableVideoHls(streamUrl)) {
            val matchedKey = matchPartnerM3uKey(currentTvgId, currentName, streamUrl)
            if (matchedKey != null) {
              val bucket = results.getOrPut(matchedKey) { LinkedHashSet() }
              bucket.add(streamUrl)
              if (matchedKey == KEY_MEDI1TV && streamUrl.contains("easybroadcast.io", ignoreCase = true)) {
                val streamId = SnrtTokenStore.extractStreamKey(streamUrl)
                if (streamId.matches(Regex("""^\d+_[a-z0-9-]+_[a-z0-9-]+$""", RegexOption.IGNORE_CASE))) {
                  bucket.addAll(SnrtStreamResolver.buildArryadiaStyleUrls(streamId))
                }
              }
            }
          }
          currentTvgId = ""
          currentName = ""
        }
      }
    }
    return results.mapValues { (_, set) -> set.toList() }
  }

  private fun matchPartnerM3uKey(tvgId: String, name: String, streamUrl: String): String? {
    val normId = tvgId.trim().lowercase(Locale.US)
    val normName =
      name.lowercase(Locale.US)
        .replace(Regex("""\([^)]*\)"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
    val normUrl = streamUrl.lowercase(Locale.US)

    if (
      normId.startsWith("2m.") ||
      normId.startsWith("2mmonde") ||
      normId.startsWith("2mmaroc") ||
      normUrl.contains("2m_monde") ||
      normUrl.contains("2m_maroc") ||
      normName == "2m" ||
      normName.startsWith("2m ") ||
      normName.contains("دوزيم")
    ) {
      return KEY_2M
    }

    if (
      normId.contains("medi1") ||
      normUrl.contains("medi1tv") ||
      normUrl.contains("83_medi1") ||
      normName.contains("medi1") ||
      normName.contains("medi 1") ||
      normName.contains("ميدي 1")
    ) {
      return KEY_MEDI1TV
    }
    return null
  }

  suspend fun resolveStream(
    channel: Channel,
    client: OkHttpClient,
    forceRefresh: Boolean = false,
  ): ResolvedMoroccanPartnerStream =
    withContext(Dispatchers.IO) {
      val key = canonicalKeyFor(channel)
      val configuredPrimary = channel.streamUrl.ifBlank { channel.backupStreamUrl }.trim()
      val configuredBackup = channel.backupStreamUrl.trim()

      if (key == null) {
        return@withContext ResolvedMoroccanPartnerStream(
          primaryUrl = configuredPrimary,
          fallbackUrl = configuredBackup,
        )
      }

      if (forceRefresh && key == KEY_MEDI1TV) {
        SnrtTokenStore.clearFor(configuredPrimary)
        SnrtTokenStore.clearFor(CANONICAL_MEDI1TV_PRIMARY)
      }

      val probeClient =
        client.newBuilder()
          .connectTimeout(5, TimeUnit.SECONDS)
          .readTimeout(7, TimeUnit.SECONDS)
          .build()

      val candidates = LinkedHashSet<String>()
      when (key) {
        KEY_2M -> {
          withTimeoutOrNull(4_500L) { gather2mCandidates(probeClient) }
            ?.forEach { candidates.add(it) }
          if (configuredPrimary.isNotBlank()) candidates.add(configuredPrimary)
          TWO_M_FALLBACK_CANDIDATES.forEach { candidates.add(it) }
          if (configuredBackup.isNotBlank()) candidates.add(configuredBackup)
        }

        KEY_MEDI1TV -> {
          withTimeoutOrNull(4_500L) { gatherMedi1Candidates(probeClient) }
            ?.forEach { candidates.add(it) }
          if (configuredPrimary.isNotBlank()) candidates.add(configuredPrimary)
          MEDI1_FALLBACK_CANDIDATES.forEach { candidates.add(it) }
          if (configuredBackup.isNotBlank()) candidates.add(configuredBackup)
        }
      }

      val (referer, origin) = refererOriginFor(key)
      val verified = probeCandidateList(candidates.toList(), probeClient, referer, origin, forceRefresh)
      if (verified != null) {
        val fallback =
          candidates.firstOrNull { !it.substringBefore("?").equals(verified.cleanBaseUrl, ignoreCase = true) }
            ?: configuredBackup
        AppLogger.log("Resolved $key official stream -> ${verified.cleanBaseUrl}")
        return@withContext ResolvedMoroccanPartnerStream(
          primaryUrl = verified.signedUrl,
          fallbackUrl = fallback,
          discoveredBaseUrl = verified.cleanBaseUrl,
        )
      }

      // Secondary fallback from iptv-org Morocco playlist
      val maCandidates =
        withTimeoutOrNull(4_500L) {
          fetchMaM3uUpdatesCached(probeClient)[key].orEmpty()
        }.orEmpty()
      if (maCandidates.isNotEmpty()) {
        val verifiedMa = probeCandidateList(maCandidates, probeClient, referer, origin, forceRefresh = true)
        if (verifiedMa != null) {
          val fallback =
            candidates.firstOrNull { !it.substringBefore("?").equals(verifiedMa.cleanBaseUrl, ignoreCase = true) }
              ?: configuredBackup
          AppLogger.log("Resolved $key from ma.m3u -> ${verifiedMa.cleanBaseUrl}")
          return@withContext ResolvedMoroccanPartnerStream(
            primaryUrl = verifiedMa.signedUrl,
            fallbackUrl = fallback,
            discoveredBaseUrl = verifiedMa.cleanBaseUrl,
          )
        }
      }

      val bestDirect = candidates.firstOrNull().orEmpty().ifBlank { configuredPrimary }
      val signedFallback =
        if (bestDirect.contains("easybroadcast.io", ignoreCase = true) && !bestDirect.contains("token=", ignoreCase = true)) {
          SnrtStreamResolver.signEasyBroadcastUrl(
            streamUrl = bestDirect,
            client = probeClient,
            forceFreshToken = forceRefresh,
            referer = referer,
            origin = origin,
          )
        } else {
          bestDirect
        }
      ResolvedMoroccanPartnerStream(
        primaryUrl = signedFallback,
        fallbackUrl = configuredBackup,
      )
    }

  suspend fun fetchLatestPartnerUpdatesFromSources(
    client: OkHttpClient,
    currentChannels: List<Channel>,
  ): Map<String, String> =
    withContext(Dispatchers.IO) {
      val probeClient =
        client.newBuilder()
          .connectTimeout(5, TimeUnit.SECONDS)
          .readTimeout(7, TimeUnit.SECONDS)
          .build()

      val targets = listOf(KEY_2M, KEY_MEDI1TV)
      val byKey =
        currentChannels
          .mapNotNull { ch -> canonicalKeyFor(ch)?.let { it to ch } }
          .toMap()

      val maM3uMap =
        withTimeoutOrNull(5_000L) {
          fetchMaM3uUpdatesCached(probeClient, forceRefresh = true)
        }.orEmpty()

      coroutineScope {
        targets.map { key ->
          async {
            try {
              val candidates = LinkedHashSet<String>()
              when (key) {
                KEY_2M -> {
                  withTimeoutOrNull(4_000L) { gather2mCandidates(probeClient) }
                    ?.forEach { candidates.add(it) }
                  byKey[key]?.streamUrl?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }
                  TWO_M_FALLBACK_CANDIDATES.forEach { candidates.add(it) }
                }

                KEY_MEDI1TV -> {
                  withTimeoutOrNull(4_000L) { gatherMedi1Candidates(probeClient) }
                    ?.forEach { candidates.add(it) }
                  byKey[key]?.streamUrl?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }
                  MEDI1_FALLBACK_CANDIDATES.forEach { candidates.add(it) }
                }
              }

              maM3uMap[key]?.forEach { candidates.add(it) }
              byKey[key]?.backupStreamUrl?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }

              val (referer, origin) = refererOriginFor(key)
              val verified = probeCandidateList(candidates.toList(), probeClient, referer, origin, forceRefresh = false)
              if (verified != null) {
                AppLogger.log("Moroccan partner sync verified $key -> ${verified.cleanBaseUrl}")
                key to verified.cleanBaseUrl
              } else {
                null
              }
            } catch (t: Throwable) {
              AppLogger.log("Moroccan partner sync skipped $key: ${t.message}")
              null
            }
          }
        }.awaitAll().filterNotNull().toMap()
      }
    }

  private fun refererOriginFor(key: String): Pair<String, String> =
    when (key) {
      KEY_MEDI1TV -> REFERER_MEDI1TV to ORIGIN_MEDI1TV
      else -> REFERER_2M to ORIGIN_2M
    }

  private fun gather2mCandidates(client: OkHttpClient): List<String> {
    val found = LinkedHashSet<String>()
    for (pageUrl in TWO_M_PAGE_URLS) {
      val html = fetchTextUrl(pageUrl, client, referer = REFERER_2M) ?: continue
      val hints = extract2mPageHints(html)
      found.addAll(hints.directM3u8s)

      for (iframeUrl in hints.iframeUrls) {
        val iframeHtml = fetchTextUrl(iframeUrl, client, referer = pageUrl) ?: continue
        val iframeHints = extract2mPageHints(iframeHtml)
        found.addAll(iframeHints.directM3u8s)
        iframeHints.dailymotionIds.forEach { dmId ->
          resolveDailymotionHls(dmId, client).forEach { found.add(it) }
        }
      }

      hints.dailymotionIds.forEach { dmId ->
        resolveDailymotionHls(dmId, client).forEach { found.add(it) }
      }

      if (found.isEmpty()) {
        for (apiUrl in hints.apiUrls) {
          val apiBody = fetchTextUrl(apiUrl, client, referer = pageUrl) ?: continue
          val apiHints = extract2mPageHints(apiBody)
          found.addAll(apiHints.directM3u8s)
        }
      }

      if (found.isNotEmpty()) break
    }
    return found.toList()
  }

  private fun gatherMedi1Candidates(client: OkHttpClient): List<String> {
    val found = LinkedHashSet<String>()
    for (pageUrl in MEDI1_PAGE_URLS) {
      val html = fetchTextUrl(pageUrl, client, referer = REFERER_MEDI1TV) ?: continue
      val hints = extractMedi1PageHints(html)
      found.addAll(hints.directM3u8s)

      for (iframeUrl in hints.iframeUrls) {
        val iframeHtml = fetchTextUrl(iframeUrl, client, referer = pageUrl) ?: continue
        val iframeHints = extractMedi1PageHints(iframeHtml)
        found.addAll(iframeHints.directM3u8s)
        iframeHints.dailymotionIds.forEach { dmId ->
          resolveDailymotionHls(dmId, client).forEach { found.add(it) }
        }
      }

      if (found.isNotEmpty()) break
    }
    return found.toList()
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

  private fun fetchMaM3uUpdatesCached(
    client: OkHttpClient,
    forceRefresh: Boolean = false,
  ): Map<String, List<String>> {
    val now = System.currentTimeMillis()
    if (!forceRefresh && cachedMaM3u.isNotEmpty() && now - cachedMaM3uAtMs <= M3U_CACHE_TTL_MS) {
      return cachedMaM3u
    }
    val body = fetchTextUrl(IPTV_ORG_MA_M3U_URL, client, referer = "https://iptv-org.github.io/")
    if (body.isNullOrBlank()) return cachedMaM3u
    val parsed = parsePartnerUpdatesFromM3u(body)
    if (parsed.isNotEmpty()) {
      cachedMaM3u = parsed
      cachedMaM3uAtMs = now
      AppLogger.log("Moroccan partner ma.m3u synced keys=${parsed.keys}")
    }
    return cachedMaM3u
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

  private data class VerifiedPartnerCandidate(
    val signedUrl: String,
    val cleanBaseUrl: String,
  )

  private fun probeCandidateList(
    candidates: List<String>,
    client: OkHttpClient,
    referer: String,
    origin: String,
    forceRefresh: Boolean,
  ): VerifiedPartnerCandidate? {
    val deduped =
      candidates
        .map { it.trim() }
        .filter { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
        .distinctBy { it.substringBefore("?").lowercase(Locale.US) }

    for (candidate in deduped) {
      val cleanBase = candidate.substringBefore("?")
      val isEasyBroadcast = candidate.contains("easybroadcast.io", ignoreCase = true)
      val signedUrl =
        if (isEasyBroadcast && !candidate.contains("token=", ignoreCase = true)) {
          SnrtStreamResolver.signEasyBroadcastUrl(
            streamUrl = candidate,
            client = client,
            forceFreshToken = forceRefresh,
            referer = referer,
            origin = origin,
          )
        } else {
          candidate
        }

      if (probeHlsManifest(signedUrl, client, referer, origin)) {
        return VerifiedPartnerCandidate(signedUrl = signedUrl, cleanBaseUrl = cleanBase)
      }

      if (isEasyBroadcast && !forceRefresh) {
        SnrtTokenStore.clearFor(candidate)
        val freshSigned =
          SnrtStreamResolver.signEasyBroadcastUrl(
            streamUrl = cleanBase,
            client = client,
            forceFreshToken = true,
            referer = referer,
            origin = origin,
          )
        if (freshSigned != signedUrl && probeHlsManifest(freshSigned, client, referer, origin)) {
          return VerifiedPartnerCandidate(signedUrl = freshSigned, cleanBaseUrl = cleanBase)
        }
      }
    }
    return null
  }

  private fun probeHlsManifest(
    manifestUrl: String,
    client: OkHttpClient,
    referer: String,
    origin: String,
  ): Boolean {
    return try {
      val req =
        Request.Builder()
          .url(manifestUrl)
          .header("User-Agent", AppConstants.STREAM_USER_AGENT)
          .header("Referer", referer)
          .header("Origin", origin)
          .header("Accept", "application/vnd.apple.mpegurl, application/x-mpegurl, */*")
          .build()

      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) {
          AppLogger.log("Moroccan partner probe HTTP ${resp.code} -> ${manifestUrl.substringBefore("?")}")
          return false
        }
        val body = resp.body?.string().orEmpty()
        if (!body.contains("#EXTM3U", ignoreCase = true)) return false

        val firstVariant = extractFirstVariantUri(body)
        if (!firstVariant.isNullOrBlank()) {
          val resolvedChild = resp.request.url.resolve(firstVariant)?.toString()
          if (!resolvedChild.isNullOrBlank()) {
            val childReq =
              Request.Builder()
                .url(resolvedChild)
                .header("User-Agent", AppConstants.STREAM_USER_AGENT)
                .header("Referer", referer)
                .header("Origin", origin)
                .build()
            client.newCall(childReq).execute().use { childResp ->
              if (!childResp.isSuccessful) return false
              return childResp.body?.string().orEmpty().contains("#EXTM3U", ignoreCase = true)
            }
          }
        }
        true
      }
    } catch (_: Throwable) {
      false
    }
  }

  private fun extractFirstVariantUri(masterPlaylist: String): String? {
    var expectUriNext = false
    for (raw in masterPlaylist.lines()) {
      val line = raw.trim()
      if (line.isEmpty()) continue
      if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
        expectUriNext = true
        continue
      }
      if (expectUriNext && !line.startsWith("#")) {
        return line
      }
    }
    return null
  }
}
