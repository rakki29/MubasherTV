package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.config.AppConstants
import com.example.player.OkHttpDownloader
import com.example.util.AppLogger
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.util.concurrent.TimeUnit

class App : Application(), ImageLoaderFactory {

  private val sharedOkHttpClient: OkHttpClient by lazy {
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
      AppLogger.log("Initializing NewPipeExtractor (ar/SA)...")
      NewPipe.init(
        OkHttpDownloader(sharedOkHttpClient),
        Localization("ar", "SA"),
        ContentCountry("SA"),
      )
      AppLogger.log("NewPipeExtractor initialized successfully.")
    } catch (t: Throwable) {
      AppLogger.logError("App.onCreate NewPipe.init", t)
    }
  }

  override fun newImageLoader(): ImageLoader {
    return ImageLoader.Builder(this)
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
  }
}
