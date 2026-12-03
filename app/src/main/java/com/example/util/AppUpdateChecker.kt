package com.example.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class AppUpdateInfo(
  val latestVersion: String,
  val releaseName: String,
  val releaseNotes: String,
  val downloadUrl: String,
  val hasUpdate: Boolean,
)

sealed interface AppUpdateState {
  data object Idle : AppUpdateState

  data object Checking : AppUpdateState

  data class UpToDate(val currentVersion: String) : AppUpdateState

  data class Available(val info: AppUpdateInfo) : AppUpdateState

  data class Error(val message: String) : AppUpdateState
}

object AppUpdateChecker {
  const val GITHUB_RELEASES_API_URL =
    "https://api.github.com/repos/rakkikhalid-eng/MubasherTV/releases/latest"
  const val GITHUB_RELEASES_PAGE_URL =
    "https://github.com/rakkikhalid-eng/MubasherTV/releases"

  suspend fun fetchLatestRelease(
    currentVersion: String,
    httpClient: OkHttpClient,
  ): Result<AppUpdateInfo> =
    withContext(Dispatchers.IO) {
      runCatching {
        val request =
          Request.Builder()
            .url(GITHUB_RELEASES_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "MubasherTV/$currentVersion")
            .build()
        httpClient.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            error("HTTP ${response.code}")
          }
          val body = response.body?.string().orEmpty()
          parseLatestReleaseJson(body, currentVersion)
        }
      }
    }

  internal fun parseLatestReleaseJson(
    jsonString: String,
    currentVersion: String,
  ): AppUpdateInfo {
    val parsedFromOrgJson =
      runCatching {
        val obj = JSONObject(jsonString)
        val rawTag = obj.optString("tag_name", "").trim()
        val cleanVersion = normalizeVersionString(rawTag.ifEmpty { currentVersion })
        val releaseName = obj.optString("name", "").trim().ifEmpty { "v$cleanVersion" }
        val releaseNotes = obj.optString("body", "").trim()
        val htmlUrl = obj.optString("html_url", "").trim().ifEmpty { GITHUB_RELEASES_PAGE_URL }

        var apkDownloadUrl = ""
        val assets = obj.optJSONArray("assets")
        if (assets != null) {
          for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val browserUrl = asset.optString("browser_download_url", "").trim()
            if (browserUrl.endsWith(".apk", ignoreCase = true)) {
              apkDownloadUrl = browserUrl
              break
            }
          }
        }

        val targetUrl = apkDownloadUrl.ifEmpty { htmlUrl }
        AppUpdateInfo(
          latestVersion = cleanVersion,
          releaseName = releaseName,
          releaseNotes = releaseNotes,
          downloadUrl = targetUrl,
          hasUpdate = isNewerVersion(latestTag = rawTag, currentVersion = currentVersion),
        )
      }.getOrNull()

    return parsedFromOrgJson ?: parseLatestReleaseFallback(jsonString, currentVersion)
  }

  private fun parseLatestReleaseFallback(
    jsonString: String,
    currentVersion: String,
  ): AppUpdateInfo {
    val rawTag = extractJsonStringField(jsonString, "tag_name").orEmpty().trim()
    val cleanVersion = normalizeVersionString(rawTag.ifEmpty { currentVersion })
    val releaseName =
      extractJsonStringField(jsonString, "name")?.trim()?.ifEmpty { "v$cleanVersion" }
        ?: "v$cleanVersion"
    val releaseNotes = extractJsonStringField(jsonString, "body").orEmpty().trim()
    val htmlUrl =
      extractJsonStringField(jsonString, "html_url")?.trim()?.ifEmpty { GITHUB_RELEASES_PAGE_URL }
        ?: GITHUB_RELEASES_PAGE_URL

    val apkUrl =
      Regex("\"browser_download_url\"\\s*:\\s*\"([^\"]+\\.apk)\"", RegexOption.IGNORE_CASE)
        .find(jsonString)
        ?.groupValues
        ?.getOrNull(1)
        ?.replace("\\/", "/")
        ?.trim()
        .orEmpty()

    return AppUpdateInfo(
      latestVersion = cleanVersion,
      releaseName = releaseName,
      releaseNotes = releaseNotes,
      downloadUrl = apkUrl.ifEmpty { htmlUrl },
      hasUpdate = isNewerVersion(latestTag = rawTag, currentVersion = currentVersion),
    )
  }

  private fun extractJsonStringField(jsonString: String, fieldName: String): String? {
    val pattern =
      Regex("\"${Regex.escape(fieldName)}\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
    val rawValue = pattern.find(jsonString)?.groupValues?.getOrNull(1) ?: return null
    return rawValue
      .replace("\\/", "/")
      .replace("\\\"", "\"")
      .replace("\\n", "\n")
      .replace("\\r", "\r")
      .replace("\\t", "\t")
      .replace("\\\\", "\\")
  }

  fun normalizeVersionString(raw: String): String =
    raw.trim().removePrefix("v").removePrefix("V").trim()

  fun isNewerVersion(latestTag: String, currentVersion: String): Boolean {
    val latestParts = parseNumericVersionParts(latestTag)
    val currentParts = parseNumericVersionParts(currentVersion)
    if (latestParts.isEmpty() || currentParts.isEmpty()) return false
    val maxLen = maxOf(latestParts.size, currentParts.size)
    for (i in 0 until maxLen) {
      val l = latestParts.getOrElse(i) { 0 }
      val c = currentParts.getOrElse(i) { 0 }
      if (l != c) return l > c
    }
    return false
  }

  private fun parseNumericVersionParts(raw: String): List<Int> {
    val clean = normalizeVersionString(raw)
      .substringBefore("-")
      .substringBefore("+")
      .trim()
    if (clean.isEmpty()) return emptyList()
    return clean.split(".").mapNotNull { segment ->
      segment.trim().toIntOrNull()
    }
  }
}
