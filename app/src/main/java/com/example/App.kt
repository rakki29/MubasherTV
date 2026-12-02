package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.config.AppConstants
import com.example.util.AppLogger
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class App : Application(), ImageLoaderFactory {

  val sharedOkHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(18, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .addInterceptor { chain ->
        val original = chain.request()
        val builder =
          original
            .newBuilder()
            .header("User-Agent", AppConstants.STREAM_USER_AGENT)
            .header("Accept-Language", "ar,en-US;q=0.9,en;q=0.8")
        if (original.url.host.endsWith("snrtlive.ma", ignoreCase = true)) {
          builder.header("Referer", "https://www.snrtlive.ma/")
          builder.header("Origin", "https://www.snrtlive.ma")
        }
        chain.proceed(builder.build())
      }
      .build()
  }

  override fun onCreate() {
    super.onCreate()
    try {
      AppLogger.log("App.onCreate: fast startup initialized.")
      val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
      Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        AppLogger.logError("UncaughtException on ${thread.name}", throwable)
        if (thread.name != "main") {
          return@setDefaultUncaughtExceptionHandler
        }
        previousHandler?.uncaughtException(thread, throwable)
      }
    } catch (t: Throwable) {
      AppLogger.logError("App.onCreate", t)
    }
  }

  override fun newImageLoader(): ImageLoader {
    return try {
      ImageLoader.Builder(this)
        .okHttpClient(sharedOkHttpClient)
        .memoryCache {
          MemoryCache.Builder(this)
            .maxSizePercent(0.18)
            .build()
        }
        .diskCache {
          DiskCache.Builder()
            .directory(cacheDir.resolve("logo_image_cache"))
            .maxSizeBytes(24L * 1024L * 1024L)
            .build()
        }
        .crossfade(false)
        .build()
    } catch (t: Throwable) {
      AppLogger.logError("App.newImageLoader", t)
      ImageLoader.Builder(this).build()
    }
  }

  companion object {
    fun sharedClient(context: android.content.Context): OkHttpClient {
      val app = context.applicationContext as? App
      return app?.sharedOkHttpClient ?: OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
    }
  }
}
