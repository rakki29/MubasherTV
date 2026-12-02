package com.example.player

import com.example.config.AppConstants
import com.example.model.Channel
import com.example.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class ResolvedSnrtStream(
  val primaryUrl: String,
  val fallbackUrl: String,
)

object SnrtTokenStore {
  private data class TokenEntry(
    val queryString: String,
    val createdAtMs: Long,
  )

  private const val TOKEN_TTL_MS = 20L * 60L * 1000L // 20 minutes
  private val tokensByStreamKey = ConcurrentHashMap<String, TokenEntry>()
  @Volatile private var latestTokenQuery: String? = null

  fun extractStreamKey(url: String): String {
    val clean = url.substringBefore("?")
    val segments = clean.split("/").filter { it.isNotBlank() }
    return segments.firstOrNull { it.startsWith("73_") || it.contains("_") && it.length >= 8 }
      ?: segments.dropLast(1).lastOrNull().orEmpty()
  }

  fun putTokenQuery(streamUrl: String, queryString: String) {
    val clean = queryString.trim().removePrefix("?")
    if (!clean.contains("token=", ignoreCase = true)) return
    val key = extractStreamKey(streamUrl)
    val entry = TokenEntry(queryString = clean, createdAtMs = System.currentTimeMillis())
    if (key.isNotEmpty()) {
      tokensByStreamKey[key] = entry
    }
    latestTokenQuery = clean
  }

  fun getTokenQueryFor(url: String): String? {
    val now = System.currentTimeMillis()
    val key = extractStreamKey(url)
    val entry = if (key.isNotEmpty()) tokensByStreamKey[key] else null
    if (entry != null && now - entry.createdAtMs <= TOKEN_TTL_MS) {
      return entry.queryString
    }
    return latestTokenQuery
  }

  fun clearFor(url: String) {
    val key = extractStreamKey(url)
    if (key.isNotEmpty()) {
      tokensByStreamKey.remove(key)
    }
    latestTokenQuery = null
  }
}

object SnrtStreamResolver {
  const val SNRT_ORIGIN = "https://snrtlive.ma"
  const val SNRT_REFERER = "https://snrtlive.ma/"
  private const val EASYBROADCAST_TOKEN_ENDPOINT = "https://token.easybroadcast.io/all?url="

  private val CHANNEL_PAGE_SLUGS: Map<String, String> =
    mapOf(
      "snrt_al_aoula" to "https://snrtlive.ma/fr/al-aoula",
      "snrt_laayoune" to "https://snrtlive.ma/fr/laayoune",
      "snrt_al_maghribia" to "https://snrtlive.ma/fr/al-maghribia",
      "snrt_arryadia" to "https://snrtlive.ma/fr/arryadia",
      "snrt_tamazight" to "https://snrtlive.ma/fr/tamazight",
      "snrt_athaqafia" to "https://snrtlive.ma/fr/athaqafia",
      "snrt_assadissa" to "https://snrtlive.ma/fr/assadissa",
    )

