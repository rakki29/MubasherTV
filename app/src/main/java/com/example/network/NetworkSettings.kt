package com.example.network

import java.net.URI
import java.net.URLEncoder
import java.util.Locale

enum class DohProvider(
  val key: String,
  val dohEndpointUrl: String,
  val bootstrapHost: String,
  val bootstrapIps: List<String>,
) {
  SYSTEM(
    key = "system",
    dohEndpointUrl = "",
    bootstrapHost = "",
    bootstrapIps = emptyList(),
  ),
  DNS_SB(
    key = "dns_sb",
    dohEndpointUrl = "https://doh.dns.sb/dns-query",
    bootstrapHost = "doh.dns.sb",
    bootstrapIps = listOf("185.222.222.222", "45.11.45.11"),
  ),
  CLOUDFLARE(
    key = "cloudflare",
    dohEndpointUrl = "https://cloudflare-dns.com/dns-query",
    bootstrapHost = "cloudflare-dns.com",
    bootstrapIps = listOf("1.1.1.1", "1.0.0.1"),
  ),
  GOOGLE(
    key = "google",
    dohEndpointUrl = "https://dns.google/dns-query",
    bootstrapHost = "dns.google",
    bootstrapIps = listOf("8.8.8.8", "8.8.4.4"),
  ),
  QUAD9(
    key = "quad9",
    dohEndpointUrl = "https://dns.quad9.net/dns-query",
    bootstrapHost = "dns.quad9.net",
    bootstrapIps = listOf("9.9.9.9", "149.112.112.112"),
  );

  companion object {
    fun fromKey(raw: String?): DohProvider =
      entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: SYSTEM
  }
}

data class NetworkPreferences(
  val dohProvider: DohProvider = DohProvider.SYSTEM,
  val hlsProxyUrl: String = "",
  val proxyFranceTntOnly: Boolean = true,
)

object NetworkRuntimeConfig {
  @Volatile
  private var currentPrefs: NetworkPreferences = NetworkPreferences()

  fun get(): NetworkPreferences = currentPrefs

  fun update(prefs: NetworkPreferences) {
    val sanitizedProxy = prefs.hlsProxyUrl.trim()
    currentPrefs = prefs.copy(hlsProxyUrl = sanitizedProxy)
  }

  private val FRANCE_TNT_PROXY_HOSTS =
    listOf(
      "france24.com",
      "arte.tv",
      "ftven.fr",
      "francetv.fr",
      "francetvinfo.fr",
      "tv5monde.com",
      "bfmtv.com",
      "sfr.net",
      "cnews.fr",
      "canalplus-cdn.net",
      "lcp.fr",
      "publicsenat.fr",
      "dailymotion.com",
      "dmxleo.com",
      "dmcdn.net",
      "dm-event.net",
      "euronews.com",
      "alteox.app",
      "lequipe.fr",
      "kto.tv",
      "ktotv.com",
    )

  private val NON_PROXIED_HOSTS =
    listOf(
      "wikimedia.org",
      "wikipedia.org",
      "doh.dns.sb",
      "cloudflare-dns.com",
      "dns.google",
      "dns.quad9.net",
      "raw.githubusercontent.com",
      "gist.githubusercontent.com",
      "iptv-org.github.io",
    )

  fun isValidProxyTemplate(raw: String): Boolean {
    val clean = raw.trim()
    if (clean.isEmpty()) return true
    if (!clean.startsWith("http://", ignoreCase = true) &&
      !clean.startsWith("https://", ignoreCase = true)
    ) {
      return false
    }
    val host = extractHost(clean)
    return host.isNotBlank()
  }

  fun shouldProxyUrl(
    url: String,
    prefs: NetworkPreferences = currentPrefs,
  ): Boolean {
    val cleanTemplate = prefs.hlsProxyUrl.trim()
    if (cleanTemplate.isEmpty() || !isValidProxyTemplate(cleanTemplate)) return false
    val lower = url.trim().lowercase(Locale.US)
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false

    val targetHost = extractHost(lower)
    val proxyHost = extractHost(cleanTemplate.lowercase(Locale.US))
    if (targetHost.isEmpty() || (proxyHost.isNotEmpty() && targetHost == proxyHost)) {
      return false
    }
    if (NON_PROXIED_HOSTS.any { targetHost == it || targetHost.endsWith(".$it") }) {
      return false
    }
    if (!prefs.proxyFranceTntOnly) {
      return true
    }

    if (FRANCE_TNT_PROXY_HOSTS.any { targetHost == it || targetHost.endsWith(".$it") }) {
      // Do not falsely treat France 24 Arabic streams as French TNT
      return !(targetHost.endsWith("france24.com") &&
        (lower.contains("f24_ar") || lower.contains("/2037222/")))
    }

    if (targetHost.endsWith("cdn-redge.media") && lower.contains("tv5_monde")) {
      return true
    }
    if (targetHost.endsWith("akamaized.net")) {
      return lower.contains("artelive") ||
        lower.contains("live-kto") ||
        lower.contains("france") ||
        lower.contains("lequipe")
    }
    return false
  }

  fun buildProxiedUrl(
    originalUrl: String,
    proxyTemplate: String = currentPrefs.hlsProxyUrl,
  ): String {
    val cleanTemplate = proxyTemplate.trim()
    if (cleanTemplate.isEmpty()) return originalUrl

    val encoded = URLEncoder.encode(originalUrl, "UTF-8")
    return when {
      cleanTemplate.contains("{url}") -> cleanTemplate.replace("{url}", encoded)
      cleanTemplate.endsWith("url=", ignoreCase = true) -> "$cleanTemplate$encoded"
      cleanTemplate.contains("?url=", ignoreCase = true) ||
        cleanTemplate.contains("&url=", ignoreCase = true) -> {
        // Proxy parameter already populated; avoid double-wrapping
        originalUrl
      }
      cleanTemplate.contains("?") -> {
        val sep = if (cleanTemplate.endsWith("&") || cleanTemplate.endsWith("?")) "" else "&"
        "$cleanTemplate${sep}url=$encoded"
      }
      else -> {
        val base = cleanTemplate.trimEnd('/')
        "$base/?url=$encoded"
      }
    }
  }

  fun maybeRewriteWithProxy(
    originalUrl: String,
    prefs: NetworkPreferences = currentPrefs,
  ): String {
    if (!shouldProxyUrl(originalUrl, prefs)) return originalUrl
    return buildProxiedUrl(originalUrl, prefs.hlsProxyUrl)
  }

  private fun extractHost(url: String): String =
    runCatching { URI(url).host.orEmpty().lowercase(Locale.US) }
      .getOrDefault("")
}
