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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.player.PlaybackStatus
import com.example.ui.components.BroadcastOverlay
import com.example.ui.components.ChannelLogoBadge
import com.example.ui.components.DebugLogOverlay
import com.example.ui.components.MiniZapBanner
import com.example.ui.theme.BroadcastBackground
import com.example.ui.theme.BroadcastBorder
import com.example.ui.theme.BroadcastCrimson
import com.example.ui.theme.BroadcastOrange
import com.example.ui.theme.BroadcastSurfaceGlass
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.util.AppLogger

@OptIn(UnstableApi::class)
@Composable
fun MubasherPlayerScreen(
  viewModel: MubasherViewModel,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  DisposableEffect(Unit) {
    onDispose {
      viewModel.playerManager.pausePlayer()
    }
  }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(BroadcastBackground)
        .focusable(!state.isOverlayVisible && !state.isDebugLogVisible)
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = { viewModel.toggleOverlay() },
        )
        .testTag("player_root_container"),
  ) {
    // Lazily mount Media3 PlayerView only after a channel is selected (never blocks/crashes startup)
    if (state.playbackStatus !is PlaybackStatus.Idle) {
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
              player = viewModel.playerManager.getOrCreatePlayer()
            }
          } catch (t: Throwable) {
            AppLogger.logError("PlayerView creation", t)
            View(context)
          }
        },
        update = { view ->
          try {
            if (view is PlayerView) {
              if (view.player == null) {
                view.player = viewModel.playerManager.getOrCreatePlayer()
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
    }

    // Extracting / Buffering / Reconnecting / Offline Status Indicator
    PlaybackStatusLayer(
      state = state,
      onRetry = { viewModel.retryCurrentChannel() },
      onRefreshPlaylist = { viewModel.refreshPlaylist(silent = false) },
      onOpenChannelList = { viewModel.showOverlay(OverlayFocusTarget.CHANNEL_LIST) },
      modifier = Modifier.align(Alignment.Center),
    )

    // Subtle live corner badge when overlay is closed and stream is playing
    if (!state.isOverlayVisible &&
      !state.isZapBannerVisible &&
      !state.isDebugLogVisible &&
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
            text = activeChannel.nameAr.ifBlank { activeChannel.nameEn },
            style = MaterialTheme.typography.labelMedium,
            color = BroadcastTextPrimary,
          )
        }
      }
    }

    // Mini channel zap banner
    MiniZapBanner(
      visible = state.isZapBannerVisible && !state.isOverlayVisible && !state.isDebugLogVisible,
      channel = state.currentChannel,
      programTitle = state.currentChannel?.let { state.resolvedProgramTitle(it) }.orEmpty(),
      modifier = Modifier.align(Alignment.BottomCenter),
    )

    // Main NexTV Dark Broadcast Overlay
    BroadcastOverlay(
      state = state,
      onSelectChannel = { index -> viewModel.selectChannel(index) },
      onPreviousChannel = { viewModel.previousChannel() },
      onNextChannel = { viewModel.nextChannel() },
      onRefreshPlaylist = { viewModel.refreshPlaylist(silent = false) },
      onToggleAspect = { viewModel.toggleAspectRatio() },
      onSelectProgramTab = { tab -> viewModel.setFocusedProgramTab(tab) },
      onCloseOverlay = { viewModel.hideOverlay() },
      onUserInteraction = { viewModel.resetOverlayAutoHide() },
    )

    // Semi-transparent floating Debug Log Console Overlay
    DebugLogOverlay(
      visible = state.isDebugLogVisible,
      onClose = { viewModel.hideDebugLog() },
    )

    // Hidden corner hotspot on mobile (top-left) to toggle Debug Log Console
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
          imageVector = Icons.Rounded.BugReport,
          contentDescription = "Toggle Debug Log",
          tint = BroadcastOrange,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
private fun PlaybackStatusLayer(
  state: MubasherUiState,
  onRetry: () -> Unit,
  onRefreshPlaylist: () -> Unit,
  onOpenChannelList: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val channel = state.currentChannel
  when (val status = state.playbackStatus) {
    is PlaybackStatus.Extracting -> {
      StatusPill(
        text = stringResource(R.string.status_extracting),
        testTag = "extracting_indicator",
        modifier = modifier,
      )
    }

    is PlaybackStatus.Buffering -> {
      StatusPill(
        text = stringResource(R.string.status_buffering),
        testTag = "buffering_indicator",
        modifier = modifier,
      )
    }

    is PlaybackStatus.Reconnecting -> {
      StatusPill(
        text = stringResource(R.string.status_reconnecting, status.attempt, status.maxAttempts),
        testTag = "reconnecting_indicator",
        accentColor = BroadcastOrange,
        modifier = modifier,
      )
    }

    is PlaybackStatus.Offline,
    is PlaybackStatus.Error -> {
      if (!state.isOverlayVisible && !state.isDebugLogVisible) {
        Column(
          modifier =
            modifier
              .padding(24.dp)
              .widthIn(max = 480.dp)
              .clip(RoundedCornerShape(24.dp))
              .background(BroadcastSurfaceGlass)
              .border(
                1.5.dp,
                Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange)),
                RoundedCornerShape(24.dp),
              )
              .padding(24.dp)
              .testTag("offline_status_card"),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (channel != null) {
            ChannelLogoBadge(
              logoUrl = channel.logoUrl,
              channelName = channel.nameAr.ifBlank { channel.nameEn },
              size = 64.dp,
              isCircular = true,
              isHighlighted = true,
            )
            Text(
              text = "${channel.nameAr} • ${channel.nameEn}",
              style = MaterialTheme.typography.titleLarge,
              color = BroadcastTextPrimary,
              textAlign = TextAlign.Center,
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.SignalWifiOff,
              contentDescription = null,
              tint = BroadcastCrimson,
              modifier = Modifier.size(44.dp),
            )
          }

          Text(
            text = stringResource(R.string.status_offline_title),
            style = MaterialTheme.typography.titleMedium,
            color = BroadcastOrange,
            textAlign = TextAlign.Center,
          )
          Text(
            text =
              if (status is PlaybackStatus.Error) status.message
              else stringResource(R.string.status_offline_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = BroadcastTextSecondary,
            textAlign = TextAlign.Center,
          )

          Spacer(modifier = Modifier.height(4.dp))

          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Button(
              onClick = onRetry,
              colors = ButtonDefaults.buttonColors(containerColor = BroadcastCrimson),
              modifier = Modifier.minimumInteractiveComponentSize().testTag("retry_stream_button"),
            ) {
              Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
              Text(
                text = stringResource(R.string.action_retry),
                modifier = Modifier.padding(start = 6.dp),
              )
            }

            OutlinedButton(
              onClick = onRefreshPlaylist,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("refresh_from_error_button"),
            ) {
              Text(
                text = stringResource(R.string.action_refresh_playlist),
                color = BroadcastTextPrimary,
              )
            }

            OutlinedButton(
              onClick = onOpenChannelList,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("open_channels_button"),
            ) {
              Icon(
                Icons.Rounded.Tv,
                contentDescription = null,
                tint = BroadcastTextPrimary,
                modifier = Modifier.size(18.dp),
              )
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
  accentColor: Color = BroadcastCrimson,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .clip(RoundedCornerShape(16.dp))
        .background(BroadcastSurfaceGlass)
        .border(1.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
        .padding(horizontal = 20.dp, vertical = 14.dp)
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
