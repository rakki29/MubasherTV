package com.example.ui

import android.app.Application
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.config.AppConstants
import com.example.data.PlaylistRepository
import com.example.model.Channel
import com.example.model.ChannelEpg
import com.example.model.MediaTrackOption
import com.example.model.StreamTelemetry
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

enum class OsdDialog {
  NONE,
  AUDIO,
  SUBTITLES,
  STREAM_INFO,
}

enum class OsdFocusTarget {
  NONE,
  SIDEBAR_ACTIVE_CHANNEL,
  BOTTOM_BAR_PLAY_PAUSE,
}

data class MubasherUiState(
  val channels: List<Channel> = emptyList(),
  val currentIndex: Int = 0,
  val favoriteIds: Set<String> = emptySet(),
  val showFavoritesOnly: Boolean = false,
  val epgMap: Map<String, ChannelEpg> = emptyMap(),
  val playbackStatus: PlaybackStatus = PlaybackStatus.Idle,
  val isPlaying: Boolean = false,
  val audioTracks: List<MediaTrackOption> = emptyList(),
  val subtitleTracks: List<MediaTrackOption> = emptyList(),
  val telemetry: StreamTelemetry = StreamTelemetry(),
  val isSidebarVisible: Boolean = false,
  val isBottomBarVisible: Boolean = true,
  val activeDialog: OsdDialog = OsdDialog.NONE,
  val isDebugLogVisible: Boolean = false,
  val isRefreshingPlaylist: Boolean = false,
  val isZoomFill: Boolean = false,
  val focusRequestTarget: OsdFocusTarget = OsdFocusTarget.NONE,
  val focusRequestId: Int = 0,
  val lastUpdatedLabel: String = "",
) {
  val currentChannel: Channel?
    get() = channels.getOrNull(currentIndex)

  val sidebarChannels: List<Channel>
    get() =
      if (showFavoritesOnly) channels.filter { it.id in favoriteIds }
      else channels

  val isCurrentFavorite: Boolean
    get() = currentChannel?.id in favoriteIds
}

class MubasherViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val repository = PlaylistRepository(appContext)

  val playerManager =
    MubasherPlayerManager(
      context = appContext,
      scope = viewModelScope,
      onPlaybackErrorToast = { message -> showSafeToast(message) },
    )

  private val _uiState = MutableStateFlow(MubasherUiState())
  val uiState: StateFlow<MubasherUiState> = _uiState.asStateFlow()

  private var bottomBarHideJob: Job? = null
  private var sidebarHideJob: Job? = null

  init {
    try {
      observePlayerState()
      initializeOfflineFirstAndStart()
    } catch (t: Throwable) {
      AppLogger.logError("MubasherViewModel.init", t)
    }
  }

  private fun observePlayerState() {
    viewModelScope.launch {
      try {
        playerManager.status.collect { status ->
          _uiState.update { it.copy(playbackStatus = status) }
        }
      } catch (t: Throwable) {
        AppLogger.logError("observePlayerState.status", t)
      }
    }
    viewModelScope.launch {
      try {
        playerManager.isPlaying.collect { playing ->
          _uiState.update { it.copy(isPlaying = playing) }
        }
      } catch (t: Throwable) {
        AppLogger.logError("observePlayerState.isPlaying", t)
      }
    }
    viewModelScope.launch {
      try {
        playerManager.audioTracks.collect { tracks ->
          _uiState.update { it.copy(audioTracks = tracks) }
        }
      } catch (t: Throwable) {
        AppLogger.logError("observePlayerState.audioTracks", t)
      }
    }
    viewModelScope.launch {
      try {
        playerManager.subtitleTracks.collect { tracks ->
          _uiState.update { it.copy(subtitleTracks = tracks) }
        }
      } catch (t: Throwable) {
        AppLogger.logError("observePlayerState.subtitleTracks", t)
      }
    }
    viewModelScope.launch {
      try {
        playerManager.telemetry.collect { telemetry ->
          _uiState.update { it.copy(telemetry = telemetry) }
        }
      } catch (t: Throwable) {
        AppLogger.logError("observePlayerState.telemetry", t)
      }
    }
  }

  private fun initializeOfflineFirstAndStart() {
    viewModelScope.launch {
      try {
        val loaded = repository.loadCachedOrBundledPlaylist()
        val favorites = repository.getFavoriteChannelIds()
        val lastChannelId = repository.getLastChannelId()
        val initialIndex =
          loaded.channels.indexOfFirst { it.id == lastChannelId }.takeIf { it >= 0 } ?: 0

        _uiState.update {
          it.copy(
            channels = loaded.channels,
            currentIndex = initialIndex,
            favoriteIds = favorites,
            lastUpdatedLabel = loaded.updatedAt,
            isBottomBarVisible = true,
            isSidebarVisible = false,
          )
        }

        val startChannel = loaded.channels.getOrNull(initialIndex)
        if (startChannel != null) {
          playerManager.playChannel(startChannel)
          scheduleBottomBarAutoHide()
        }

        // Non-blocking background sync of remote playlist / EPG
        refreshPlaylist(silent = true)
      } catch (t: Throwable) {
        AppLogger.logError("initializeOfflineFirstAndStart", t)
      }
    }
  }

  fun resolvedEpg(channel: Channel): ChannelEpg {
    val xmlEpg = _uiState.value.epgMap[channel.epgId] ?: _uiState.value.epgMap[channel.id]
    return xmlEpg ?: repository.buildHourlyFallbackEpg(channel)
  }

  fun refreshPlaylist(silent: Boolean = false) {
    viewModelScope.launch {
      try {
        if (!silent) {
          _uiState.update { it.copy(isRefreshingPlaylist = true) }
        }
        val result = repository.fetchRemotePlaylist()
        result
          .onSuccess { remote ->
            val currentId = _uiState.value.currentChannel?.id
            val newIndex =
              remote.channels.indexOfFirst { it.id == currentId }.takeIf { it >= 0 } ?: 0
            _uiState.update {
              it.copy(
                channels = remote.channels,
                currentIndex = newIndex,
                lastUpdatedLabel = remote.updatedAt,
                isRefreshingPlaylist = false,
              )
            }
            if (!silent) showSafeToast("تم تحديث قائمة القنوات")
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
              )
            }
            if (!silent) showSafeToast("تم استخدام القائمة المدمجة المستقرة")
          }
      } catch (t: Throwable) {
        AppLogger.logError("refreshPlaylist", t)
        _uiState.update { it.copy(isRefreshingPlaylist = false) }
      }
    }
  }

  fun selectChannelById(channelId: String) {
    val index = _uiState.value.channels.indexOfFirst { it.id == channelId }
    if (index >= 0) {
      selectChannel(index, closeSidebar = true)
    }
  }

  fun selectChannel(index: Int, closeSidebar: Boolean = true) {
    try {
      val channels = _uiState.value.channels
      if (index !in channels.indices) return
      val channel = channels[index]
      repository.saveLastChannelId(channel.id)
      _uiState.update {
        it.copy(
          currentIndex = index,
          isSidebarVisible = if (closeSidebar) false else it.isSidebarVisible,
          isBottomBarVisible = true,
          activeDialog = OsdDialog.NONE,
          focusRequestTarget =
            if (closeSidebar) OsdFocusTarget.NONE else it.focusRequestTarget,
        )
      }
      playerManager.playChannel(channel)
      scheduleBottomBarAutoHide()
      if (!closeSidebar && _uiState.value.isSidebarVisible) {
        scheduleSidebarAutoHide()
      }
    } catch (t: Throwable) {
      AppLogger.logError("selectChannel($index)", t)
    }
  }

  fun nextChannel() {
    val channels = _uiState.value.channels
    if (channels.isEmpty()) return
    val next = (_uiState.value.currentIndex + 1) % channels.size
    selectChannel(next, closeSidebar = false)
  }

  fun previousChannel() {
    val channels = _uiState.value.channels
    if (channels.isEmpty()) return
    val prev =
      if (_uiState.value.currentIndex - 1 < 0) channels.lastIndex
      else _uiState.value.currentIndex - 1
    selectChannel(prev, closeSidebar = false)
  }

  fun openSidebar() {
    _uiState.update {
      it.copy(
        isSidebarVisible = true,
        isBottomBarVisible = true,
        activeDialog = OsdDialog.NONE,
        focusRequestTarget = OsdFocusTarget.SIDEBAR_ACTIVE_CHANNEL,
        focusRequestId = it.focusRequestId + 1,
      )
    }
    scheduleSidebarAutoHide()
    scheduleBottomBarAutoHide()
  }

  fun hideSidebar() {
    sidebarHideJob?.cancel()
    _uiState.update { it.copy(isSidebarVisible = false) }
  }

  fun openBottomBar(focusActions: Boolean = false) {
    _uiState.update {
      it.copy(
        isBottomBarVisible = true,
        focusRequestTarget =
          if (focusActions) OsdFocusTarget.BOTTOM_BAR_PLAY_PAUSE else OsdFocusTarget.NONE,
        focusRequestId = if (focusActions) it.focusRequestId + 1 else it.focusRequestId,
      )
    }
    scheduleBottomBarAutoHide()
  }

  fun toggleScreenOsd() {
    val state = _uiState.value
    if (state.isSidebarVisible || state.isBottomBarVisible) {
      hideAllOsds()
    } else {
      openSidebar()
    }
  }

  fun hideBottomBar() {
    bottomBarHideJob?.cancel()
    _uiState.update {
      it.copy(
        isBottomBarVisible = false,
        focusRequestTarget = OsdFocusTarget.NONE,
      )
    }
  }

  fun hideAllOsds() {
    sidebarHideJob?.cancel()
    bottomBarHideJob?.cancel()
    _uiState.update {
      it.copy(
        isSidebarVisible = false,
        isBottomBarVisible = false,
        activeDialog = OsdDialog.NONE,
        focusRequestTarget = OsdFocusTarget.NONE,
      )
    }
  }

  fun resetOsdTimers() {
    if (_uiState.value.isBottomBarVisible) scheduleBottomBarAutoHide()
    if (_uiState.value.isSidebarVisible) scheduleSidebarAutoHide()
  }

  private fun scheduleBottomBarAutoHide() {
    bottomBarHideJob?.cancel()
    bottomBarHideJob =
      viewModelScope.launch {
        delay(AppConstants.BOTTOM_BAR_AUTO_HIDE_MS)
        val s = _uiState.value
        if (s.activeDialog == OsdDialog.NONE && !s.isSidebarVisible && s.playbackStatus is PlaybackStatus.Playing) {
          _uiState.update {
            it.copy(
              isBottomBarVisible = false,
              focusRequestTarget = OsdFocusTarget.NONE,
            )
          }
        }
      }
  }

  private fun scheduleSidebarAutoHide() {
    sidebarHideJob?.cancel()
    sidebarHideJob =
      viewModelScope.launch {
        delay(AppConstants.SIDEBAR_AUTO_HIDE_MS)
        val s = _uiState.value
        if (s.activeDialog == OsdDialog.NONE && s.playbackStatus is PlaybackStatus.Playing) {
          _uiState.update { it.copy(isSidebarVisible = false) }
        }
      }
  }

  fun togglePlayPause() {
    playerManager.togglePlayPause()
    openBottomBar(focusActions = false)
  }

  fun toggleFavoriteCurrent() {
    val ch = _uiState.value.currentChannel ?: return
    val currentFavs = _uiState.value.favoriteIds
    val updated =
      if (ch.id in currentFavs) currentFavs - ch.id
      else currentFavs + ch.id
    repository.saveFavoriteChannelIds(updated)
    _uiState.update { it.copy(favoriteIds = updated) }
    val msg =
      if (ch.id in updated) "تمت إضافة ${ch.nameAr} إلى المفضلة"
      else "تمت إزالة ${ch.nameAr} من المفضلة"
    showSafeToast(msg)
    resetOsdTimers()
  }

  fun setShowFavoritesOnly(favoritesOnly: Boolean) {
    _uiState.update { it.copy(showFavoritesOnly = favoritesOnly) }
    resetOsdTimers()
  }

  fun openDialog(dialog: OsdDialog) {
    sidebarHideJob?.cancel()
    bottomBarHideJob?.cancel()
    _uiState.update { it.copy(activeDialog = dialog) }
  }

  fun closeDialog() {
    _uiState.update { it.copy(activeDialog = OsdDialog.NONE) }
    resetOsdTimers()
  }

  fun selectAudioTrack(option: MediaTrackOption) {
    playerManager.selectAudioTrack(option)
    closeDialog()
  }

  fun selectSubtitleTrack(option: MediaTrackOption) {
    playerManager.selectSubtitleTrack(option)
    closeDialog()
  }

  fun retryCurrentChannel() {
    playerManager.retryCurrent()
    openBottomBar(focusActions = false)
  }

  fun toggleAspectRatio() {
    _uiState.update { it.copy(isZoomFill = !it.isZoomFill) }
    resetOsdTimers()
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

  private fun showSafeToast(message: String) {
    viewModelScope.launch(Dispatchers.Main) {
      try {
        Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
      } catch (t: Throwable) {
        AppLogger.logError("showSafeToast", t)
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    playerManager.release()
  }
}
