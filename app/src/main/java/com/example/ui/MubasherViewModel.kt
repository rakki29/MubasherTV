package com.example.ui

import android.app.Application
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.App
import com.example.BuildConfig
import com.example.config.AppConstants
import com.example.data.PlaylistRepository
import com.example.i18n.AppLanguage
import com.example.i18n.AppStringsProvider
import com.example.model.Channel
import com.example.model.ChannelEpg
import com.example.model.DpadUpDownAction
import com.example.model.MediaTrackOption
import com.example.model.OkButtonAction
import com.example.model.PlaylistSource
import com.example.model.RemotePreferences
import com.example.model.StreamTelemetry
import com.example.model.VideoQualityOption
import com.example.network.DohProvider
import com.example.network.DynamicDohDns
import com.example.network.FranceTntSourcePriority
import com.example.network.NetworkPreferences
import com.example.network.NetworkProxyMode
import com.example.network.NetworkRuntimeConfig
import com.example.player.FranceTntStreamResolver
import com.example.player.MubasherPlayerManager
import com.example.player.PlaybackStatus
import com.example.ui.components.SettingsTab
import com.example.util.AppLogger
import com.example.util.AppUpdateChecker
import com.example.util.AppUpdateState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

enum class OsdDialog {
  NONE,
  QUALITY,
  AUDIO,
  SUBTITLES,
  STREAM_INFO,
}

enum class OsdFocusTarget {
  NONE,
  SIDEBAR_ACTIVE_CHANNEL,
  PLAYLIST_DRAWER_ACTIVE,
  BOTTOM_BAR_PLAY_PAUSE,
  EPG_SCREEN,
  SETTINGS_SCREEN,
}

object CategoryKeys {
  const val ALL = "__ALL__"
  const val FAVORITES = "__FAV__"
  const val NEWS = PlaylistRepository.CATEGORY_NEWS
  const val SNRT_MAROC = PlaylistRepository.CATEGORY_SNRT_MAROC
  const val FRANCE_TNT = PlaylistRepository.CATEGORY_FRANCE_TNT

  fun normalize(raw: String): String = PlaylistRepository.normalizeCategoryKey(raw)
}

data class MubasherUiState(
  val language: AppLanguage = AppLanguage.ENGLISH,
  val remotePreferences: RemotePreferences = RemotePreferences(),
  val networkPreferences: NetworkPreferences = NetworkPreferences(),
  val playlistSources: List<PlaylistSource> = emptyList(),
  val activePlaylistId: String = AppConstants.DEFAULT_PLAYLIST_ID,
  val activePlaylistUrl: String = AppConstants.DEFAULT_PLAYLIST_URL,
  val selectedCategory: String = CategoryKeys.ALL,
  val channels: List<Channel> = PlaylistRepository.INSTANT_FALLBACK_CHANNELS,
  val currentIndex: Int = 0,
  val favoriteIds: Set<String> = emptySet(),
  val epgMap: Map<String, ChannelEpg> = emptyMap(),
  val currentChannelEpg: ChannelEpg? = null,
  val playbackStatus: PlaybackStatus = PlaybackStatus.Buffering,
  val isPlaying: Boolean = false,
  val playerReadyTick: Int = 0,
  val videoQualities: List<VideoQualityOption> = emptyList(),
  val audioTracks: List<MediaTrackOption> = emptyList(),
  val subtitleTracks: List<MediaTrackOption> = emptyList(),
  val telemetry: StreamTelemetry = StreamTelemetry(),
  val isSidebarVisible: Boolean = false,
  val isPlaylistDrawerVisible: Boolean = false,
  val isBottomBarVisible: Boolean = true,
  val isEpgScreenVisible: Boolean = false,
  val isSettingsVisible: Boolean = false,
  val settingsInitialTab: SettingsTab = SettingsTab.LANGUAGE,
  val editingSettingsChannel: Channel? = null,
  val activeDialog: OsdDialog = OsdDialog.NONE,
  val isExitConfirmVisible: Boolean = false,
  val isDebugLogVisible: Boolean = false,
  val isRefreshingPlaylist: Boolean = false,
  val isZoomFill: Boolean = false,
  val appUpdateState: AppUpdateState = AppUpdateState.Idle,
  val focusRequestTarget: OsdFocusTarget = OsdFocusTarget.NONE,
  val focusRequestId: Int = 0,
) {
  val currentChannel: Channel?
    get() = channels.getOrNull(currentIndex)

  val isCurrentFavorite: Boolean
    get() = currentChannel?.id in favoriteIds

  val availableCategories: List<String>
    get() {
      val groups =
        channels
          .map { CategoryKeys.normalize(it.category) }
          .filter { it.isNotEmpty() }
          .distinctBy { it.lowercase() }
      return listOf(CategoryKeys.ALL, CategoryKeys.FAVORITES) + groups
    }

  val sidebarChannels: List<Channel>
    get() =
      when {
        selectedCategory == CategoryKeys.ALL -> channels
        selectedCategory == CategoryKeys.FAVORITES -> channels.filter { it.id in favoriteIds }
        else ->
          channels.filter {
            CategoryKeys.normalize(it.category).equals(selectedCategory, ignoreCase = true)
          }
      }
}

class MubasherViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val repository = PlaylistRepository(appContext)
  private val generatedEpgCache = mutableMapOf<String, ChannelEpg>()

  val playerManager =
    MubasherPlayerManager(
      context = appContext,
      scope = viewModelScope,
      onPlaybackErrorToast = { message -> showSafeToast(message) },
      onSnrtSourceDiscovered = { channelId, discoveredBaseUrl ->
        handleDiscoveredSnrtSource(channelId, discoveredBaseUrl)
      },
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
          if (status is PlaybackStatus.Error) {
            bottomBarHideJob?.cancel()
          }
          _uiState.update { st ->
            val dismissBottomBar =
              status is PlaybackStatus.Error &&
                !st.isSettingsVisible &&
                !st.isEpgScreenVisible &&
                !st.isSidebarVisible &&
                st.activeDialog == OsdDialog.NONE
            st.copy(
              playbackStatus = status,
              isBottomBarVisible = if (dismissBottomBar) false else st.isBottomBarVisible,
              focusRequestTarget =
                if (dismissBottomBar && st.focusRequestTarget == OsdFocusTarget.BOTTOM_BAR_PLAY_PAUSE) {
                  OsdFocusTarget.NONE
                } else {
                  st.focusRequestTarget
                },
            )
          }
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
        playerManager.videoQualities.collect { qualities ->
          _uiState.update { it.copy(videoQualities = qualities) }
        }
      } catch (t: Throwable) {
        AppLogger.logError("observePlayerState.videoQualities", t)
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
    viewModelScope.launch {
      try {
        playerManager.playerReadyTick.collect { tick ->
          _uiState.update { it.copy(playerReadyTick = tick) }
        }
      } catch (t: Throwable) {
        AppLogger.logError("observePlayerState.playerReadyTick", t)
      }
    }
  }

  private fun initializeOfflineFirstAndStart() {
    viewModelScope.launch {
      try {
        // Run ALL SharedPreferences, bundled JSON parsing, and OkHttp client initialization off Main thread
        val (snapshot, restoredCategory, initialIndex, initialEpg) =
          withContext(Dispatchers.IO) {
            App.sharedClient(appContext)
            val snap = repository.loadStartupSnapshot()
            val groups =
              snap.playlistData.channels
                .map { CategoryKeys.normalize(it.category) }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
            val availableCats = listOf(CategoryKeys.ALL, CategoryKeys.FAVORITES) + groups
            val restoredCat = resolveRestoredCategory(snap.selectedCategory, availableCats)
            val idx =
              snap.playlistData.channels.indexOfFirst { it.id == snap.lastChannelId }
                .takeIf { it >= 0 } ?: 0
            val ch = snap.playlistData.channels.getOrNull(idx)
            val epg = ch?.let { computeChannelEpg(it, emptyMap(), snap.language) }
            QuadTuple(snap, restoredCat, idx, epg)
          }

        _uiState.update {
          it.copy(
            language = snapshot.language,
            remotePreferences = snapshot.remotePreferences,
            networkPreferences = snapshot.networkPreferences,
            playlistSources = snapshot.playlistSources,
            activePlaylistId = snapshot.activeSource.id,
            activePlaylistUrl = snapshot.activeSource.url,
            selectedCategory = restoredCategory,
            channels = snapshot.playlistData.channels,
            currentIndex = initialIndex,
            currentChannelEpg = initialEpg,
            favoriteIds = snapshot.favorites,
            isBottomBarVisible = true,
            isSidebarVisible = false,
            isPlaylistDrawerVisible = false,
          )
        }

        // Yield one frame so Frame 0/1 paints cleanly before ExoPlayer allocates codecs
        yield()

        val startChannel = snapshot.playlistData.channels.getOrNull(initialIndex)
        if (startChannel != null) {
          playerManager.playChannel(startChannel)
          scheduleBottomBarAutoHide()
        }

        // Let the player acquire buffer & first video frame before syncing remote Gist M3U
        delay(650L)
        refreshPlaylist(silent = true)

        delay(3500L)
        checkForUpdates(silent = true)
      } catch (t: Throwable) {
        AppLogger.logError("initializeOfflineFirstAndStart", t)
      }
    }
  }

  private data class QuadTuple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

  private fun computeChannelEpg(
    channel: Channel,
    epgMap: Map<String, ChannelEpg>,
    language: AppLanguage,
  ): ChannelEpg {
    val xmlEpg = PlaylistRepository.findEpgForChannel(channel, epgMap)
    if (xmlEpg != null) return xmlEpg
    val cacheKey = "${channel.id}:${channel.programTitle}:${language.code}"
    return generatedEpgCache.getOrPut(cacheKey) {
      repository.buildHourlyScheduleEpg(channel, language)
    }
  }

  fun fastProgramTitle(channel: Channel, fallback: String): String {
    val xmlEpg = PlaylistRepository.findEpgForChannel(channel, _uiState.value.epgMap)
    return xmlEpg?.current?.title ?: channel.programTitle.ifBlank { fallback }
  }

  fun resolvedEpg(channel: Channel): ChannelEpg {
    val s = _uiState.value
    return computeChannelEpg(channel, s.epgMap, s.language)
  }

  fun refreshPlaylist(silent: Boolean = false) {
    viewModelScope.launch {
      try {
        val lang = _uiState.value.language
        val strings = AppStringsProvider.forLanguage(lang)
        val activeSource = withContext(Dispatchers.IO) { repository.getActivePlaylistSource(lang) }

        if (!silent) {
          _uiState.update { it.copy(isRefreshingPlaylist = true) }
        }

        val result = repository.fetchPlaylist(activeSource)
        result
          .onSuccess { remote ->
            val currentId = _uiState.value.currentChannel?.id
            val newIndex =
              remote.channels.indexOfFirst { it.id == currentId }.takeIf { it >= 0 } ?: 0
            val previousUrl = _uiState.value.currentChannel?.streamUrl
            val newChannel = remote.channels.getOrNull(newIndex)
            val allSources = withContext(Dispatchers.IO) { repository.getAllPlaylistSources(lang) }
            val currentEpg = newChannel?.let { computeChannelEpg(it, _uiState.value.epgMap, lang) }

            _uiState.update {
              it.copy(
                playlistSources = allSources,
                activePlaylistId = activeSource.id,
                activePlaylistUrl = activeSource.url,
                channels = remote.channels,
                currentIndex = newIndex,
                currentChannelEpg = currentEpg,
                isRefreshingPlaylist = false,
              )
            }

            if (newChannel != null && (newChannel.streamUrl != previousUrl || !silent)) {
              playerManager.playChannel(newChannel)
            }
            if (!silent) showSafeToast(strings.toastPlaylistUpdated)

            val epg = repository.fetchEpg(remote.epgUrl)
            if (epg.isNotEmpty()) {
              _uiState.update { st ->
                st.copy(
                  epgMap = epg,
                  currentChannelEpg = st.currentChannel?.let { computeChannelEpg(it, epg, st.language) },
                )
              }
            }
          }
          .onFailure {
            val epg = repository.fetchEpg("")
            _uiState.update { st ->
              val mergedEpg = if (epg.isNotEmpty()) epg else st.epgMap
              st.copy(
                isRefreshingPlaylist = false,
                epgMap = mergedEpg,
                currentChannelEpg = st.currentChannel?.let { computeChannelEpg(it, mergedEpg, st.language) },
              )
            }
            if (!silent) showSafeToast(strings.toastFallbackLoaded)
          }

        syncSnrtSourcesInBackground(force = !silent)
      } catch (t: Throwable) {
        AppLogger.logError("refreshPlaylist", t)
        _uiState.update { it.copy(isRefreshingPlaylist = false) }
      }
    }
  }

  private fun handleDiscoveredSnrtSource(channelId: String, discoveredBaseUrl: String) {
    val clean = discoveredBaseUrl.trim().substringBefore("?")
    if (
      clean.isEmpty() ||
        com.example.player.MoroccanPartnerResolver.isRawIpUrl(clean) ||
        !clean.contains(".m3u8", ignoreCase = true)
    ) {
      return
    }
    if (channelId.startsWith("fr_", ignoreCase = true)) {
      return
    }
    viewModelScope.launch(Dispatchers.IO) {
      val hasManualOverride = repository.getChannelOverrides().containsKey(channelId)
      if (hasManualOverride) return@launch
      val matchingChannel = _uiState.value.channels.firstOrNull { it.id == channelId }
      val canonicalPartnerKey = matchingChannel?.let { com.example.player.MoroccanPartnerResolver.canonicalKeyFor(it) }
      val canonicalNewsKey = matchingChannel?.let { com.example.player.NewsStreamResolver.canonicalKeyFor(it) }
      repository.saveDiscoveredSnrtUrl(channelId, clean)
      if (!canonicalPartnerKey.isNullOrBlank() && canonicalPartnerKey != channelId) {
        repository.saveDiscoveredSnrtUrl(canonicalPartnerKey, clean)
      }
      if (!canonicalNewsKey.isNullOrBlank() && canonicalNewsKey != channelId) {
        repository.saveDiscoveredSnrtUrl(canonicalNewsKey, clean)
      }
      _uiState.update { st ->
        val updated =
          st.channels.map { ch ->
            if (ch.id == channelId && ch.streamUrl != clean) ch.copy(streamUrl = clean) else ch
          }
        st.copy(channels = updated)
      }
    }
  }

  private fun syncSnrtSourcesInBackground(force: Boolean) {
    viewModelScope.launch {
      try {
        val current = _uiState.value.channels
        val refreshed = repository.refreshSnrtChannelsFromSource(current, force = force)
        if (refreshed != current) {
          _uiState.update { st ->
            val currentId = st.currentChannel?.id
            val newIdx = refreshed.indexOfFirst { it.id == currentId }.takeIf { it >= 0 } ?: st.currentIndex
            st.copy(
              channels = refreshed,
              currentIndex = newIdx,
            )
          }
          val active = _uiState.value.currentChannel
          if (active != null &&
            (
              com.example.player.MoroccanPartnerResolver.needsDynamicResolution(active) ||
                com.example.player.SnrtStreamResolver.isSnrtOrEasyBroadcast(active) ||
                com.example.player.NewsStreamResolver.needsDynamicResolution(active) ||
                com.example.player.FranceTntStreamResolver.needsDynamicResolution(active)
              ) &&
            _uiState.value.playbackStatus !is PlaybackStatus.Playing
          ) {
            playerManager.playChannel(active)
          }
        }

        // Pre-warm dynamic channels in background so switching to 2M / Medi1 TV / France TNT opens instantaneously
        launch(Dispatchers.IO) {
          val client = App.sharedClient(appContext)
          val prewarmIds = setOf("ma_2m", "ma_medi1tv", "fr_franceinfo", "fr_bfmtv", "fr_cnews")
          _uiState.value.channels
            .filter { it.id in prewarmIds }
            .forEach { ch ->
              runCatching {
                when {
                  com.example.player.MoroccanPartnerResolver.needsDynamicResolution(ch) ->
                    com.example.player.MoroccanPartnerResolver.resolveStream(ch, client, forceRefresh = false)
                  com.example.player.FranceTntStreamResolver.needsDynamicResolution(ch) ->
                    com.example.player.FranceTntStreamResolver.resolveStream(ch, client, forceRefresh = false)
                }
              }
            }
        }
      } catch (t: Throwable) {
        AppLogger.logError("syncSnrtSourcesInBackground", t)
      }
    }
  }

  // --- Language & Remote Settings ---

  fun setLanguage(language: AppLanguage) {
    repository.saveLanguage(language)
    val sources = repository.getAllPlaylistSources(language)
    _uiState.update { st ->
      st.copy(
        language = language,
        playlistSources = sources,
        currentChannelEpg = st.currentChannel?.let { computeChannelEpg(it, st.epgMap, language) },
      )
    }
    AppLogger.log("Language switched to ${language.nativeLabel}")
  }

  fun updateUpDownAction(action: DpadUpDownAction) {
    val updated = _uiState.value.remotePreferences.copy(upDownAction = action)
    repository.saveRemotePreferences(updated)
    _uiState.update { it.copy(remotePreferences = updated) }
  }

  fun updateOkAction(action: OkButtonAction) {
    val updated = _uiState.value.remotePreferences.copy(okAction = action)
    repository.saveRemotePreferences(updated)
    _uiState.update { it.copy(remotePreferences = updated) }
  }

  fun updateOsdTimeout(seconds: Int) {
    val updated = _uiState.value.remotePreferences.copy(osdTimeoutSeconds = seconds.coerceIn(3, 30))
    repository.saveRemotePreferences(updated)
    _uiState.update { it.copy(remotePreferences = updated) }
    resetOsdTimers()
  }

  // --- Network Settings (DoH & Cloudflare HLS Proxy) ---

  fun updateNetworkPreferences(
    dohProvider: DohProvider,
    hlsProxyUrl: String,
    proxyFranceTntOnly: Boolean,
    networkProxyMode: NetworkProxyMode = _uiState.value.networkPreferences.networkProxyMode,
    networkProxyHost: String = _uiState.value.networkPreferences.networkProxyHost,
    networkProxyPort: Int = _uiState.value.networkPreferences.networkProxyPort,
  ): Boolean {
    val cleanHlsProxy = hlsProxyUrl.trim()
    val strings = AppStringsProvider.forLanguage(_uiState.value.language)
    if (!NetworkRuntimeConfig.isValidProxyTemplate(cleanHlsProxy)) {
      showSafeToast(strings.toastInvalidUrl)
      return false
    }
    val (parsedHost, parsedPort) =
      NetworkRuntimeConfig.parseHostAndPort(
        rawHost = networkProxyHost,
        rawPort = networkProxyPort.toString(),
        mode = networkProxyMode,
      )
    if (!NetworkRuntimeConfig.isValidNetworkProxy(networkProxyMode, parsedHost, parsedPort)) {
      showSafeToast(strings.toastInvalidProxy)
      return false
    }
    val prev = _uiState.value.networkPreferences
    val updated =
      prev.copy(
        dohProvider = dohProvider,
        hlsProxyUrl = cleanHlsProxy,
        proxyFranceTntOnly = proxyFranceTntOnly,
        networkProxyMode = networkProxyMode,
        networkProxyHost = parsedHost,
        networkProxyPort = parsedPort,
      )
    repository.saveNetworkPreferences(updated)
    DynamicDohDns.clearCache()
    (appContext as? App)?.sessionCookieJar?.clear()
    (appContext as? App)?.evictConnections()
    FranceTntStreamResolver.clearAllCache()
    _uiState.update { it.copy(networkPreferences = updated) }
    showSafeToast(strings.toastNetworkSaved)

    if (_uiState.value.playbackStatus is PlaybackStatus.Error) {
      playerManager.retryCurrent()
    }
    return true
  }

  fun updateFranceSourcePreferences(
    priority: FranceTntSourcePriority,
    rememberWorkingStreams: Boolean,
  ) {
    val prev = _uiState.value.networkPreferences
    val priorityChanged = prev.franceTntSourcePriority != priority
    val updated =
      prev.copy(
        franceTntSourcePriority = priority,
        rememberWorkingFranceStreams = rememberWorkingStreams,
      )
    repository.saveNetworkPreferences(updated)
    FranceTntStreamResolver.clearAllCache()
    if (priorityChanged) {
      repository.clearRememberedFranceUrls()
    }
    _uiState.update { it.copy(networkPreferences = updated) }
    val strings = AppStringsProvider.forLanguage(_uiState.value.language)
    showSafeToast(strings.toastNetworkSaved)

    val activeChannel = _uiState.value.currentChannel
    val isFrenchTnt =
      activeChannel != null && FranceTntStreamResolver.needsDynamicResolution(activeChannel)
    if (priorityChanged && (isFrenchTnt || _uiState.value.playbackStatus is PlaybackStatus.Error)) {
      playerManager.retryCurrent()
    }
  }

  fun clearRememberedFranceLinks() {
    repository.clearRememberedFranceUrls()
    FranceTntStreamResolver.clearAllCache()
    val strings = AppStringsProvider.forLanguage(_uiState.value.language)
    showSafeToast(strings.toastRememberedLinksCleared)
  }

  fun clearHlsProxy() {
    val strings = AppStringsProvider.forLanguage(_uiState.value.language)
    val updated =
      _uiState.value.networkPreferences.copy(
        hlsProxyUrl = "",
        networkProxyMode = NetworkProxyMode.NONE,
        networkProxyHost = "",
        networkProxyPort = NetworkProxyMode.NONE.defaultPort,
      )
    repository.saveNetworkPreferences(updated)
    DynamicDohDns.clearCache()
    (appContext as? App)?.sessionCookieJar?.clear()
    (appContext as? App)?.evictConnections()
    FranceTntStreamResolver.clearAllCache()
    _uiState.update { it.copy(networkPreferences = updated) }
    showSafeToast(strings.toastProxyCleared)
    if (_uiState.value.playbackStatus is PlaybackStatus.Error) {
      playerManager.retryCurrent()
    }
  }

  // --- Playlist Management ---

  fun switchPlaylist(playlistId: String) {
    viewModelScope.launch {
      try {
        repository.setActivePlaylistId(playlistId)
        val lang = _uiState.value.language
        val activeSource = repository.getActivePlaylistSource(lang)
        val cached = repository.loadCachedOrBundledPlaylist(activeSource.id)

        repository.saveSelectedCategory(CategoryKeys.ALL)
        val firstCh = cached.channels.firstOrNull()
        val firstEpg = firstCh?.let { computeChannelEpg(it, _uiState.value.epgMap, lang) }
        _uiState.update {
          it.copy(
            playlistSources = repository.getAllPlaylistSources(lang),
            activePlaylistId = activeSource.id,
            activePlaylistUrl = activeSource.url,
            selectedCategory = CategoryKeys.ALL,
            channels = cached.channels,
            currentIndex = 0,
            currentChannelEpg = firstEpg,
            isPlaylistDrawerVisible = false,
            isSidebarVisible = true,
            focusRequestTarget = OsdFocusTarget.SIDEBAR_ACTIVE_CHANNEL,
            focusRequestId = it.focusRequestId + 1,
          )
        }
        firstCh?.let { playerManager.playChannel(it) }
        refreshPlaylist(silent = false)
      } catch (t: Throwable) {
        AppLogger.logError("switchPlaylist($playlistId)", t)
      }
    }
  }

  fun addCustomPlaylist(name: String, url: String): Boolean {
    val cleanUrl = url.trim()
    val strings = AppStringsProvider.forLanguage(_uiState.value.language)
    if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
      !cleanUrl.startsWith("https://", ignoreCase = true)
    ) {
      showSafeToast(strings.toastInvalidUrl)
      return false
    }
    val effectiveName = name.trim().ifBlank { "Custom M3U" }
    val source = repository.addCustomPlaylist(effectiveName, cleanUrl)
    repository.saveSelectedCategory(CategoryKeys.ALL)
    val sources = repository.getAllPlaylistSources(_uiState.value.language)
    _uiState.update {
      it.copy(
        playlistSources = sources,
        activePlaylistId = source.id,
        activePlaylistUrl = source.url,
        selectedCategory = CategoryKeys.ALL,
      )
    }
    showSafeToast(strings.toastPlaylistAdded)
    refreshPlaylist(silent = false)
    return true
  }

  fun removeCustomPlaylist(playlistId: String) {
    repository.removeCustomPlaylist(playlistId)
    val lang = _uiState.value.language
    val sources = repository.getAllPlaylistSources(lang)
    val active = repository.getActivePlaylistSource(lang)
    _uiState.update {
      it.copy(
        playlistSources = sources,
        activePlaylistId = active.id,
        activePlaylistUrl = active.url,
      )
    }
    refreshPlaylist(silent = true)
  }

  fun updateActivePlaylistUrl(url: String): Boolean {
    val cleanUrl = url.trim()
    val strings = AppStringsProvider.forLanguage(_uiState.value.language)
    if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
      !cleanUrl.startsWith("https://", ignoreCase = true)
    ) {
      showSafeToast(strings.toastInvalidUrl)
      return false
    }
    repository.updateActivePlaylistUrl(cleanUrl)
    val sources = repository.getAllPlaylistSources(_uiState.value.language)
    _uiState.update {
      it.copy(
        playlistSources = sources,
        activePlaylistUrl = cleanUrl,
      )
    }
    refreshPlaylist(silent = false)
    return true
  }

  fun updateChannelStreamUrl(channelId: String, newUrl: String): Boolean {
    val cleanUrl = newUrl.trim()
    val strings = AppStringsProvider.forLanguage(_uiState.value.language)
    if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
      !cleanUrl.startsWith("https://", ignoreCase = true)
    ) {
      showSafeToast(strings.toastInvalidUrl)
      return false
    }
    repository.saveChannelOverride(channelId, cleanUrl)
    val updatedChannels =
      _uiState.value.channels.map { ch ->
        if (ch.id == channelId) ch.copy(streamUrl = cleanUrl) else ch
      }
    _uiState.update { it.copy(channels = updatedChannels) }
    val current = _uiState.value.currentChannel
    if (current?.id == channelId) {
      playerManager.playChannel(current)
    }
    showSafeToast(strings.toastChannelUrlSaved)
    return true
  }

  fun moveChannelInCategory(categoryKey: String, channelId: String, delta: Int) {
    if (delta == 0) return
    val normCat = CategoryKeys.normalize(categoryKey)
    val state = _uiState.value
    val categoryChannels =
      state.channels
        .filter { CategoryKeys.normalize(it.category).equals(normCat, ignoreCase = true) }
        .toMutableList()
    val idx = categoryChannels.indexOfFirst { it.id == channelId }
    if (idx < 0) return
    val targetIdx = (idx + delta).coerceIn(0, categoryChannels.lastIndex)
    if (targetIdx == idx) return

    val moved = categoryChannels.removeAt(idx)
    categoryChannels.add(targetIdx, moved)

    repository.saveCategoryChannelOrder(normCat, categoryChannels)
    val customOrders = repository.getCategoryChannelOrders()
    val reorderedAll = PlaylistRepository.applyCategoryChannelOrders(state.channels, customOrders)

    _uiState.update { st ->
      val activeId = st.currentChannel?.id
      val newIdx = reorderedAll.indexOfFirst { it.id == activeId }.takeIf { it >= 0 } ?: st.currentIndex
      st.copy(channels = reorderedAll, currentIndex = newIdx)
    }
  }

  fun resetCategoryChannelOrder(categoryKey: String) {
    val normCat = CategoryKeys.normalize(categoryKey)
    val strings = AppStringsProvider.forLanguage(_uiState.value.language)
    repository.resetCategoryChannelOrder(normCat)
    viewModelScope.launch {
      val reloaded = repository.loadCachedOrBundledPlaylist(_uiState.value.activePlaylistId)
      _uiState.update { st ->
        val activeId = st.currentChannel?.id
        val newIdx = reloaded.channels.indexOfFirst { it.id == activeId }.takeIf { it >= 0 } ?: 0
        st.copy(channels = reloaded.channels, currentIndex = newIdx)
      }
      showSafeToast(strings.toastChannelOrderReset)
    }
  }

  fun resetToDefaultPlaylist() {
    val strings = AppStringsProvider.forLanguage(_uiState.value.language)
    repository.resetToDefaultPlaylist()
    repository.saveSelectedCategory(CategoryKeys.ALL)
    viewModelScope.launch {
      val lang = _uiState.value.language
      val sources = repository.getAllPlaylistSources(lang)
      val activeSource = repository.getActivePlaylistSource(lang)
      val bundled = repository.loadCachedOrBundledPlaylist(activeSource.id)
      _uiState.update {
        it.copy(
          playlistSources = sources,
          activePlaylistId = activeSource.id,
          activePlaylistUrl = activeSource.url,
          selectedCategory = CategoryKeys.ALL,
          channels = bundled.channels,
          currentIndex = 0,
        )
      }
      bundled.channels.firstOrNull()?.let { playerManager.playChannel(it) }
      showSafeToast(strings.toastResetDefault)
      refreshPlaylist(silent = true)
    }
  }

  fun selectCategory(category: String) {
    repository.saveSelectedCategory(category)
    _uiState.update {
      it.copy(
        selectedCategory = category,
        isSidebarVisible = true,
        isPlaylistDrawerVisible = false,
        focusRequestTarget = OsdFocusTarget.SIDEBAR_ACTIVE_CHANNEL,
        focusRequestId = it.focusRequestId + 1,
      )
    }
    scheduleSidebarAutoHide()
  }

  // --- Channel Selection & Zapping ---

  fun selectChannelById(channelId: String, closeMenus: Boolean = true) {
    val index = _uiState.value.channels.indexOfFirst { it.id == channelId }
    if (index >= 0) {
      selectChannel(index, closeMenus = closeMenus)
    }
  }

  fun selectChannel(index: Int, closeMenus: Boolean = true) {
    try {
      val st = _uiState.value
      val channels = st.channels
      if (index !in channels.indices) return
      val channel = channels[index]

      if (shouldReuseActivePlayback(st.currentChannel?.id, channel.id, st.playbackStatus)) {
        _uiState.update {
          it.copy(
            isSidebarVisible = if (closeMenus) false else it.isSidebarVisible,
            isPlaylistDrawerVisible = if (closeMenus) false else it.isPlaylistDrawerVisible,
            isEpgScreenVisible = if (closeMenus) false else it.isEpgScreenVisible,
            isBottomBarVisible = true,
            activeDialog = OsdDialog.NONE,
            focusRequestTarget =
              if (closeMenus) OsdFocusTarget.NONE else it.focusRequestTarget,
          )
        }
        scheduleBottomBarAutoHide()
        if (!closeMenus && _uiState.value.isSidebarVisible) {
          scheduleSidebarAutoHide()
        }
        return
      }

      val chEpg = computeChannelEpg(channel, st.epgMap, st.language)
      repository.saveLastChannelId(channel.id)
      _uiState.update {
        it.copy(
          currentIndex = index,
          currentChannelEpg = chEpg,
          isSidebarVisible = if (closeMenus) false else it.isSidebarVisible,
          isPlaylistDrawerVisible = if (closeMenus) false else it.isPlaylistDrawerVisible,
          isEpgScreenVisible = if (closeMenus) false else it.isEpgScreenVisible,
          isBottomBarVisible = true,
          activeDialog = OsdDialog.NONE,
          focusRequestTarget =
            if (closeMenus) OsdFocusTarget.NONE else it.focusRequestTarget,
        )
      }
      playerManager.playChannel(channel)
      scheduleBottomBarAutoHide()
      if (!closeMenus && _uiState.value.isSidebarVisible) {
        scheduleSidebarAutoHide()
      }
    } catch (t: Throwable) {
      AppLogger.logError("selectChannel($index)", t)
    }
  }

  fun nextChannel() {
    val st = _uiState.value
    val next =
      resolveAdjacentChannelIndex(
        allChannels = st.channels,
        scopedChannels = st.sidebarChannels,
        currentIndex = st.currentIndex,
        step = +1,
      )
    if (next >= 0) {
      selectChannel(next, closeMenus = false)
    }
  }

  fun previousChannel() {
    val st = _uiState.value
    val prev =
      resolveAdjacentChannelIndex(
        allChannels = st.channels,
        scopedChannels = st.sidebarChannels,
        currentIndex = st.currentIndex,
        step = -1,
      )
    if (prev >= 0) {
      selectChannel(prev, closeMenus = false)
    }
  }

  // --- OSD Flow (Sidebar -> Playlist Drawer, Bottom InfoBar, EPG, Settings) ---

  fun openChannelSidebar() {
    _uiState.update {
      it.copy(
        isSidebarVisible = true,
        isPlaylistDrawerVisible = false,
        isEpgScreenVisible = false,
        isSettingsVisible = false,
        activeDialog = OsdDialog.NONE,
        focusRequestTarget = OsdFocusTarget.SIDEBAR_ACTIVE_CHANNEL,
        focusRequestId = it.focusRequestId + 1,
      )
    }
    scheduleSidebarAutoHide()
  }

  fun openPlaylistDrawer() {
    _uiState.update {
      it.copy(
        isSidebarVisible = true,
        isPlaylistDrawerVisible = true,
        focusRequestTarget = OsdFocusTarget.PLAYLIST_DRAWER_ACTIVE,
        focusRequestId = it.focusRequestId + 1,
      )
    }
    scheduleSidebarAutoHide()
  }

  fun focusChannelSidebarFromDrawer() {
    _uiState.update {
      it.copy(
        isSidebarVisible = true,
        isPlaylistDrawerVisible = false,
        focusRequestTarget = OsdFocusTarget.SIDEBAR_ACTIVE_CHANNEL,
        focusRequestId = it.focusRequestId + 1,
      )
    }
    scheduleSidebarAutoHide()
  }

  fun hideSidebarAndDrawer() {
    sidebarHideJob?.cancel()
    _uiState.update {
      it.copy(
        isSidebarVisible = false,
        isPlaylistDrawerVisible = false,
        focusRequestTarget = OsdFocusTarget.NONE,
      )
    }
  }

  fun openBottomBar(focusActions: Boolean = true) {
    _uiState.update {
      it.copy(
        isBottomBarVisible = true,
        isSidebarVisible = false,
        isPlaylistDrawerVisible = false,
        focusRequestTarget =
          if (focusActions) OsdFocusTarget.BOTTOM_BAR_PLAY_PAUSE else OsdFocusTarget.NONE,
        focusRequestId = if (focusActions) it.focusRequestId + 1 else it.focusRequestId,
      )
    }
    scheduleBottomBarAutoHide()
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

  fun openEpgScreen() {
    sidebarHideJob?.cancel()
    bottomBarHideJob?.cancel()
    _uiState.update {
      it.copy(
        isEpgScreenVisible = true,
        isSidebarVisible = false,
        isPlaylistDrawerVisible = false,
        isBottomBarVisible = false,
        isSettingsVisible = false,
        activeDialog = OsdDialog.NONE,
        focusRequestTarget = OsdFocusTarget.EPG_SCREEN,
        focusRequestId = it.focusRequestId + 1,
      )
    }
  }

  fun closeEpgScreen() {
    _uiState.update {
      it.copy(
        isEpgScreenVisible = false,
        focusRequestTarget = OsdFocusTarget.NONE,
      )
    }
  }

  fun openSettingsScreen(initialTab: SettingsTab = SettingsTab.LANGUAGE) {
    sidebarHideJob?.cancel()
    bottomBarHideJob?.cancel()
    _uiState.update {
      it.copy(
        isSettingsVisible = true,
        settingsInitialTab = initialTab,
        editingSettingsChannel = null,
        isSidebarVisible = false,
        isPlaylistDrawerVisible = false,
        isBottomBarVisible = false,
        isEpgScreenVisible = false,
        activeDialog = OsdDialog.NONE,
        focusRequestTarget = OsdFocusTarget.SETTINGS_SCREEN,
        focusRequestId = it.focusRequestId + 1,
      )
    }
  }

  fun startEditingSettingsChannel(channel: Channel) {
    _uiState.update { it.copy(editingSettingsChannel = channel) }
  }

  fun dismissEditingSettingsChannel() {
    _uiState.update { it.copy(editingSettingsChannel = null) }
  }

  fun closeSettingsScreen() {
    _uiState.update {
      it.copy(
        isSettingsVisible = false,
        editingSettingsChannel = null,
        isBottomBarVisible = true,
        focusRequestTarget = OsdFocusTarget.BOTTOM_BAR_PLAY_PAUSE,
        focusRequestId = it.focusRequestId + 1,
      )
    }
    scheduleBottomBarAutoHide()
  }

  fun handleBackPress() {
    val state = _uiState.value
    when {
      state.isExitConfirmVisible -> dismissExitConfirmation()
      state.isDebugLogVisible -> hideDebugLog()
      state.activeDialog != OsdDialog.NONE -> closeDialog()
      state.editingSettingsChannel != null -> dismissEditingSettingsChannel()
      state.isSettingsVisible -> closeSettingsScreen()
      state.isEpgScreenVisible -> closeEpgScreen()
      state.isPlaylistDrawerVisible -> focusChannelSidebarFromDrawer()
      state.isSidebarVisible -> hideSidebarAndDrawer()
      state.isBottomBarVisible -> hideBottomBar()
      else -> showExitConfirmation()
    }
  }

  fun toggleScreenOsdOnTap() {
    val state = _uiState.value
    if (state.isSettingsVisible || state.isEpgScreenVisible || state.activeDialog != OsdDialog.NONE) {
      return
    }
    if (state.isSidebarVisible || state.isBottomBarVisible) {
      hideAllOsds()
    } else {
      openBottomBar(focusActions = false)
    }
  }

  fun hideAllOsds() {
    sidebarHideJob?.cancel()
    bottomBarHideJob?.cancel()
    _uiState.update {
      it.copy(
        isSidebarVisible = false,
        isPlaylistDrawerVisible = false,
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
        val timeoutMs = _uiState.value.remotePreferences.osdTimeoutSeconds * 1000L
        delay(timeoutMs)
        val s = _uiState.value
        if (s.activeDialog == OsdDialog.NONE &&
          !s.isSidebarVisible &&
          !s.isSettingsVisible &&
          !s.isEpgScreenVisible &&
          s.playbackStatus is PlaybackStatus.Playing
        ) {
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
        if (s.activeDialog == OsdDialog.NONE &&
          !s.isSettingsVisible &&
          !s.isEpgScreenVisible &&
          s.playbackStatus is PlaybackStatus.Playing
        ) {
          _uiState.update {
            it.copy(
              isSidebarVisible = false,
              isPlaylistDrawerVisible = false,
              focusRequestTarget = OsdFocusTarget.NONE,
            )
          }
        }
      }
  }

  // --- Player Controls & Dialogs ---

  fun togglePlayPause() {
    playerManager.togglePlayPause()
    resetOsdTimers()
  }

  fun toggleFavoriteCurrent() {
    val ch = _uiState.value.currentChannel ?: return
    val strings = AppStringsProvider.forLanguage(_uiState.value.language)
    val currentFavs = _uiState.value.favoriteIds
    val updated =
      if (ch.id in currentFavs) currentFavs - ch.id
      else currentFavs + ch.id
    repository.saveFavoriteChannelIds(updated)
    _uiState.update { it.copy(favoriteIds = updated) }
    val display = ch.displayName(_uiState.value.language)
    showSafeToast(
      if (ch.id in updated) strings.toastAddedFavorite(display)
      else strings.toastRemovedFavorite(display)
    )
    resetOsdTimers()
  }

  fun openDialog(dialog: OsdDialog) {
    sidebarHideJob?.cancel()
    bottomBarHideJob?.cancel()
    _uiState.update { it.copy(activeDialog = dialog) }
  }

  fun closeDialog() {
    _uiState.update {
      val restoreBottomFocus = it.isBottomBarVisible
      it.copy(
        activeDialog = OsdDialog.NONE,
        focusRequestTarget =
          if (restoreBottomFocus) OsdFocusTarget.BOTTOM_BAR_PLAY_PAUSE else it.focusRequestTarget,
        focusRequestId = if (restoreBottomFocus) it.focusRequestId + 1 else it.focusRequestId,
      )
    }
    resetOsdTimers()
  }

  fun selectVideoQuality(option: VideoQualityOption) {
    playerManager.selectVideoQuality(option)
    closeDialog()
  }

  fun selectAudioTrack(option: MediaTrackOption) {
    playerManager.selectAudioTrack(option)
    closeDialog()
  }

  fun selectSubtitleTrack(option: MediaTrackOption) {
    playerManager.selectSubtitleTrack(option)
    closeDialog()
  }

  fun showExitConfirmation() {
    sidebarHideJob?.cancel()
    bottomBarHideJob?.cancel()
    _uiState.update { it.copy(isExitConfirmVisible = true) }
  }

  fun dismissExitConfirmation() {
    _uiState.update { it.copy(isExitConfirmVisible = false) }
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

  fun checkForUpdates(silent: Boolean = false) {
    viewModelScope.launch {
      if (!silent) {
        _uiState.update { it.copy(appUpdateState = AppUpdateState.Checking) }
      }
      val result =
        AppUpdateChecker.fetchLatestRelease(
          currentVersion = BuildConfig.VERSION_NAME,
          httpClient = App.sharedClient(appContext),
        )
      result
        .onSuccess { info ->
          _uiState.update {
            it.copy(
              appUpdateState =
                if (info.hasUpdate) AppUpdateState.Available(info)
                else AppUpdateState.UpToDate(BuildConfig.VERSION_NAME),
            )
          }
          if (info.hasUpdate) {
            AppLogger.log("App update available: v${info.latestVersion} (${info.downloadUrl})")
          }
        }
        .onFailure { err ->
          if (!silent) {
            _uiState.update {
              it.copy(appUpdateState = AppUpdateState.Error(err.message ?: "error"))
            }
          }
          AppLogger.log("Update check skipped/failed: ${err.message}")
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

  override fun onCleared() {
    super.onCleared()
    playerManager.release()
  }

  companion object {
    fun resolveRestoredCategory(
      savedCategory: String,
      availableCategories: List<String>,
    ): String {
      val clean = savedCategory.trim()
      if (clean.isEmpty() || clean.equals(CategoryKeys.ALL, ignoreCase = true)) {
        return CategoryKeys.ALL
      }
      if (clean.equals(CategoryKeys.FAVORITES, ignoreCase = true)) {
        return CategoryKeys.FAVORITES
      }
      val normalized = CategoryKeys.normalize(clean)
      return availableCategories.firstOrNull {
        CategoryKeys.normalize(it).equals(normalized, ignoreCase = true)
      } ?: CategoryKeys.ALL
    }

    fun shouldReuseActivePlayback(
      currentChannelId: String?,
      targetChannelId: String,
      status: PlaybackStatus,
    ): Boolean {
      if (currentChannelId.isNullOrBlank() || currentChannelId != targetChannelId) {
        return false
      }
      return status is PlaybackStatus.Playing ||
        status is PlaybackStatus.Buffering ||
        status is PlaybackStatus.Reconnecting
    }

    fun resolveAdjacentChannelIndex(
      allChannels: List<Channel>,
      scopedChannels: List<Channel>,
      currentIndex: Int,
      step: Int,
    ): Int {
      if (allChannels.isEmpty()) return -1
      val pool = scopedChannels.ifEmpty { allChannels }
      val currentId = allChannels.getOrNull(currentIndex)?.id
      val scopedIndex = if (currentId != null) pool.indexOfFirst { it.id == currentId } else -1
      val nextScopedIndex =
        if (scopedIndex >= 0) {
          Math.floorMod(scopedIndex + step, pool.size)
        } else {
          if (step >= 0) 0 else pool.lastIndex
        }
      val targetId = pool[nextScopedIndex].id
      return allChannels.indexOfFirst { it.id == targetId }.takeIf { it >= 0 } ?: 0
    }
  }
}
