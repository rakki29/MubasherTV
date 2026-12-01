package com.example.player

import com.example.config.AppConstants
import com.example.util.AppLogger
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.util.concurrent.TimeUnit

class OkHttpDownloader(
  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(25, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()
) : Downloader() {

  @Throws(IOException::class, ReCaptchaException::class)
  override fun execute(request: Request): Response {
    val httpMethod = request.httpMethod()
    val url = request.url()
    val headers = request.headers()
    val dataToSend = request.dataToSend()

    return try {
      val requestBody =
        if (dataToSend != null) {
          val contentType =
            headers["Content-Type"]?.firstOrNull() ?: "application/json; charset=utf-8"
          dataToSend.toRequestBody(contentType.toMediaTypeOrNull())
        } else {
          null
        }

      val builder =
        okhttp3.Request.Builder()
          .url(url)
          .method(httpMethod, requestBody)
          .header("User-Agent", AppConstants.STREAM_USER_AGENT)
          .header("Accept-Language", "ar,en-US;q=0.9,en;q=0.8")

      headers.forEach { (headerName, headerValues) ->
        if (!headerName.equals("User-Agent", ignoreCase = true)) {
          headerValues.forEach { value ->
            builder.addHeader(headerName, value)
          }
        }
      }

      client.newCall(builder.build()).execute().use { okResponse ->
        if (okResponse.code == 429) {
          AppLogger.log("OkHttpDownloader: HTTP 429 rate-limited on $url")
          okResponse.close()
          throw ReCaptchaException("reCaptcha Challenge requested", url)
        }

        if (okResponse.code >= 400) {
          AppLogger.log("OkHttpDownloader: HTTP ${okResponse.code} on $httpMethod $url")
        }

        val bodyString = okResponse.body?.string().orEmpty()
        val latestUrl = okResponse.request.url.toString()

        Response(
          okResponse.code,
          okResponse.message,
          okResponse.headers.toMultimap(),
          bodyString,
          latestUrl,
        )
      }
    } catch (e: ReCaptchaException) {
      throw e
    } catch (e: IOException) {
      AppLogger.logError("OkHttpDownloader IO [$httpMethod $url]", e)
      throw e
    } catch (t: Throwable) {
      AppLogger.logError("OkHttpDownloader unexpected [$httpMethod $url]", t)
      throw IOException("Network downloader failure: ${t.message}", t)
    }
  }
}
