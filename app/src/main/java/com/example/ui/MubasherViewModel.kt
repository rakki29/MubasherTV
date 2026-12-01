package com.example.ui

import android.app.Application
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.config.AppConstants
import com.example.data.PlaylistRepository
import com.example.model.Channel
import com.example.model.ChannelEpg
import com.example.player.MubasherPlayerManager
import com.example.player.PlaybackStatus
import com.example.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ProgramFocusTab {
  CURRENT,
  NEXT,
}

data class MubasherUiState(
  val channels: List<Channel> = emptyList(),
  val currentIndex: Int = 0,
  val epgMap: Map<String, ChannelEpg> = emptyMap(),
  val extractedTitles: Map<String, String> = emptyMap(),
  val playbackStatus: PlaybackStatus = PlaybackStatus.Idle,
  val isOverlayVisible: Boolean = true,
  val isZapBannerVisible: Boolean = false,
  val isDebugLogVisible: Boolean = false,
  val isRefreshingPlaylist: Boolean = false,
  val isZoomFill: Boolean = false,
  val focusedProgramTab: ProgramFocusTab = ProgramFocusTab.CURRENT,
  val focusTargetRequestId: Int = 0,
  val focusRequestTarget: OverlayFocusTarget = OverlayFocusTarget.CHANNEL_LIST,
  val lastUpdatedLabel: String = "",
  val statusBannerMessage: String? = null,
) {
  val currentChannel: Channel?
    get() = channels.getOrNull(currentIndex)

  val currentChannelEpg: ChannelEpg?
    get() = currentChannel?.let { epgMap[it.epgId] ?: epgMap[it.id] }

  fun resolvedProgramTitle(channel: Channel): String {
    val epgTitle = (epgMap[channel.epgId] ?: epgMap[channel.id])?.current?.title
    return epgTitle
      ?: extractedTitles[channel.id]
      ?: "البث الإخباري المباشر • ${channel.nameEn}"
  }
}

enum class OverlayFocusTarget {
  CHANNEL_LIST,
  CURRENT_PROGRAM,
  NEXT_PROGRAM,
  TOP_BAR,
}

class MubasherViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val repository = PlaylistRepository(appContext)

  val playerManager =
    MubasherPlayerManager(
      context = appContext,
      scope = viewModelScope,
      onStreamMetadataExtracted = { channelId, title, avatarUrl ->
        handleExtractedMetadata(channelId, title, avatarUrl)
      },
      onPlaybackErrorToast = { message ->
        showSafeToast(message)
      },
    )

  private val _uiState = MutableStateFlow(MubasherUiState())
  val uiState: StateFlow<MubasherUiState> = _uiState.asStateFlow()

  private var overlayAutoHideJob: Job? = null
  private var zapBannerAutoHideJob: Job? = null

  init {
    try {
      observePlayerStatus()
      loadLocalChannelsOnly()
    } catch (t: Throwable) {
      AppLogger.logError("MubasherViewModel.init", t)
    }
  }

  private fun observePlayerStatus() {
    viewModelScope.launch {
      try {
        playerManager.status.collect { status ->
          _uiState.update { it.copy(playbackStatus = status) }
        }
      } catch (t: Throwable) {
        AppLogger.logError("observePlayerStatus", t)
      }
    }
  }

  private fun showSafeToast(message: String) {
    viewModelScope.launch(Dispatchers.Main) {
      try {
        Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
      } catch (t: Throwable) {
        AppLogger.logError("showSafeToast", t)
      }
    }
  }

  private fun handleExtractedMetadata(
    channelId: String,
    title: String?,
    avatarUrl: String?,
  ) {
    try {
      _uiState.update { state ->
        val updatedTitles =
          if (!title.isNullOrBlank()) state.extractedTitles + (channelId to title)
          else state.extractedTitles

        val updatedChannels =
          if (!avatarUrl.isNullOrBlank()) {
            state.channels.map { ch ->
              if (ch.id == channelId) ch.copy(logoUrl = avatarUrl, status = "online")
              else ch
            }
          } else {
            state.channels.map { ch ->
              if (ch.id == channelId) ch.copy(status = "online") else ch
            }
          }

        state.copy(
          channels = updatedChannels,
          extractedTitles = updatedTitles,
        )
      }
    } catch (t: Throwable) {
      AppLogger.logError("handleExtractedMetadata", t)
    }
  }

  /**
   * Offline-first instant startup: loads local/cached playlist only.
   * Does NOT perform network requests or NewPipe stream extraction until user action.
   */
  private fun loadLocalChannelsOnly() {
    viewModelScope.launch {
      try {
        AppLogger.log("Offline-first startup: loading local channel list...")
        val cached = repository.loadCachedOrBundledPlaylist()
        val enriched =
          cached.channels.map { ch ->
            val cachedAvatar = playerManager.extractor.getCachedAvatar(ch.id)
            if (!cachedAvatar.isNullOrBlank()) ch.copy(logoUrl = cachedAvatar) else ch
          }
        _uiState.update {
          it.copy(
            channels = enriched,
            currentIndex = 0,
            lastUpdatedLabel = cached.updatedAt,
            isOverlayVisible = true,
            statusBannerMessage = "اختر قناة لبدء البث المباشر",
          )
        }
        AppLogger.log("UI ready with ${enriched.size} local channels (lazy stream mode).")
      } catch (t: Throwable) {
        AppLogger.logError("loadLocalChannelsOnly", t)
      }
    }
  }

  fun refreshPlaylist(silent: Boolean = false) {
    viewModelScope.launch {
      try {
        _uiState.update { it.copy(isRefreshingPlaylist = true, statusBannerMessage = null) }
        val result = repository.fetchRemotePlaylist()
        result
          .onSuccess { remote ->
            val previousId = _uiState.value.currentChannel?.id
            val newIndex =
              remote.channels.indexOfFirst { it.id == previousId }.takeIf { it >= 0 } ?: 0
            val enriched =
              remote.channels.map { ch ->
                val cachedAvatar = playerManager.extractor.getCachedAvatar(ch.id)
                if (!cachedAvatar.isNullOrBlank()) ch.copy(logoUrl = cachedAvatar) else ch
              }

            _uiState.update {
              it.copy(
                channels = enriched,
                currentIndex = newIndex,
                lastUpdatedLabel = remote.updatedAt,
                isRefreshingPlaylist = false,
                statusBannerMessage = if (silent) null else "تم تحديث قائمة القنوات",
              )
            }

            val epg = repository.fetchEpg(remote.epgUrl)
            if (epg.isNotEmpty()) {
              _uiState.update { it.copy(epgMap = epg) }
            }
          }
          .onFailure {
            val epg = repository.fetchEpg("")
            _uiState.update {
              it.copy(
                isRefreshingPlaylist = false,
                epgMap = if (epg.isNotEmpty()) epg else it.epgMap,
                statusBannerMessage =
                  if (silent) null else "يتم استخدام القائمة المحلية والاستخراج المباشر",
              )
            }
          }
      } catch (t: Throwable) {
        AppLogger.logError("refreshPlaylist", t)
        _uiState.update { it.copy(isRefreshingPlaylist = false) }
      }
    }
  }

  /**
   * Manual lazy loading: stream extraction only triggers when the user explicitly selects a channel.
   */
  fun selectChannel(index: Int) {
    try {
      val channels = _uiState.value.channels
      if (index !in channels.indices) return
      val channel = channels[index]
      AppLogger.log("User selected channel #${channel.number}: ${channel.nameEn}")
      _uiState.update {
        it.copy(
          currentIndex = index,
          isZapBannerVisible = !it.isOverlayVisible,
          statusBannerMessage = null,
        )
      }
      playerManager.playChannel(channel)
      if (_uiState.value.isOverlayVisible) {
        resetOverlayAutoHide()
      } else {
        scheduleZapBannerHide()
      }
    } catch (t: Throwable) {
      AppLogger.logError("selectChannel($index)", t)
    }
  }

  fun nextChannel() {
    val channels = _uiState.value.channels
    if (channels.isEmpty()) return
    val next = (_uiState.value.currentIndex + 1) % channels.size
    selectChannel(next)
  }

  fun previousChannel() {
    val channels = _uiState.value.channels
    if (channels.isEmpty()) return
    val prev =
      if (_uiState.value.currentIndex - 1 < 0) channels.lastIndex
      else _uiState.value.currentIndex - 1
    selectChannel(prev)
  }

  fun toggleOverlay() {
    if (_uiState.value.isOverlayVisible) hideOverlay() else showOverlay(OverlayFocusTarget.CHANNEL_LIST)
  }

  fun showOverlay(target: OverlayFocusTarget = OverlayFocusTarget.CHANNEL_LIST) {
    zapBannerAutoHideJob?.cancel()
    _uiState.update {
      it.copy(
        isOverlayVisible = true,
        isZapBannerVisible = false,
        focusRequestTarget = target,
        focusTargetRequestId = it.focusTargetRequestId + 1,
        focusedProgramTab =
          when (target) {
            OverlayFocusTarget.NEXT_PROGRAM -> ProgramFocusTab.NEXT
            OverlayFocusTarget.CURRENT_PROGRAM -> ProgramFocusTab.CURRENT
            else -> it.focusedProgramTab
          },
      )
    }
    resetOverlayAutoHide()
  }

  fun openInfoCurrentProgram() {
    showOverlay(OverlayFocusTarget.CURRENT_PROGRAM)
  }

  fun openInfoNextProgram() {
    showOverlay(OverlayFocusTarget.NEXT_PROGRAM)
  }

  fun setFocusedProgramTab(tab: ProgramFocusTab) {
    _uiState.update { it.copy(focusedProgramTab = tab) }
    resetOverlayAutoHide()
  }

  fun hideOverlay() {
    overlayAutoHideJob?.cancel()
    _uiState.update { it.copy(isOverlayVisible = false) }
  }

  fun toggleDebugLog() {
    _uiState.update { state ->
      val next = !state.isDebugLogVisible
      AppLogger.log(if (next) "Debug Log Console opened" else "Debug Log Console closed")
      state.copy(isDebugLogVisible = next)
    }
  }

  fun hideDebugLog() {
    _uiState.update { it.copy(isDebugLogVisible = false) }
  }

  fun resetOverlayAutoHide() {
    overlayAutoHideJob?.cancel()
    overlayAutoHideJob =
      viewModelScope.launch {
        delay(AppConstants.OVERLAY_AUTO_HIDE_MS)
        if (_uiState.value.playbackStatus is PlaybackStatus.Playing) {
          _uiState.update { it.copy(isOverlayVisible = false) }
        }
      }
  }

  private fun scheduleZapBannerHide() {
    zapBannerAutoHideJob?.cancel()
    zapBannerAutoHideJob =
      viewModelScope.launch {
        delay(AppConstants.ZAP_BANNER_HIDE_MS)
        _uiState.update { it.copy(isZapBannerVisible = false) }
      }
  }

  fun retryCurrentChannel() {
    try {
      val current = _uiState.value.currentChannel
      if (current != null) {
        playerManager.playChannel(current, forceExtract = true)
      }
      if (_uiState.value.isOverlayVisible) resetOverlayAutoHide()
    } catch (t: Throwable) {
      AppLogger.logError("retryCurrentChannel", t)
    }
  }

  fun toggleAspectRatio() {
    _uiState.update { it.copy(isZoomFill = !it.isZoomFill) }
    if (_uiState.value.isOverlayVisible) resetOverlayAutoHide()
  }

  override fun onCleared() {
    super.onCleared()
    playerManager.release()
  }
}
