package com.example.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.example.config.AppConstants
import com.example.model.Channel
import com.example.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

sealed interface PlaybackStatus {
  data object Idle : PlaybackStatus
  data object Extracting : PlaybackStatus
  data object Buffering : PlaybackStatus
  data object Playing : PlaybackStatus
  data class Reconnecting(val attempt: Int, val maxAttempts: Int) : PlaybackStatus
  data class Error(val message: String) : PlaybackStatus
  data object Offline : PlaybackStatus
}

@OptIn(UnstableApi::class)
class MubasherPlayerManager(
  context: Context,
  private val scope: CoroutineScope,
  private val onStreamMetadataExtracted: (channelId: String, title: String?, avatarUrl: String?) -> Unit,
  private val onPlaybackErrorToast: (String) -> Unit,
) {
  private val appContext = context.applicationContext
  val extractor = YouTubeStreamExtractor(appContext)

  private val okHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(25, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()
  }

  private val dataSourceFactory by lazy {
    OkHttpDataSource.Factory(okHttpClient)
      .setUserAgent(AppConstants.STREAM_USER_AGENT)
      .setDefaultRequestProperties(
        mapOf(
          "Referer" to "https://www.youtube.com/",
          "Origin" to "https://www.youtube.com",
        )
      )
  }

  private val hlsMediaSourceFactory by lazy {
    HlsMediaSource.Factory(dataSourceFactory)
      .setAllowChunklessPreparation(true)
  }

  private var exoPlayerInstance: ExoPlayer? = null

  fun getOrCreatePlayer(): ExoPlayer? {
    exoPlayerInstance?.let { return it }
    return try {
      AppLogger.log("Lazily initializing Media3 ExoPlayer...")
      val loadControl =
        DefaultLoadControl.Builder()
          .setBufferDurationsMs(
            /* minBufferMs = */ 5_000,
            /* maxBufferMs = */ 20_000,
            /* bufferForPlaybackMs = */ 1_200,
            /* bufferForPlaybackAfterRebufferMs = */ 2_500,
          )
          .build()

      ExoPlayer.Builder(appContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setLoadControl(loadControl)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()
        .apply {
          playWhenReady = true
          addListener(playerListener)
          exoPlayerInstance = this
          AppLogger.log("ExoPlayer initialized successfully.")
        }
    } catch (t: Throwable) {
      AppLogger.logError("ExoPlayer initialization", t)
      _status.value = PlaybackStatus.Error(t.message ?: "ExoPlayer init failed")
      null
    }
  }

  private val _status = MutableStateFlow<PlaybackStatus>(PlaybackStatus.Idle)
  val status: StateFlow<PlaybackStatus> = _status.asStateFlow()

  private var currentChannel: Channel? = null
  private var extractionJob: Job? = null
  private var reconnectJob: Job? = null
  private var reconnectAttempt = 0

  private val playerListener =
    object : Player.Listener {
      override fun onPlaybackStateChanged(playbackState: Int) {
        try {
          when (playbackState) {
            Player.STATE_BUFFERING -> {
              AppLogger.log("ExoPlayer state: BUFFERING")
              if (_status.value !is PlaybackStatus.Reconnecting &&
                _status.value !is PlaybackStatus.Extracting
              ) {
                _status.value = PlaybackStatus.Buffering
              }
            }
            Player.STATE_READY -> {
              AppLogger.log("ExoPlayer state: READY")
              if (exoPlayerInstance?.playWhenReady == true) {
                reconnectAttempt = 0
                _status.value = PlaybackStatus.Playing
              }
            }
            Player.STATE_ENDED -> {
              AppLogger.log("ExoPlayer state: ENDED unexpectedly -> reconnecting")
              scheduleReconnect("Stream ended unexpectedly")
            }
            Player.STATE_IDLE -> Unit
          }
        } catch (t: Throwable) {
          AppLogger.logError("onPlaybackStateChanged", t)
        }
      }

      override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) {
          AppLogger.log("ExoPlayer playing live stream.")
          reconnectAttempt = 0
          _status.value = PlaybackStatus.Playing
        }
      }

      override fun onPlayerError(error: PlaybackException) {
        try {
          AppLogger.logError("ExoPlayer Error (${error.errorCodeName})", error)
          currentChannel?.let { extractor.invalidateCache(it.id) }
          scheduleReconnect(error.localizedMessage ?: "Playback interrupted")
        } catch (t: Throwable) {
          AppLogger.logError("onPlayerError handler", t)
        }
      }
    }

  fun playChannel(channel: Channel, forceExtract: Boolean = false) {
    try {
      extractionJob?.cancel()
      reconnectJob?.cancel()
      reconnectAttempt = 0
      currentChannel = channel
      extractAndPlay(channel, forceExtract = forceExtract)
    } catch (t: Throwable) {
      AppLogger.logError("playChannel(${channel.nameEn})", t)
      _status.value = PlaybackStatus.Error(t.message ?: "Playback error")
    }
  }

  fun retryCurrent() {
    val channel = currentChannel ?: return
    try {
      AppLogger.log("Manual retry triggered for ${channel.nameEn}")
      extractionJob?.cancel()
      reconnectJob?.cancel()
      reconnectAttempt = 0
      extractAndPlay(channel, forceExtract = true)
    } catch (t: Throwable) {
      AppLogger.logError("retryCurrent", t)
    }
  }

  fun togglePlayPause() {
    val activePlayer = exoPlayerInstance ?: return
    try {
      if (activePlayer.isPlaying) {
        activePlayer.pause()
        AppLogger.log("ExoPlayer paused by user")
      } else {
        if (activePlayer.playbackState == Player.STATE_IDLE || activePlayer.playbackState == Player.STATE_ENDED) {
          retryCurrent()
        } else {
          activePlayer.play()
          AppLogger.log("ExoPlayer resumed by user")
        }
      }
    } catch (t: Throwable) {
      AppLogger.logError("togglePlayPause", t)
    }
  }

  fun pausePlayer() {
    try {
      exoPlayerInstance?.pause()
    } catch (t: Throwable) {
      AppLogger.logError("pausePlayer", t)
    }
  }

  private fun extractAndPlay(channel: Channel, forceExtract: Boolean) {
    _status.value = PlaybackStatus.Extracting
    try {
      exoPlayerInstance?.stop()
      exoPlayerInstance?.clearMediaItems()
    } catch (t: Throwable) {
      AppLogger.logError("player.stop/clearMediaItems", t)
    }

    extractionJob =
      scope.launch {
        try {
          val extracted = extractor.extractLiveStream(channel, forceRefresh = forceExtract)
          if (currentChannel?.id != channel.id) return@launch

          extracted
            .onSuccess { result ->
              onStreamMetadataExtracted(channel.id, result.streamTitle, result.avatarUrl)
              startStreamInternal(result.hlsUrl)
            }
            .onFailure { err ->
              val msg = err.localizedMessage ?: "Stream extraction failed"
              AppLogger.log("Extraction failed for ${channel.nameEn}: $msg")
              if (channel.streamUrl.isNotBlank() && !forceExtract) {
                AppLogger.log("Trying playlist fallback stream_url for ${channel.nameEn}")
                startStreamInternal(channel.streamUrl)
              } else {
                _status.value = PlaybackStatus.Error(msg)
                onPlaybackErrorToast("تعذر تشغيل ${channel.nameAr}: $msg")
              }
            }
        } catch (t: Throwable) {
          AppLogger.logError("extractAndPlay(${channel.nameEn})", t)
          _status.value = PlaybackStatus.Error(t.message ?: "Extraction failure")
        }
      }
  }

  private fun startStreamInternal(streamUrl: String) {
    val activePlayer = getOrCreatePlayer()
    if (activePlayer == null) {
      _status.value = PlaybackStatus.Error("ExoPlayer unavailable")
      return
    }
    try {
      AppLogger.log("ExoPlayer preparing HLS stream: ${streamUrl.take(90)}...")
      _status.value = PlaybackStatus.Buffering
      val mediaItem =
        MediaItem.Builder()
          .setUri(streamUrl)
          .setMimeType(MimeTypes.APPLICATION_M3U8)
          .setLiveConfiguration(
            MediaItem.LiveConfiguration.Builder()
              .setTargetOffsetMs(4_000L)
              .build()
          )
          .build()

      val source = hlsMediaSourceFactory.createMediaSource(mediaItem)
      activePlayer.setMediaSource(source)
      activePlayer.prepare()
      activePlayer.playWhenReady = true
      activePlayer.play()
    } catch (t: Throwable) {
      AppLogger.logError("startStreamInternal", t)
      scheduleReconnect(t.message ?: "Failed to prepare HLS stream")
    }
  }

  private fun scheduleReconnect(reason: String) {
    val channel = currentChannel ?: return

    if (reconnectAttempt >= AppConstants.RECONNECT_MAX_ATTEMPTS) {
      AppLogger.log("Max reconnect attempts reached for ${channel.nameEn}: $reason")
      _status.value = PlaybackStatus.Error(reason)
      onPlaybackErrorToast("انقطع البث لقناة ${channel.nameAr}")
      return
    }

    reconnectAttempt += 1
    val attempt = reconnectAttempt
    _status.value = PlaybackStatus.Reconnecting(attempt, AppConstants.RECONNECT_MAX_ATTEMPTS)

    reconnectJob?.cancel()
    reconnectJob =
      scope.launch {
        try {
          val backoffMs = AppConstants.RECONNECT_BASE_DELAY_MS * (1L shl (attempt - 1).coerceAtMost(4))
          AppLogger.log("Scheduling reconnect #$attempt/${AppConstants.RECONNECT_MAX_ATTEMPTS} in ${backoffMs}ms ($reason)")
          delay(backoffMs)
          if (currentChannel?.id == channel.id) {
            extractAndPlay(channel, forceExtract = true)
          }
        } catch (t: Throwable) {
          AppLogger.logError("scheduleReconnect coroutine", t)
        }
      }
  }

  fun release() {
    try {
      extractionJob?.cancel()
      reconnectJob?.cancel()
      exoPlayerInstance?.removeListener(playerListener)
      exoPlayerInstance?.release()
      exoPlayerInstance = null
      AppLogger.log("ExoPlayer released.")
    } catch (t: Throwable) {
      AppLogger.logError("MubasherPlayerManager.release", t)
    }
  }
}
