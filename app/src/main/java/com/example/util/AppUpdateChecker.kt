package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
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
  val isDirectApk: Boolean = downloadUrl.endsWith(".apk", ignoreCase = true),
)

sealed interface AppUpdateState {
  data object Idle : AppUpdateState

  data object Checking : AppUpdateState

  data class UpToDate(val currentVersion: String) : AppUpdateState

  data class Available(val info: AppUpdateInfo) : AppUpdateState

  data class Downloading(
    val info: AppUpdateInfo,
    val progressPercent: Int,
    val downloadedMb: Float,
    val totalMb: Float,
  ) : AppUpdateState

  data class ReadyToInstall(
    val info: AppUpdateInfo,
    val apkPath: String,
    val needsInstallPermission: Boolean = false,
  ) : AppUpdateState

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

  suspend fun downloadApk(
    context: Context,
    info: AppUpdateInfo,
    httpClient: OkHttpClient,
    onProgress: (progressPercent: Int, downloadedMb: Float, totalMb: Float) -> Unit,
  ): Result<File> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (!info.isDirectApk && !info.downloadUrl.endsWith(".apk", ignoreCase = true)) {
          error("No direct .apk asset in latest release")
        }
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        updatesDir.listFiles()?.forEach { old ->
          if (old.isFile && old.name.endsWith(".apk", ignoreCase = true)) {
            runCatching { old.delete() }
          }
        }
        val safeVersion = info.latestVersion.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val targetFile = File(updatesDir, "MubasherTV-v$safeVersion.apk")
        val tempFile = File(updatesDir, "MubasherTV-v$safeVersion.apk.part")

        val request =
          Request.Builder()
            .url(info.downloadUrl)
            .header("User-Agent", "MubasherTV/${info.latestVersion}")
            .build()

        httpClient.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            error("HTTP ${response.code}")
          }
          val body = response.body ?: error("Empty response body")
          val totalBytes = body.contentLength()
          var downloadedBytes = 0L
          var lastReportedPercent = -1

          body.byteStream().use { input ->
            FileOutputStream(tempFile).use { output ->
              val buffer = ByteArray(16 * 1024)
              while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
                downloadedBytes += read
                val pct =
                  if (totalBytes > 0L) {
                    ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                  } else {
                    -1
                  }
                if (pct != lastReportedPercent || pct == 100) {
                  lastReportedPercent = pct
                  onProgress(
                    pct.coerceAtLeast(0),
                    downloadedBytes / (1024f * 1024f),
                    if (totalBytes > 0L) totalBytes / (1024f * 1024f) else 0f,
                  )
                }
              }
              output.flush()
            }
          }
        }

        if (!tempFile.exists() || tempFile.length() < 100_000L) {
          runCatching { tempFile.delete() }
          error("Downloaded APK file is incomplete")
        }
        if (targetFile.exists()) {
          targetFile.delete()
        }
        if (!tempFile.renameTo(targetFile)) {
          tempFile.copyTo(targetFile, overwrite = true)
          tempFile.delete()
        }
        targetFile
      }
    }

  fun canRequestPackageInstalls(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(true)
    } else {
      true
    }
  }

  fun openUnknownSourcesSettings(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    return runCatching {
      val intent =
        Intent(
          Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
          Uri.parse("package:${context.packageName}"),
        ).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  }

  fun launchApkInstaller(
    context: Context,
    apkFile: File,
  ): Result<Unit> =
    runCatching {
      require(apkFile.exists() && apkFile.length() > 0L) { "APK file missing" }
      val contentUri =
        FileProvider.getUriForFile(
          context,
          "${context.packageName}.fileprovider",
          apkFile,
        )
      val installIntent =
        Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(contentUri, "application/vnd.android.package-archive")
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(installIntent)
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
          isDirectApk = apkDownloadUrl.isNotEmpty(),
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
      isDirectApk = apkUrl.isNotEmpty(),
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
