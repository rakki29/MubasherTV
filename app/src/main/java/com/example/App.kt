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
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(25, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .addInterceptor { chain ->
        val request =
          chain
            .request()
            .newBuilder()
            .header("User-Agent", AppConstants.STREAM_USER_AGENT)
            .header("Accept-Language", "ar,en-US;q=0.9,en;q=0.8")
            .build()
        chain.proceed(request)
      }
      .build()
  }

  override fun onCreate() {
    super.onCreate()
    try {
      AppLogger.log("App.onCreate: offline-first startup initialized.")
      val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
      Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        AppLogger.logError("UncaughtException on ${thread.name}", throwable)
        if (thread.name != "main") {
          // Absorb non-main thread exceptions so background extractor/player errors never kill the UI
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
            .maxSizePercent(0.20)
            .build()
        }
        .diskCache {
          DiskCache.Builder()
            .directory(cacheDir.resolve("logo_image_cache"))
            .maxSizeBytes(32L * 1024L * 1024L)
            .build()
        }
        .crossfade(true)
        .build()
    } catch (t: Throwable) {
      AppLogger.logError("App.newImageLoader", t)
      ImageLoader.Builder(this).build()
    }
  }
}