  private val M3U8_REGEX =
    Regex("""https?://[^\s"'<>\\]+\.m3u8(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)

  fun isSnrtOrEasyBroadcast(channel: Channel): Boolean {
    return channel.id.startsWith("snrt_") ||
      channel.streamUrl.contains("easybroadcast.io", ignoreCase = true) ||
      channel.streamUrl.contains("snrtlive.ma", ignoreCase = true) ||
      channel.backupStreamUrl.contains("easybroadcast.io", ignoreCase = true)
  }

  fun pageUrlFor(channel: Channel): String? = CHANNEL_PAGE_SLUGS[channel.id]

  internal fun extractM3u8FromHtml(html: String): String? {
    val unescaped = html.replace("\\/", "/")
    val matches = M3U8_REGEX.findAll(unescaped).map { it.value }.toList()
    if (matches.isEmpty()) return null
    return matches.firstOrNull { it.contains("easybroadcast.io", ignoreCase = true) }
      ?: matches.firstOrNull { it.contains("akamaized.net", ignoreCase = true) }
      ?: matches.firstOrNull { !it.contains("radio", ignoreCase = true) }
  }

  internal fun applyTokenResponse(baseUrl: String, rawBody: String): String {
    val body = rawBody.trim()
    if (body.isEmpty()) return baseUrl

    if (body.startsWith("http://", ignoreCase = true) || body.startsWith("https://", ignoreCase = true)) {
      val qIdx = body.indexOf('?')
      if (qIdx >= 0 && qIdx + 1 < body.length) {
        SnrtTokenStore.putTokenQuery(baseUrl, body.substring(qIdx + 1))
      }
      return body
    }

    val queryString =
      if (body.startsWith("{")) {
        runCatching {
          val obj = JSONObject(body)
          val directUrl = obj.optString("url", "").trim()
          if (directUrl.startsWith("http://", ignoreCase = true) || directUrl.startsWith("https://", ignoreCase = true)) {
            return directUrl
          }
          val token = obj.optString("token", "").trim()
          val expires = obj.optString("expires", "").trim()
          buildList {
            if (token.isNotEmpty()) add("token=$token")
            if (expires.isNotEmpty()) add("expires=$expires")
          }.joinToString("&")
        }.getOrDefault("")
      } else {
        body.removePrefix("?").trim()
      }

    if (queryString.isBlank() || !queryString.contains("token=", ignoreCase = true)) {
      return baseUrl
    }

    SnrtTokenStore.putTokenQuery(baseUrl, queryString)
    val cleanBase = baseUrl.substringBefore("?")
    return "$cleanBase?$queryString"
  }

  suspend fun resolveStream(
    channel: Channel,
    client: OkHttpClient,
    forceRefresh: Boolean = false,
  ): ResolvedSnrtStream =
    withContext(Dispatchers.IO) {
      val configuredPrimary = channel.streamUrl.ifBlank { channel.backupStreamUrl }.trim()
      val configuredBackup = channel.backupStreamUrl.trim()

      if (!isSnrtOrEasyBroadcast(channel) || configuredPrimary.isEmpty()) {
        return@withContext ResolvedSnrtStream(
          primaryUrl = configuredPrimary,
          fallbackUrl = configuredBackup,
        )
      }

      if (forceRefresh) {
        SnrtTokenStore.clearFor(configuredPrimary)
      }

      var discoveredUrl = configuredPrimary
      val pageUrl = pageUrlFor(channel)
      if (!pageUrl.isNullOrBlank()) {
        try {
          val pageReq =
            Request.Builder()
              .url(pageUrl)
              .header("User-Agent", AppConstants.STREAM_USER_AGENT)
              .header("Referer", SNRT_REFERER)
              .header("Accept", "text/html,application/xhtml+xml")
              .build()
          client.newCall(pageReq).execute().use { response ->
            if (response.isSuccessful) {
              val html = response.body?.string().orEmpty()
              val scraped = extractM3u8FromHtml(html)
              if (!scraped.isNullOrBlank()) {
                discoveredUrl = scraped
                AppLogger.log("SNRT page resolved URL for ${channel.nameEn}: $scraped")
              }
            }
          }
        } catch (t: Throwable) {
          AppLogger.log("SNRT page scrape skipped (${channel.nameEn}): ${t.message}")
        }
      }

      val signedPrimary =
        if (discoveredUrl.contains("easybroadcast.io", ignoreCase = true) &&
          !discoveredUrl.contains("token=", ignoreCase = true)
        ) {
          signEasyBroadcastUrl(discoveredUrl, client)
        } else {
          discoveredUrl
        }

      val fallback =
        when {
          configuredBackup.isNotEmpty() -> configuredBackup
          discoveredUrl != configuredPrimary -> configuredPrimary
          else -> ""
        }

      ResolvedSnrtStream(
        primaryUrl = signedPrimary,
        fallbackUrl = fallback,
      )
    }

  private fun signEasyBroadcastUrl(streamUrl: String, client: OkHttpClient): String {
    val cachedToken = SnrtTokenStore.getTokenQueryFor(streamUrl)
    if (!cachedToken.isNullOrBlank()) {
      return "${streamUrl.substringBefore("?")}?$cachedToken"
    }

    return try {
      val encoded = URLEncoder.encode(streamUrl, "UTF-8")
      val req =
        Request.Builder()
          .url("$EASYBROADCAST_TOKEN_ENDPOINT$encoded")
          .header("User-Agent", AppConstants.STREAM_USER_AGENT)
          .header("Referer", SNRT_REFERER)
          .header("Origin", SNRT_ORIGIN)
          .build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) {
          AppLogger.log("EasyBroadcast token HTTP ${resp.code} for $streamUrl")
          return streamUrl
        }
        val body = resp.body?.string().orEmpty()
        val signed = applyTokenResponse(streamUrl, body)
        if (signed != streamUrl) {
          AppLogger.log("Acquired EasyBroadcast token for ${SnrtTokenStore.extractStreamKey(streamUrl)}")
        }
        signed
      }
    } catch (t: Throwable) {
      AppLogger.log("EasyBroadcast token error: ${t.message}")
      streamUrl
    }
  }
}
