package com.example.data

import com.example.config.AppConstants
import com.example.model.CatchUpChannel
import com.example.model.CatchUpEpisode
import com.example.model.CatchUpShow
import com.example.model.ResolvedCatchUpVideo
import com.example.util.AppLogger
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

class CatchUpRepository(private val httpClient: OkHttpClient) {

  companion object {
    const val CHANNEL_ALJAZEERA = "aljazeera_ar"
    const val CHANNEL_2M = "ma_2m"

    private const val ALJAZEERA_BASE = "https://www.aljazeera.net"
    private const val ALJAZEERA_PROGRAMS_URL = "https://www.aljazeera.net/programs/"
    private const val ALJAZEERA_RSS_URL = "https://www.aljazeera.net/xml/rss/all.xml"
    private const val ALJAZEERA_YOUTUBE_RSS =
      "https://www.youtube.com/feeds/videos.xml?channel_id=UCfiwzLy-8yKzIbsmZTzxDgw"
    private const val ALJAZEERA_DEFAULT_BC_ACCOUNT = "665003303001"
    private const val ALJAZEERA_DEFAULT_BC_PLAYER = "default"

    private const val TWO_M_BASE = "https://www.2m.ma"
    private const val TWO_M_REPLAY_AR_URL = "https://www.2m.ma/ar/replay"
    private const val TWO_M_REPLAY_FR_URL = "https://www.2m.ma/fr/replay"
    private const val TWO_M_NEWS_AR_URL = "https://www.2m.ma/ar/news"
    private const val TWO_M_NEWS_FR_URL = "https://www.2m.ma/fr/news"
    private const val TWO_M_YOUTUBE_RSS =
      "https://www.youtube.com/feeds/videos.xml?channel_id=UChcl5f2N172p_wM2d_5v9gQ"

    private val M3U8_OR_MP4_REGEX =
      Regex("""https?://[^\s"'<>\\]+\.(?:m3u8|mp4)(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
    private val BRIGHTCOVE_ACCOUNT_REGEX =
      Regex("""data-account=["']([0-9]{6,16})["']|"accountId"\s*:\s*"?([0-9]{6,16})"?""", RegexOption.IGNORE_CASE)
    private val BRIGHTCOVE_VIDEO_REGEX =
      Regex("""data-video-id=["']([0-9]{6,20})["']|"videoId"\s*:\s*"([0-9]{6,20})"|"brightcoveVideoId"\s*:\s*"([0-9]{6,20})"""", RegexOption.IGNORE_CASE)
    private val BRIGHTCOVE_PLAYER_REGEX =
      Regex("""data-player=["']([A-Za-z0-9_-]{4,24})["']|"playerId"\s*:\s*"([A-Za-z0-9_-]{4,24})"""", RegexOption.IGNORE_CASE)
    private val DAILYMOTION_ID_REGEX =
      Regex("""(?:dailymotion\.com/(?:embed/)?video/|dailymotion[_-]?id["'\s:=]+)([a-z0-9]{5,12})""", RegexOption.IGNORE_CASE)

    val SUPPORTED_CHANNELS: List<CatchUpChannel> =
      listOf(
        CatchUpChannel(
          id = CHANNEL_ALJAZEERA,
          nameAr = "الجزيرة الإخبارية",
          nameEn = "Al Jazeera Arabic",
          nameFr = "Al Jazeera Arabe",
          logoUrl = "https://upload.wikimedia.org/wikipedia/ar/thumb/7/71/Aljazeera.svg/240px-Aljazeera.svg.png",
          baseUrl = ALJAZEERA_BASE,
          countryCode = "QA",
        ),
        CatchUpChannel(
          id = CHANNEL_2M,
          nameAr = "دوزيم 2M",
          nameEn = "2M Maroc",
          nameFr = "2M Maroc",
          logoUrl = "https://commons.wikimedia.org/wiki/Special:FilePath/2M_TV_logo.png?width=320",
          baseUrl = TWO_M_BASE,
          countryCode = "MA",
        ),
      )

    internal val BUILT_IN_ALJAZEERA_SHOWS: List<CatchUpShow> =
      listOf(
        CatchUpShow(
          id = "aj_news_bulletins",
          channelId = CHANNEL_ALJAZEERA,
          titleAr = "نشرات الأخبار والتغطيات",
          titleEn = "News Bulletins & Coverage",
          titleFr = "Journaux d'information",
          description = "أحدث نشرات الأخبار وتقارير المراسلين من قناة الجزيرة",
          showUrl = "https://www.aljazeera.net/videos/",
          isNewsBulletin = true,
          keywords = listOf("نشرة", "أخبار", "حصاد", "موجز", "الأخبار"),
        ),
        CatchUpShow(
          id = "aj_opposite_direction",
          channelId = CHANNEL_ALJAZEERA,
          titleAr = "الاتجاه المعاكس",
          titleEn = "The Opposite Direction",
          titleFr = "La Direction Opposée",
          description = "برنامج حواري أسبوعي يناقش أبرز القضايا السياسية الساخنة",
          showUrl = "https://www.aljazeera.net/programs/opposite-direction/",
          keywords = listOf("الاتجاه المعاكس", "opposite-direction"),
        ),
        CatchUpShow(
          id = "aj_behind_the_news",
          channelId = CHANNEL_ALJAZEERA,
          titleAr = "ما وراء الخبر",
          titleEn = "Behind The News",
          titleFr = "Au-delà de l'info",
          description = "قراءة تحليلية يومية في خلفيات الحدث السياسي الأبرز",
          showUrl = "https://www.aljazeera.net/programs/behindthenews/",
          keywords = listOf("ما وراء الخبر", "behindthenews"),
        ),
        CatchUpShow(
          id = "aj_fawq_sulta",
          channelId = CHANNEL_ALJAZEERA,
          titleAr = "فوق السلطة",
          titleEn = "Above Authority (Fawq Al-Sulta)",
          titleFr = "Fawq Al-Sulta",
          description = "برنامج ساخر أسبوعي يتناول القضايا العربية والدولية",
          showUrl = "https://www.aljazeera.net/programs/fawqalsulta/",
          keywords = listOf("فوق السلطة", "fawqalsulta"),
        ),
        CatchUpShow(
          id = "aj_without_borders",
          channelId = CHANNEL_ALJAZEERA,
          titleAr = "بلا حدود",
          titleEn = "Without Borders",
          titleFr = "Sans Frontières",
          description = "حوارات معمقة مع شخصيات سياسية وفكرية مؤثرة",
          showUrl = "https://www.aljazeera.net/programs/withoutborders/",
          keywords = listOf("بلا حدود", "withoutborders"),
        ),
        CatchUpShow(
          id = "aj_almutahari",
          channelId = CHANNEL_ALJAZEERA,
          titleAr = "المتحري",
          titleEn = "Al-Mutahari (The Investigator)",
          titleFr = "Al-Mutahari",
          description = "تحقيقات استقصائية وملفات سرية موثقة",
          showUrl = "https://www.aljazeera.net/programs/the-investigator/",
          keywords = listOf("المتحري", "investigator"),
        ),
        CatchUpShow(
          id = "aj_in_depth",
          channelId = CHANNEL_ALJAZEERA,
          titleAr = "في العمق / برنامج خاص",
          titleEn = "In Depth & Documentaries",
          titleFr = "Documentaires & Enquêtes",
          description = "تحقيقات وثائقية وبرامج خاصة من شبكة الجزيرة",
          showUrl = "https://www.aljazeera.net/programs/",
          keywords = listOf("وثائقي", "المسافة صفر", "ما خفي أعظم", "تحقيق"),
        ),
      )

    internal val BUILT_IN_2M_SHOWS: List<CatchUpShow> =
      listOf(
        CatchUpShow(
          id = "2m_news_ar_1245",
          channelId = CHANNEL_2M,
          titleAr = "الأخبار العربية (12h45)",
          titleEn = "Arabic News Bulletin (12:45 GMT)",
          titleFr = "JT Arabe (12h45)",
          description = "نشرة الظهيرة الإخبارية الرسمية على القناة الثانية بتوقيت المغرب",
          showUrl = TWO_M_NEWS_AR_URL,
          isNewsBulletin = true,
          keywords = listOf("الظهيرة", "الأخبار", "نشرة", "12h45", "أخبار"),
        ),
        CatchUpShow(
          id = "2m_info_soir_2000",
          channelId = CHANNEL_2M,
          titleAr = "Info Soir (20h00)",
          titleEn = "Info Soir French Bulletin (20:00)",
          titleFr = "Info Soir (20h00)",
          description = "Le journal télévisé du soir en français sur 2M Maroc",
          showUrl = TWO_M_NEWS_FR_URL,
          isNewsBulletin = true,
          keywords = listOf("info soir", "journal", "jt", "20h00"),
        ),
        CatchUpShow(
          id = "2m_al_massaiya_2045",
          channelId = CHANNEL_2M,
          titleAr = "المسائية (20h45)",
          titleEn = "Al Massaiya Evening News (20:45)",
          titleFr = "Al Massaiya (20h45)",
          description = "النشرة المسائية الرئيسية لأهم مستجدات المغرب والعالم",
          showUrl = TWO_M_REPLAY_AR_URL,
          isNewsBulletin = true,
          keywords = listOf("المسائية", "massaiya", "20h45", "نشرة"),
        ),
        CatchUpShow(
          id = "2m_rachid_show",
          channelId = CHANNEL_2M,
          titleAr = "رشيد شو",
          titleEn = "Rachid Show",
          titleFr = "Rachid Show",
          description = "برنامج حواري وترفيهي أسبوعي مع نجوم الفن والرياضة",
          showUrl = "https://www.2m.ma/ar/replay/rachid-show",
          keywords = listOf("رشيد شو", "rachid show"),
        ),
        CatchUpShow(
          id = "2m_sabahiyat",
          channelId = CHANNEL_2M,
          titleAr = "صباحيات 2M",
          titleEn = "Sabahiyat 2M",
          titleFr = "Sabahiyat 2M",
          description = "المجلة الصباحية اليومية للأسرة والطبخ والمجتمع",
          showUrl = "https://www.2m.ma/ar/replay/sabahiyat-2m",
          keywords = listOf("صباحيات", "sabahiyat"),
        ),
        CatchUpShow(
          id = "2m_mokhtafoun",
          channelId = CHANNEL_2M,
          titleAr = "مختفون",
          titleEn = "Mokhtafoun",
          titleFr = "Mokhtafoun",
          description = "البرنامج الاجتماعي الشهير للبحث عن المفقودين ولم شمل العائلات",
          showUrl = "https://www.2m.ma/ar/replay/mokhtafoun",
          keywords = listOf("مختفون", "mokhtafoun"),
        ),
        CatchUpShow(
          id = "2m_grand_angle",
          channelId = CHANNEL_2M,
          titleAr = "Grand Angle / مباشر معكم",
          titleEn = "Grand Angle & Moubachara Maakom",
          titleFr = "Grand Angle & Débats",
          description = "نقاشات وتحقيقات معمقة حول قضايا المجتمع والاقتصاد المغربي",
          showUrl = TWO_M_REPLAY_FR_URL,
          keywords = listOf("grand angle", "مباشر معكم", "moubachara", "économie", "أخبار"),
        ),
      )

    internal fun cleanHtmlText(raw: String): String =
      raw
        .replace(Regex("<[^>]+>"), " ")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    internal fun unescapeJsonStrings(raw: String): String =
      raw
        .replace("\\/", "/")
        .replace("\\u002F", "/", ignoreCase = true)
        .replace("\\u0026", "&", ignoreCase = true)
        .replace("\\u003A", ":", ignoreCase = true)
        .replace("&amp;", "&", ignoreCase = true)

    internal fun resolveAbsoluteUrl(href: String, baseUrl: String): String {
      val trimmed = href.trim()
      if (trimmed.isEmpty()) return ""
      if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
      ) {
        return trimmed
      }
      if (trimmed.startsWith("//")) return "https:$trimmed"
      val cleanBase = baseUrl.trimEnd('/')
      return if (trimmed.startsWith("/")) "$cleanBase$trimmed" else "$cleanBase/$trimmed"
    }

    internal fun formatPublishedDateLabel(raw: String): String {
      val clean = raw.trim()
      if (clean.isEmpty()) return ""
      val isoMatch =
        Regex("""(\d{4}-\d{2}-\d{2})(?:[T\s](\d{2}:\d{2}))?""").find(clean)
      if (isoMatch != null) {
        val date = isoMatch.groupValues[1]
        val time = isoMatch.groupValues[2]
        return if (time.isNotBlank()) "$date • $time" else date
      }
      val rfcPatterns =
        listOf(
          "EEE, dd MMM yyyy HH:mm:ss Z",
          "EEE, dd MMM yyyy HH:mm:ss z",
          "dd MMM yyyy HH:mm:ss Z",
        )
      for (pattern in rfcPatterns) {
        val parsed =
          runCatching {
            val sdf = SimpleDateFormat(pattern, Locale.US)
            sdf.parse(clean)
          }.getOrNull()
        if (parsed != null) {
          val out = SimpleDateFormat("yyyy-MM-dd • HH:mm", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT")
          }
          return out.format(parsed) + " GMT"
        }
      }
      return cleanHtmlText(clean).take(40)
    }

    internal fun parseAlJazeeraNextDataJson(
      html: String,
      show: CatchUpShow,
    ): List<CatchUpEpisode> {
      val nextMatch =
        Regex("""<script[^>]*id=["']__NEXT_DATA__["'][^>]*>([\s\S]*?)</script>""", RegexOption.IGNORE_CASE)
          .find(html)
          ?: return emptyList()
      val jsonBody = nextMatch.groupValues[1].trim()
      if (jsonBody.isEmpty()) return emptyList()

      val episodes = mutableListOf<CatchUpEpisode>()
      val seenUrls = HashSet<String>()

      val parsedViaOrgJson =
        runCatching {
          val root = JSONObject(jsonBody)
          fun walk(node: Any?) {
            when (node) {
              is JSONObject -> {
                val title =
                  node.optString("title", "").ifBlank { node.optString("headline", "") }.trim()
                val link =
                  node.optString("link", "").ifBlank { node.optString("url", "") }.trim()
                val date =
                  node.optString("date", "")
                    .ifBlank { node.optString("modified", "") }
                    .ifBlank { node.optString("publishedAt", "") }
                if (title.length >= 6 &&
                  (link.contains("/programs/", ignoreCase = true) ||
                    link.contains("/videos/", ignoreCase = true) ||
                    link.contains("/news/", ignoreCase = true) ||
                    node.has("video") ||
                    node.has("videoId"))
                ) {
                  val fullUrl = resolveAbsoluteUrl(link, ALJAZEERA_BASE)
                  val excerpt = cleanHtmlText(node.optString("excerpt", "").ifBlank { node.optString("description", "") })
                  val videoObj = node.optJSONObject("video")
                  val bcId =
                    videoObj?.optString("id", "").orEmpty()
                      .ifBlank { node.optString("videoId", "") }
                  val thumb =
                    node.optJSONObject("featuredImage")?.optString("sourceUrl", "").orEmpty()
                      .ifBlank { videoObj?.optString("poster", "").orEmpty() }
                  if (fullUrl.isNotBlank() && seenUrls.add(fullUrl)) {
                    episodes.add(
                      CatchUpEpisode(
                        id = "${show.id}_${episodes.size + 1}",
                        showId = show.id,
                        channelId = show.channelId,
                        title = cleanHtmlText(title),
                        dateLabel = formatPublishedDateLabel(date),
                        summary = excerpt.take(180),
                        thumbnailUrl = resolveAbsoluteUrl(thumb, ALJAZEERA_BASE),
                        episodeUrl = fullUrl,
                        brightcoveAccountId = if (bcId.isNotBlank()) ALJAZEERA_DEFAULT_BC_ACCOUNT else "",
                        brightcoveVideoId = bcId,
                      )
                    )
                  }
                }
                node.keys().forEach { k -> walk(node.opt(k)) }
              }
              is JSONArray -> {
                for (i in 0 until node.length()) walk(node.opt(i))
              }
            }
          }
          walk(root)
          episodes.toList()
        }

      if (parsedViaOrgJson.isSuccess && parsedViaOrgJson.getOrDefault(emptyList()).isNotEmpty()) {
        return parsedViaOrgJson.getOrThrow().take(24)
      }

      // JVM-safe lightweight fallback if org.json is stubbed in local plain unit tests
      val postRegex =
        Regex(
          """"title"\s*:\s*"([^"]{6,200})"[^\}]{0,400}?"(?:link|url)"\s*:\s*"(/(?:programs|videos|news)/[^"]+)"(?:[^\}]{0,400}?"(?:date|publishedAt)"\s*:\s*"([^"]+)")?""",
          RegexOption.IGNORE_CASE,
        )
      postRegex.findAll(unescapeJsonStrings(jsonBody)).forEach { match ->
        val title = cleanHtmlText(match.groupValues[1])
        val path = match.groupValues[2]
        val date = match.groupValues[3]
        val fullUrl = resolveAbsoluteUrl(path, ALJAZEERA_BASE)
        if (title.isNotBlank() && seenUrls.add(fullUrl)) {
          episodes.add(
            CatchUpEpisode(
              id = "${show.id}_${episodes.size + 1}",
              showId = show.id,
              channelId = show.channelId,
              title = title,
              dateLabel = formatPublishedDateLabel(date),
              episodeUrl = fullUrl,
            )
          )
        }
      }
      return episodes.take(24)
    }

    internal fun parseAlJazeeraShowsFromHtml(html: String): List<CatchUpShow> {
      if (html.isBlank()) return emptyList()
      val discovered = mutableListOf<CatchUpShow>()
      val seenUrls = HashSet<String>()
      val linkRegex =
        Regex(
          """(?is)<a\b[^>]*href=["']((?:https?://www\.aljazeera\.net)?/programs/[a-z0-9-]+/?)["'][^>]*>([\s\S]*?)</a>"""
        )
      linkRegex.findAll(html).forEach { match ->
        val url = resolveAbsoluteUrl(match.groupValues[1], ALJAZEERA_BASE)
        val slug = url.trimEnd('/').substringAfterLast('/').trim()
        val label = cleanHtmlText(match.groupValues[2])
        if (slug.length >= 3 && label.length in 3..70 && !label.startsWith("http") && seenUrls.add(url)) {
          discovered.add(
            CatchUpShow(
              id = "aj_$slug",
              channelId = CHANNEL_ALJAZEERA,
              titleAr = label,
              titleEn = label,
              titleFr = label,
              showUrl = url,
              keywords = listOf(label, slug),
            )
          )
        }
      }
      return discovered.take(20)
    }

    internal fun parseHtmlEpisodeCards(
      html: String,
      baseUrl: String,
      show: CatchUpShow,
      linkPathFilters: List<String>,
    ): List<CatchUpEpisode> {
      if (html.isBlank()) return emptyList()
      val results = mutableListOf<CatchUpEpisode>()
      val seen = HashSet<String>()

      val articleRegex = Regex("""(?is)<article\b[^>]*>([\s\S]{30,3500}?)</article>""")
      articleRegex.findAll(html).forEach { blockMatch ->
        val block = blockMatch.groupValues[1]
        val href =
          Regex("""(?is)<a\b[^>]*href=["']([^"']+)["']""").find(block)?.groupValues?.getOrNull(1)?.trim()
            ?: return@forEach
        if (linkPathFilters.isNotEmpty() && linkPathFilters.none { href.contains(it, ignoreCase = true) }) {
          return@forEach
        }
        val fullUrl = resolveAbsoluteUrl(href, baseUrl)
        if (!seen.add(fullUrl)) return@forEach
        val rawTitle =
          Regex("""(?is)<(?:h1|h2|h3|h4)[^>]*>([\s\S]*?)</(?:h1|h2|h3|h4)>""")
            .find(block)
            ?.groupValues
            ?.getOrNull(1)
            ?.let(::cleanHtmlText)
            .orEmpty()
            .ifBlank {
              Regex("""(?is)<a\b[^>]*>([\s\S]*?)</a>""")
                .find(block)
                ?.groupValues
                ?.getOrNull(1)
                ?.let(::cleanHtmlText)
                .orEmpty()
            }
        if (rawTitle.length < 5) return@forEach
        val dateRaw =
          Regex("""(?i)datetime=["']([^"']+)["']""").find(block)?.groupValues?.getOrNull(1).orEmpty()
            .ifBlank {
              Regex("""(?is)<span[^>]*class=["'][^"']*date[^"']*["'][^>]*>([\s\S]*?)</span>""")
                .find(block)?.groupValues?.getOrNull(1).orEmpty()
            }
            .ifBlank {
              Regex("""(?is)<time[^>]*>([\s\S]*?)</time>""")
                .find(block)?.groupValues?.getOrNull(1).orEmpty()
            }
        val imgRaw =
          Regex("""(?is)<img\b[^>]*src=["']([^"']+)["']""").find(block)?.groupValues?.getOrNull(1).orEmpty()
        val descRaw =
          Regex("""(?is)<p[^>]*>([\s\S]*?)</p>""").find(block)?.groupValues?.getOrNull(1)?.let(::cleanHtmlText).orEmpty()
        val dmId = DAILYMOTION_ID_REGEX.find(block)?.groupValues?.getOrNull(1).orEmpty()
        val directVid = M3U8_OR_MP4_REGEX.find(unescapeJsonStrings(block))?.value.orEmpty()

        results.add(
          CatchUpEpisode(
            id = "${show.id}_${results.size + 1}",
            showId = show.id,
            channelId = show.channelId,
            title = rawTitle,
            dateLabel = formatPublishedDateLabel(dateRaw),
            summary = descRaw.take(180),
            thumbnailUrl = resolveAbsoluteUrl(imgRaw, baseUrl),
            episodeUrl = fullUrl,
            directVideoUrl = directVid,
            dailymotionId = dmId,
          )
        )
      }

      if (results.isEmpty()) {
        val anchorRegex = Regex("""(?is)<a\b[^>]*href=["']([^"']+)["'][^>]*>([\s\S]{5,240}?)</a>""")
        anchorRegex.findAll(html).forEach { m ->
          val href = m.groupValues[1].trim()
          if (linkPathFilters.isNotEmpty() && linkPathFilters.none { href.contains(it, ignoreCase = true) }) {
            return@forEach
          }
          val fullUrl = resolveAbsoluteUrl(href, baseUrl)
          val title = cleanHtmlText(m.groupValues[2])
          if (title.length >= 8 && !title.startsWith("http") && seen.add(fullUrl)) {
            results.add(
              CatchUpEpisode(
                id = "${show.id}_${results.size + 1}",
                showId = show.id,
                channelId = show.channelId,
                title = title,
                dateLabel = "",
                episodeUrl = fullUrl,
              )
            )
          }
        }
      }
      return results.take(24)
    }

    internal fun parse2mShowsFromHtml(html: String): List<CatchUpShow> {
      if (html.isBlank()) return emptyList()
      val discovered = mutableListOf<CatchUpShow>()
      val seenUrls = HashSet<String>()
      val linkRegex =
        Regex(
          """(?is)<a\b[^>]*href=["']((?:https?://www\.2m\.ma)?/(?:ar|fr)/(?:replay|emissions|programmes)/[a-z0-9-]+/?)["'][^>]*>([\s\S]*?)</a>"""
        )
      linkRegex.findAll(html).forEach { match ->
        val url = resolveAbsoluteUrl(match.groupValues[1], TWO_M_BASE)
        val slug = url.trimEnd('/').substringAfterLast('/').trim()
        val label = cleanHtmlText(match.groupValues[2])
        if (slug.length >= 3 && label.length in 3..70 && seenUrls.add(url)) {
          discovered.add(
            CatchUpShow(
              id = "2m_$slug",
              channelId = CHANNEL_2M,
              titleAr = label,
              titleEn = label,
              titleFr = label,
              showUrl = url,
              keywords = listOf(label, slug.replace('-', ' ')),
            )
          )
        }
      }
      return discovered.take(20)
    }

    internal fun parseRssOrAtomEpisodes(
      xml: String,
      show: CatchUpShow,
      filterByKeywords: Boolean,
    ): List<CatchUpEpisode> {
      if (xml.isBlank()) return emptyList()
      val isAtom = xml.contains("<entry", ignoreCase = true) && !xml.contains("<item", ignoreCase = true)
      val blockRegex =
        if (isAtom) Regex("""(?is)<entry\b[^>]*>([\s\S]*?)</entry>""")
        else Regex("""(?is)<item\b[^>]*>([\s\S]*?)</item>""")

      val episodes = mutableListOf<CatchUpEpisode>()
      blockRegex.findAll(xml).forEach { m ->
        val block = m.groupValues[1]
        val title =
          Regex("""(?is)<title\b[^>]*>(?:<!\[CDATA\[)?([\s\S]*?)(?:\]\]>)?</title>""")
            .find(block)?.groupValues?.getOrNull(1)?.let(::cleanHtmlText).orEmpty()
        if (title.length < 4) return@forEach

        val link =
          if (isAtom) {
            Regex("""(?is)<link\b[^>]*href=["']([^"']+)["']""").find(block)?.groupValues?.getOrNull(1).orEmpty()
          } else {
            Regex("""(?is)<link\b[^>]*>([\s\S]*?)</link>""").find(block)?.groupValues?.getOrNull(1)?.let(::cleanHtmlText).orEmpty()
          }.trim()

        val pubDate =
          Regex("""(?is)<(?:pubDate|published|updated)\b[^>]*>([\s\S]*?)</(?:pubDate|published|updated)>""")
            .find(block)?.groupValues?.getOrNull(1).orEmpty()
        val desc =
          Regex("""(?is)<(?:description|media:description|summary)\b[^>]*>(?:<!\[CDATA\[)?([\s\S]*?)(?:\]\]>)?</(?:description|media:description|summary)>""")
            .find(block)?.groupValues?.getOrNull(1)?.let(::cleanHtmlText).orEmpty()
        val thumb =
          Regex("""(?is)<(?:media:thumbnail|enclosure)\b[^>]*url=["']([^"']+)["']""")
            .find(block)?.groupValues?.getOrNull(1).orEmpty()
        val directEnclosure =
          Regex("""(?is)<enclosure\b[^>]*url=["']([^"']+\.(?:mp4|m3u8)[^"']*)["']""")
            .find(block)?.groupValues?.getOrNull(1).orEmpty()

        val hay = "$title $desc $link".lowercase(Locale.US)
        val matched =
          !filterByKeywords ||
            show.keywords.isEmpty() ||
            show.keywords.any { kw -> hay.contains(kw.lowercase(Locale.US)) }
        if (!matched) return@forEach

        episodes.add(
          CatchUpEpisode(
            id = "${show.id}_rss_${episodes.size + 1}",
            showId = show.id,
            channelId = show.channelId,
            title = title,
            dateLabel = formatPublishedDateLabel(pubDate),
            summary = desc.take(180),
            thumbnailUrl = thumb,
            episodeUrl = link.ifBlank { show.showUrl },
            directVideoUrl = directEnclosure,
          )
        )
      }
      return episodes.take(24)
    }
  }

  private fun fetchText(url: String, referer: String? = null): String? {
    val reqClient =
      httpClient.newBuilder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .build()
    val builder =
      Request.Builder()
        .url(url)
        .header("User-Agent", AppConstants.STREAM_USER_AGENT)
        .header("Accept", "text/html,application/xhtml+xml,application/xml,application/json;q=0.9,*/*;q=0.8")
        .header("Accept-Language", "ar,fr-FR;q=0.8,en-US;q=0.7")
    if (!referer.isNullOrBlank()) {
      builder.header("Referer", referer)
    }
    return runCatching {
      reqClient.newCall(builder.build()).execute().use { resp ->
        if (!resp.isSuccessful) null else resp.body?.string()
      }
    }.getOrNull()
  }

  suspend fun fetchShows(channel: CatchUpChannel): List<CatchUpShow> =
    withContext(Dispatchers.IO) {
      val defaults =
        when (channel.id) {
          CHANNEL_ALJAZEERA -> BUILT_IN_ALJAZEERA_SHOWS
          CHANNEL_2M -> BUILT_IN_2M_SHOWS
          else -> emptyList()
        }

      val scraped =
        withTimeoutOrNull(6_000L) {
          when (channel.id) {
            CHANNEL_ALJAZEERA -> {
              val html = fetchText(ALJAZEERA_PROGRAMS_URL, ALJAZEERA_BASE).orEmpty()
              parseAlJazeeraShowsFromHtml(html)
            }
            CHANNEL_2M -> {
              coroutineScope {
                val arDeferred = async { fetchText(TWO_M_REPLAY_AR_URL, TWO_M_BASE).orEmpty() }
                val frDeferred = async { fetchText(TWO_M_REPLAY_FR_URL, TWO_M_BASE).orEmpty() }
                parse2mShowsFromHtml(arDeferred.await()) + parse2mShowsFromHtml(frDeferred.await())
              }
            }
            else -> emptyList()
          }
        }.orEmpty()

      val combined = LinkedHashMap<String, CatchUpShow>()
      defaults.forEach { show ->
        combined[show.showUrl.trimEnd('/').lowercase(Locale.US)] = show
      }
      scraped.forEach { show ->
        val key = show.showUrl.trimEnd('/').lowercase(Locale.US)
        if (!combined.containsKey(key)) {
          combined[key] = show
        }
      }
      combined.values.toList()
    }

  suspend fun fetchEpisodes(
    channel: CatchUpChannel,
    show: CatchUpShow,
  ): List<CatchUpEpisode> =
    withContext(Dispatchers.IO) {
      withTimeoutOrNull(10_000L) {
        when (channel.id) {
          CHANNEL_ALJAZEERA -> fetchAlJazeeraEpisodes(show)
          CHANNEL_2M -> fetch2mEpisodes(show)
          else -> emptyList()
        }
      }.orEmpty()
    }

  private suspend fun fetchAlJazeeraEpisodes(show: CatchUpShow): List<CatchUpEpisode> =
    coroutineScope {
      val showHtmlDeferred = async(Dispatchers.IO) { fetchText(show.showUrl, ALJAZEERA_BASE).orEmpty() }
      val rssDeferred = async(Dispatchers.IO) { fetchText(ALJAZEERA_RSS_URL, ALJAZEERA_BASE).orEmpty() }
      val ytDeferred = async(Dispatchers.IO) { fetchText(ALJAZEERA_YOUTUBE_RSS, "https://www.youtube.com/").orEmpty() }

      val html = showHtmlDeferred.await()
      val nextDataEpisodes = parseAlJazeeraNextDataJson(html, show)
      val htmlEpisodes =
        parseHtmlEpisodeCards(
          html = html,
          baseUrl = ALJAZEERA_BASE,
          show = show,
          linkPathFilters = listOf("/programs/", "/videos/", "/news/"),
        )

      val ytAll = parseRssOrAtomEpisodes(ytDeferred.await(), show, filterByKeywords = false)
      val ytFiltered = parseRssOrAtomEpisodes(ytDeferred.await(), show, filterByKeywords = true)
      val rssAll = parseRssOrAtomEpisodes(rssDeferred.await(), show, filterByKeywords = !show.isNewsBulletin)

      val merged =
        (nextDataEpisodes + htmlEpisodes + ytFiltered + rssAll + if (show.isNewsBulletin) ytAll else emptyList())
          .distinctBy { it.episodeUrl.trimEnd('/').lowercase(Locale.US) + "::" + it.title }
          .take(24)

      AppLogger.log("CatchUp AJ('${show.id}') -> ${merged.size} episodes")
      merged
    }

  private suspend fun fetch2mEpisodes(show: CatchUpShow): List<CatchUpEpisode> =
    coroutineScope {
      val urls =
        listOf(show.showUrl, TWO_M_REPLAY_AR_URL, TWO_M_REPLAY_FR_URL)
          .distinct()
      val htmls =
        urls.map { url ->
          async(Dispatchers.IO) { fetchText(url, TWO_M_BASE).orEmpty() }
        }.awaitAll()
      val ytDeferred = async(Dispatchers.IO) { fetchText(TWO_M_YOUTUBE_RSS, "https://www.youtube.com/").orEmpty() }

      val primaryHtmlEpisodes =
        parseHtmlEpisodeCards(
          html = htmls.firstOrNull().orEmpty(),
          baseUrl = TWO_M_BASE,
          show = show,
          linkPathFilters = listOf("/replay/", "/news/", "/video/", "/emissions/"),
        )
      val extraReplayEpisodes =
        htmls.drop(1).flatMap { extraHtml ->
          parseHtmlEpisodeCards(
            html = extraHtml,
            baseUrl = TWO_M_BASE,
            show = show,
            linkPathFilters = listOf("/replay/", "/news/", "/video/"),
          ).filter { ep ->
            val hay = "${ep.title} ${ep.summary} ${ep.episodeUrl}".lowercase(Locale.US)
            show.keywords.isEmpty() || show.keywords.any { kw -> hay.contains(kw.lowercase(Locale.US)) }
          }
        }

      val ytXml = ytDeferred.await()
      val ytFiltered = parseRssOrAtomEpisodes(ytXml, show, filterByKeywords = true)
      val ytFallback =
        if (primaryHtmlEpisodes.isEmpty() && extraReplayEpisodes.isEmpty() && ytFiltered.isEmpty()) {
          parseRssOrAtomEpisodes(ytXml, show, filterByKeywords = false)
        } else {
          emptyList()
        }

      val merged =
        (primaryHtmlEpisodes + extraReplayEpisodes + ytFiltered + ytFallback)
          .distinctBy { it.episodeUrl.trimEnd('/').lowercase(Locale.US) + "::" + it.title }
          .take(24)

      AppLogger.log("CatchUp 2M('${show.id}') -> ${merged.size} episodes")
      merged
    }

  suspend fun resolveEpisodeVideo(
    channel: CatchUpChannel,
    episode: CatchUpEpisode,
  ): ResolvedCatchUpVideo =
    withContext(Dispatchers.IO) {
      if (episode.directVideoUrl.contains(".m3u8", ignoreCase = true) ||
        episode.directVideoUrl.contains(".mp4", ignoreCase = true)
      ) {
        return@withContext ResolvedCatchUpVideo(
          streamUrl = episode.directVideoUrl,
          referer = channel.baseUrl,
        )
      }

      if (episode.dailymotionId.isNotBlank()) {
        fetchDailymotionHls(episode.dailymotionId)?.let { dmUrl ->
          return@withContext ResolvedCatchUpVideo(dmUrl, referer = "https://www.dailymotion.com/")
        }
      }

      if (episode.brightcoveVideoId.isNotBlank()) {
        val acc = episode.brightcoveAccountId.ifBlank { ALJAZEERA_DEFAULT_BC_ACCOUNT }
        val ply = episode.brightcovePlayerId.ifBlank { ALJAZEERA_DEFAULT_BC_PLAYER }
        fetchBrightcoveStream(acc, ply, episode.brightcoveVideoId)?.let { bcUrl ->
          return@withContext ResolvedCatchUpVideo(bcUrl, referer = channel.baseUrl)
        }
      }

      val pageUrl = episode.episodeUrl.trim()
      if (pageUrl.contains("youtube.com", ignoreCase = true) || pageUrl.contains("youtu.be", ignoreCase = true)) {
        return@withContext ResolvedCatchUpVideo(streamUrl = pageUrl, openInBrowserOnly = true)
      }

      val html = fetchText(pageUrl, channel.baseUrl).orEmpty()
      if (html.isNotBlank()) {
        val unescaped = unescapeJsonStrings(html)
        val direct = M3U8_OR_MP4_REGEX.find(unescaped)?.value
        if (!direct.isNullOrBlank()) {
          return@withContext ResolvedCatchUpVideo(streamUrl = direct, referer = channel.baseUrl)
        }

        val dmId = DAILYMOTION_ID_REGEX.find(unescaped)?.groupValues?.getOrNull(1)
        if (!dmId.isNullOrBlank()) {
          fetchDailymotionHls(dmId)?.let { dmUrl ->
            return@withContext ResolvedCatchUpVideo(dmUrl, referer = "https://www.dailymotion.com/")
          }
        }

        val bcVideo =
          BRIGHTCOVE_VIDEO_REGEX.find(unescaped)?.let { m ->
            m.groupValues[1].ifBlank { m.groupValues[2].ifBlank { m.groupValues[3] } }
          }
        if (!bcVideo.isNullOrBlank()) {
          val bcAcc =
            BRIGHTCOVE_ACCOUNT_REGEX.find(unescaped)?.let { m -> m.groupValues[1].ifBlank { m.groupValues[2] } }
              ?: ALJAZEERA_DEFAULT_BC_ACCOUNT
          val bcPlayer =
            BRIGHTCOVE_PLAYER_REGEX.find(unescaped)?.let { m -> m.groupValues[1].ifBlank { m.groupValues[2] } }
              ?: ALJAZEERA_DEFAULT_BC_PLAYER
          fetchBrightcoveStream(bcAcc, bcPlayer, bcVideo)?.let { bcUrl ->
            return@withContext ResolvedCatchUpVideo(bcUrl, referer = channel.baseUrl)
          }
        }
      }

      ResolvedCatchUpVideo(
        streamUrl = pageUrl.ifBlank { channel.baseUrl },
        openInBrowserOnly = true,
      )
    }

  private fun fetchDailymotionHls(dmId: String): String? {
    val json = fetchText("https://www.dailymotion.com/player/metadata/video/$dmId", "https://www.dailymotion.com/")
      ?: return null
    val unescaped = unescapeJsonStrings(json)
    return M3U8_OR_MP4_REGEX.find(unescaped)?.value
  }

  private fun fetchBrightcoveStream(
    accountId: String,
    playerId: String,
    videoId: String,
  ): String? {
    val playerScript =
      fetchText("https://players.brightcove.net/$accountId/${playerId}_default/index.min.js", ALJAZEERA_BASE)
        .orEmpty()
    val policyKey =
      Regex("""policyKey\s*:\s*["']([^"']+)["']""").find(playerScript)?.groupValues?.getOrNull(1)
        ?: return null
    val apiUrl = "https://edge.api.brightcove.com/playback/v1/accounts/$accountId/videos/$videoId"
    val req =
      Request.Builder()
        .url(apiUrl)
        .header("Accept", "application/json;pk=$policyKey")
        .header("Origin", ALJAZEERA_BASE)
        .header("Referer", "$ALJAZEERA_BASE/")
        .header("User-Agent", AppConstants.STREAM_USER_AGENT)
        .build()
    val body =
      runCatching {
        httpClient.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) null else resp.body?.string()
        }
      }.getOrNull() ?: return null
    val unescaped = unescapeJsonStrings(body)
    return Regex("""https?://[^\s"'<>]+\.m3u8(?:\?[^\s"'<>]*)?""", RegexOption.IGNORE_CASE).find(unescaped)?.value
      ?: Regex("""https?://[^\s"'<>]+\.mp4(?:\?[^\s"'<>]*)?""", RegexOption.IGNORE_CASE).find(unescaped)?.value
  }
}
