package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.config.AppConstants
import com.example.data.PlaylistRepository
import com.example.model.Channel
import com.example.model.ChannelEpg
import com.example.player.MubasherPlayerManager
import com.example.player.PlaybackStatus
import com.example.util.AppLogger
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
  val isOverlayVisible: Boolean = false,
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

  private val repository = PlaylistRepository(application)

  val playerManager =
    MubasherPlayerManager(
      context = application,
      scope = viewModelScope,
      onStreamMetadataExtracted = { channelId, title, avatarUrl ->
        handleExtractedMetadata(channelId, title, avatarUrl)
      },
      onExhaustedRetries = { refreshPlaylist(silent = true) },
    )

  private val _uiState = MutableStateFlow(MubasherUiState())
  val uiState: StateFlow<MubasherUiState> = _uiState.asStateFlow()

  private var overlayAutoHideJob: Job? = null
  private var zapBannerAutoHideJob: Job? = null

  init {
    observePlayerStatus()
    bootstrapChannels()
  }

  private fun observePlayerStatus() {
    viewModelScope.launch {
      playerManager.status.collect { status ->
        _uiState.update { it.copy(playbackStatus = status) }
      }
    }
  }

  private fun handleExtractedMetadata(
    channelId: String,
    title: String?,
    avatarUrl: String?,
  ) {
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
  }

  private fun bootstrapChannels() {
    viewModelScope.launch {
      try {
        AppLogger.log("Bootstrapping Mubasher TV channel list...")
        val cached = repository.loadCachedOrBundledPlaylist()
        if (cached.channels.isNotEmpty()) {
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
            )
          }
          AppLogger.log("Auto-playing channel #1: ${enriched[0].nameEn}")
          playerManager.playChannel(enriched[0])
        } else {
          AppLogger.log("WARNING: Loaded playlist has 0 channels")
        }

        refreshPlaylist(silent = true)
      } catch (t: Throwable) {
        AppLogger.logError("bootstrapChannels", t)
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

  fun selectChannel(index: Int) {
    val channels = _uiState.value.channels
    if (index !in channels.indices) return
    val channel = channels[index]
    AppLogger.log("Switching to channel #${channel.number}: ${channel.nameEn}")
    _uiState.update {
      it.copy(
        currentIndex = index,
        isZapBannerVisible = !it.isOverlayVisible,
      )
    }
    playerManager.playChannel(channel)
    if (_uiState.value.isOverlayVisible) {
      resetOverlayAutoHide()
    } else {
      scheduleZapBannerHide()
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
        _uiState.update { it.copy(isOverlayVisible = false) }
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
    playerManager.retryCurrent()
    if (_uiState.value.isOverlayVisible) resetOverlayAutoHide()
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
