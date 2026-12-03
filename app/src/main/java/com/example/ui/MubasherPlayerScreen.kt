package com.example.ui

import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.i18n.AppStringsProvider
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.player.PlaybackStatus
import com.example.ui.components.BottomInfoBar
import com.example.ui.components.ChannelLogoBadge
import com.example.ui.components.ChannelSidebarPanel
import com.example.ui.components.DebugLogOverlay
import com.example.ui.components.EpgScreenOverlay
import com.example.ui.components.ExitConfirmDialog
import com.example.ui.components.PlayerDialogsOverlay
import com.example.ui.components.SettingsScreenOverlay
import com.example.ui.components.SettingsTab
import com.example.ui.theme.BroadcastBackground
import com.example.ui.theme.BroadcastBorder
import com.example.ui.theme.BroadcastCardFocused
import com.example.ui.theme.BroadcastLiveDot
import com.example.ui.theme.BroadcastSurfaceGlass
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.util.AppLogger
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun MubasherPlayerScreen(
  viewModel: MubasherViewModel,
  onExitApp: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val strings = AppStringsProvider.forLanguage(state.language)

  val sidebarListState = rememberLazyListState()
  val sidebarActiveFocusRequester = remember { FocusRequester() }
  val drawerFocusRequester = remember { FocusRequester() }
  val bottomActionFocusRequesters = remember { List(8) { FocusRequester() } }

  DisposableEffect(Unit) {
    onDispose {
      viewModel.playerManager.pausePlayer()
    }
  }

  LaunchedEffect(state.focusRequestId) {
    try {
      when (state.focusRequestTarget) {
        OsdFocusTarget.SIDEBAR_ACTIVE_CHANNEL -> {
          if (state.isSidebarVisible && state.sidebarChannels.isNotEmpty()) {
            val activeId = state.currentChannel?.id
            val idx =
              state.sidebarChannels.indexOfFirst { it.id == activeId }.takeIf { it >= 0 } ?: 0
            val isAlreadyVisible =
              sidebarListState.layoutInfo.visibleItemsInfo.any { it.index == idx }
            if (idx == 0 || !isAlreadyVisible) {
              sidebarListState.scrollToItem((idx - 1).coerceAtLeast(0))
            }
            withFrameNanos { }
            delay(24L)
            sidebarActiveFocusRequester.requestFocus()
          }
        }
        OsdFocusTarget.PLAYLIST_DRAWER_ACTIVE -> {
          if (state.isSidebarVisible && state.isPlaylistDrawerVisible) {
            delay(16L)
            drawerFocusRequester.requestFocus()
          }
        }
        OsdFocusTarget.BOTTOM_BAR_PLAY_PAUSE -> {
          if (state.isBottomBarVisible) {
            delay(16L)
            bottomActionFocusRequesters[0].requestFocus()
          }
        }
        else -> Unit
      }
    } catch (t: Throwable) {
      AppLogger.logError("MubasherPlayerScreen focus request", t)
    }
  }

  CompositionLocalProvider(
    LocalAppLanguage provides state.language,
    LocalAppStrings provides strings,
    LocalLayoutDirection provides state.language.layoutDirection,
  ) {
    BoxWithConstraints(
      modifier =
        modifier
          .fillMaxSize()
          .background(BroadcastBackground)
          .focusable(
              !state.isBottomBarVisible &&
              !state.isSidebarVisible &&
              !state.isEpgScreenVisible &&
              !state.isSettingsVisible &&
              !state.isDebugLogVisible &&
              !state.isExitConfirmVisible &&
              state.activeDialog == OsdDialog.NONE
          )
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = { viewModel.toggleScreenOsdOnTap() },
          )
          .testTag("player_root_container"),
    ) {
      val isCompactWidth = maxWidth < 680.dp
      val readyTick = state.playerReadyTick

      // 1. Native Media3 HLS Video Surface (lightweight view creation so Frame 0/1 never stalls)
      AndroidView(
        factory = { context ->
          try {
            PlayerView(context).apply {
              useController = false
              keepScreenOn = true
              isFocusable = false
              isFocusableInTouchMode = false
              setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
              layoutParams =
                ViewGroup.LayoutParams(
                  ViewGroup.LayoutParams.MATCH_PARENT,
                  ViewGroup.LayoutParams.MATCH_PARENT,
                )
              viewModel.playerManager.existingPlayerOrNull()?.let { player = it }
            }
          } catch (t: Throwable) {
            AppLogger.logError("PlayerView creation", t)
            View(context)
          }
        },
        update = { view ->
          try {
            if (view is PlayerView) {
              @Suppress("UNUSED_EXPRESSION")
              readyTick
              val activePlayer = viewModel.playerManager.existingPlayerOrNull()
              if (activePlayer != null && view.player !== activePlayer) {
                view.player = activePlayer
              }
              view.resizeMode =
                if (state.isZoomFill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                else AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
          } catch (t: Throwable) {
            AppLogger.logError("PlayerView update", t)
          }
        },
        modifier = Modifier.fillMaxSize().testTag("media3_player_view"),
      )

      // 2. Buffering / Reconnecting / Error Center Status
      PlaybackStatusLayer(
        state = state,
        onRetry = { viewModel.retryCurrentChannel() },
        onNextChannel = { viewModel.nextChannel() },
        onOpenNetworkSettings = { viewModel.openSettingsScreen(SettingsTab.NETWORK) },
        modifier = Modifier.align(Alignment.Center),
      )

      // 3. Subtle Live Corner Badge when OSDs are hidden
      if (!state.isSidebarVisible &&
        !state.isBottomBarVisible &&
        !state.isEpgScreenVisible &&
        !state.isSettingsVisible &&
        !state.isDebugLogVisible &&
        state.activeDialog == OsdDialog.NONE &&
        state.playbackStatus is PlaybackStatus.Playing
      ) {
        val activeChannel = state.currentChannel
        if (activeChannel != null) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
              Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.55f))
                .border(1.dp, BroadcastBorder.copy(alpha = 0.6f), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp),
          ) {
            Text(
              text = activeChannel.displayName(state.language),
              style = MaterialTheme.typography.labelMedium,
              color = BroadcastTextPrimary,
            )
          }
        }
      }

      // 4. Bottom InfoBar (appears on OK / channel switch, auto-hides after configured timeout)
      val currentEpg = state.currentChannelEpg
      val bottomBarVisible =
        state.isBottomBarVisible &&
          !state.isEpgScreenVisible &&
          !state.isSettingsVisible &&
          !state.isExitConfirmVisible &&
          !(isCompactWidth && state.isSidebarVisible)

      BottomInfoBar(
        visible = bottomBarVisible,
        channel = state.currentChannel,
        epg = currentEpg,
        telemetry = state.telemetry,
        isPlaying = state.isPlaying,
        isFavorite = state.isCurrentFavorite,
        hasMultipleQualities = state.videoQualities.size > 1,
        actionFocusRequesters = bottomActionFocusRequesters,
        onTogglePlayPause = { viewModel.togglePlayPause() },
        onOpenQuality = { viewModel.openDialog(OsdDialog.QUALITY) },
        onOpenAudio = { viewModel.openDialog(OsdDialog.AUDIO) },
        onOpenSubtitles = { viewModel.openDialog(OsdDialog.SUBTITLES) },
        onOpenStreamInfo = { viewModel.openDialog(OsdDialog.STREAM_INFO) },
        onToggleFavorite = { viewModel.toggleFavoriteCurrent() },
        onOpenEpg = { viewModel.openEpgScreen() },
        onOpenSettings = { viewModel.openSettingsScreen() },
        onUserInteraction = { viewModel.resetOsdTimers() },
        modifier = Modifier.align(Alignment.BottomCenter),
      )

      // 5. Left Sidebar Channel List (1st DPAD_LEFT) + Secondary Playlist/Category Drawer (2nd DPAD_LEFT)
      ChannelSidebarPanel(
        visible = state.isSidebarVisible && !state.isEpgScreenVisible && !state.isSettingsVisible,
        drawerVisible = state.isPlaylistDrawerVisible,
        state = state,
        listState = sidebarListState,
        activeChannelFocusRequester = sidebarActiveFocusRequester,
        drawerFocusRequester = drawerFocusRequester,
        programTitleProvider = { ch ->
          viewModel.fastProgramTitle(ch, strings.defaultCurrentProgram)
        },
        onSelectChannelId = { chId -> viewModel.selectChannelById(chId, closeMenus = true) },
        onSecondDpadLeft = { viewModel.openPlaylistDrawer() },
        onStepBackToChannels = { viewModel.focusChannelSidebarFromDrawer() },
        onCloseSidebar = { viewModel.hideSidebarAndDrawer() },
        onSelectPlaylist = { playlistId -> viewModel.switchPlaylist(playlistId) },
        onSelectCategory = { cat -> viewModel.selectCategory(cat) },
        onUserInteraction = { viewModel.resetOsdTimers() },
        modifier = Modifier.align(Alignment.CenterStart),
      )

      // 6. Dedicated 24h EPG Screen (DPAD_RIGHT during completely empty fullscreen playback)
      EpgScreenOverlay(
        visible = state.isEpgScreenVisible,
        channels = state.channels,
        activeChannelIndex = state.currentIndex,
        epgProvider = { ch -> viewModel.resolvedEpg(ch) },
        onWatchChannel = { idx -> viewModel.selectChannel(idx, closeMenus = true) },
        onClose = { viewModel.closeEpgScreen() },
      )

      // 7. Comprehensive Settings Menu (Accessed via InfoBar Settings button)
      SettingsScreenOverlay(
        visible = state.isSettingsVisible,
        state = state,
        onSelectLanguage = { lang -> viewModel.setLanguage(lang) },
        onMoveChannelInCategory = { categoryKey, channelId, delta ->
          viewModel.moveChannelInCategory(categoryKey, channelId, delta)
        },
        onResetCategoryOrder = { categoryKey ->
          viewModel.resetCategoryChannelOrder(categoryKey)
        },
        onUpdateActivePlaylistUrl = { url -> viewModel.updateActivePlaylistUrl(url) },
        onAddCustomPlaylist = { name, url -> viewModel.addCustomPlaylist(name, url) },
        onSwitchPlaylist = { id -> viewModel.switchPlaylist(id) },
        onDeletePlaylist = { id -> viewModel.removeCustomPlaylist(id) },
        onStartEditChannel = { ch -> viewModel.startEditingSettingsChannel(ch) },
        onDismissEditChannel = { viewModel.dismissEditingSettingsChannel() },
        onUpdateChannelUrl = { chId, url -> viewModel.updateChannelStreamUrl(chId, url) },
        onResetToDefault = { viewModel.resetToDefaultPlaylist() },
        onUpdateNetworkPreferences = { doh, proxy, frOnly ->
          viewModel.updateNetworkPreferences(doh, proxy, frOnly)
        },
        onClearHlsProxy = { viewModel.clearHlsProxy() },
        onUpdateUpDownAction = { action -> viewModel.updateUpDownAction(action) },
        onUpdateOkAction = { action -> viewModel.updateOkAction(action) },
        onUpdateOsdTimeout = { sec -> viewModel.updateOsdTimeout(sec) },
        onRefreshPlaylist = { viewModel.refreshPlaylist(silent = false) },
        onOpenDebugLog = { viewModel.toggleDebugLog() },
        onClose = { viewModel.closeSettingsScreen() },
      )

      // 8. Quality / Audio / Subtitles / Stream Info Modal Dialogs
      PlayerDialogsOverlay(
        activeDialog = state.activeDialog,
        channel = state.currentChannel,
        epg = currentEpg,
        telemetry = state.telemetry,
        videoQualities = state.videoQualities,
        audioTracks = state.audioTracks,
        subtitleTracks = state.subtitleTracks,
        onSelectQuality = { viewModel.selectVideoQuality(it) },
        onSelectAudio = { viewModel.selectAudioTrack(it) },
        onSelectSubtitle = { viewModel.selectSubtitleTrack(it) },
        onDismiss = { viewModel.closeDialog() },
      )

      // 9. Exit App Confirmation Dialog
      ExitConfirmDialog(
        visible = state.isExitConfirmVisible,
        onConfirmExit = onExitApp,
        onDismiss = { viewModel.dismissExitConfirmation() },
      )

      // 10. Toggleable Debug Log Console
      DebugLogOverlay(
        visible = state.isDebugLogVisible,
        onClose = { viewModel.hideDebugLog() },
      )

      // Hidden top-left corner hotspot on mobile to toggle Debug Log Console
      Box(
        modifier =
          Modifier
            .align(Alignment.TopStart)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(8.dp)
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
              onClick = { viewModel.toggleDebugLog() },
            )
            .testTag("debug_log_corner_toggle"),
        contentAlignment = Alignment.Center,
      ) {
        if (state.isDebugLogVisible) {
          Icon(
            painter = painterResource(R.drawable.ic_bug_report),
            contentDescription = "Toggle Debug Log",
            tint = Color.White,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun PlaybackStatusLayer(
  state: MubasherUiState,
  onRetry: () -> Unit,
  onNextChannel: () -> Unit,
  onOpenNetworkSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAppStrings.current
  val channel = state.currentChannel

  when (val status = state.playbackStatus) {
    is PlaybackStatus.Buffering -> {
      StatusPill(
        text = strings.bufferingText,
        testTag = "buffering_indicator",
        modifier = modifier,
      )
    }

    is PlaybackStatus.Reconnecting -> {
      StatusPill(
        text = strings.reconnectingText(status.attempt, status.maxAttempts),
        testTag = "reconnecting_indicator",
        accentColor = Color.White,
        modifier = modifier,
      )
    }

    is PlaybackStatus.Error -> {
      if (!state.isSidebarVisible &&
        !state.isEpgScreenVisible &&
        !state.isSettingsVisible &&
        !state.isDebugLogVisible &&
        !state.isExitConfirmVisible &&
        state.activeDialog == OsdDialog.NONE
      ) {
        Column(
          modifier =
            modifier
              .padding(24.dp)
              .widthIn(max = 460.dp)
              .clip(RoundedCornerShape(18.dp))
              .background(BroadcastSurfaceGlass)
              .border(1.dp, BroadcastBorder, RoundedCornerShape(18.dp))
              .padding(20.dp)
              .testTag("error_status_card"),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (channel != null) {
            ChannelLogoBadge(
              logoUrl = channel.logoUrl,
              channelName = channel.displayName(state.language),
              size = 64.dp,
              isCircular = true,
              isHighlighted = true,
            )
            Text(
              text = channel.displayName(state.language),
              style = MaterialTheme.typography.titleLarge,
              color = BroadcastTextPrimary,
              textAlign = TextAlign.Center,
            )
          } else {
            Icon(
              painter = painterResource(R.drawable.ic_wifi_off),
              contentDescription = null,
              tint = BroadcastLiveDot,
              modifier = Modifier.size(40.dp),
            )
          }

          Text(
            text = if (status.isGeoBlocked) strings.geoBlockedErrorTitle else strings.errorTitle,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            textAlign = TextAlign.Center,
          )
          Text(
            text =
              if (status.isGeoBlocked) strings.geoBlockedErrorSubtitle
              else status.message.ifBlank { strings.errorSubtitle },
            style = MaterialTheme.typography.bodyMedium,
            color = BroadcastTextSecondary,
            textAlign = TextAlign.Center,
          )

          Spacer(modifier = Modifier.height(4.dp))

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF090A0D)),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("retry_stream_button"),
              ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                  text = strings.actionRetry,
                  modifier = Modifier.padding(start = 6.dp),
                )
              }

              OutlinedButton(
                onClick = onNextChannel,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("next_from_error_button"),
              ) {
                Icon(
                  painter = painterResource(R.drawable.ic_skip_next),
                  contentDescription = null,
                  tint = BroadcastTextPrimary,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = strings.actionNextChannel,
                  color = BroadcastTextPrimary,
                  modifier = Modifier.padding(start = 4.dp),
                )
              }
            }

            if (status.isGeoBlocked) {
              OutlinedButton(
                onClick = onOpenNetworkSettings,
                modifier =
                  Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("error_network_settings_button"),
              ) {
                Icon(
                  painter = painterResource(R.drawable.ic_dns_network),
                  contentDescription = null,
                  tint = BroadcastTextPrimary,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = strings.actionOpenSettings,
                  color = BroadcastTextPrimary,
                  modifier = Modifier.padding(start = 6.dp),
                )
              }
            }
          }
        }
      }
    }

    is PlaybackStatus.Idle,
    is PlaybackStatus.Playing -> Unit
  }
}

@Composable
private fun StatusPill(
  text: String,
  testTag: String,
  accentColor: Color = Color.White,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .clip(RoundedCornerShape(14.dp))
        .background(BroadcastSurfaceGlass)
        .border(1.dp, BroadcastBorder, RoundedCornerShape(14.dp))
        .padding(horizontal = 18.dp, vertical = 12.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    CircularProgressIndicator(
      modifier = Modifier.size(22.dp),
      strokeWidth = 2.5.dp,
      color = accentColor,
    )
    Text(
      text = text,
      style = MaterialTheme.typography.bodyLarge,
      color = BroadcastTextPrimary,
    )
  }
}
