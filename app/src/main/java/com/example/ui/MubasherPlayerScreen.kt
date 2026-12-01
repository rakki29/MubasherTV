package com.example.ui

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
import com.example.ui.components.MiniZapBanner
import com.example.ui.theme.BroadcastBackground
import com.example.ui.theme.BroadcastBorder
import com.example.ui.theme.BroadcastCrimson
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary

@OptIn(UnstableApi::class)
@Composable
fun MubasherPlayerScreen(
  viewModel: MubasherViewModel,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  DisposableEffect(Unit) {
    onDispose {
      viewModel.playerManager.player.pause()
    }
  }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(BroadcastBackground)
        .focusable()
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = { viewModel.toggleOverlay() },
        )
        .testTag("player_root_container"),
  ) {
    // Fullscreen Native Media3 ExoPlayer Surface
    AndroidView(
      factory = { context ->
        PlayerView(context).apply {
          useController = false
          keepScreenOn = true
          setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
          layoutParams =
            ViewGroup.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT,
              ViewGroup.LayoutParams.MATCH_PARENT,
            )
          player = viewModel.playerManager.player
        }
      },
      update = { playerView ->
        playerView.resizeMode =
          if (state.isZoomFill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
          else AspectRatioFrameLayout.RESIZE_MODE_FIT
      },
      modifier = Modifier.fillMaxSize().testTag("media3_player_view"),
    )

    // Buffering / Reconnecting / Offline Status Indicator (only shown when not actively playing)
    PlaybackStatusLayer(
      state = state,
      onRetry = { viewModel.retryCurrentChannel() },
      onRefreshPlaylist = { viewModel.refreshPlaylist(silent = false) },
      onOpenChannelList = { viewModel.showOverlay() },
      modifier = Modifier.align(Alignment.Center),
    )

    // Subtle remote/tap hint when overlay is closed and stream is playing
    if (!state.isOverlayVisible && !state.isZapBannerVisible && state.playbackStatus is PlaybackStatus.Playing) {
      Box(
        modifier =
          Modifier
            .align(Alignment.TopEnd)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
      ) {
        Text(
          text = state.currentChannel?.nameAr ?: stringResource(R.string.app_name),
          style = MaterialTheme.typography.labelMedium,
          color = BroadcastTextPrimary.copy(alpha = 0.85f),
        )
      }
    }

    // Mini channel zap banner on DPAD_UP / DPAD_DOWN / CHANNEL_UP / CHANNEL_DOWN
    MiniZapBanner(
      visible = state.isZapBannerVisible && !state.isOverlayVisible,
      channel = state.currentChannel,
      epg = state.currentChannelEpg,
      modifier = Modifier.align(Alignment.BottomCenter),
    )

    // Main Dark Broadcast Overlay (Channel Rail + Quick Actions + EPG Bar)
    BroadcastOverlay(
      state = state,
      onSelectChannel = { index -> viewModel.selectChannel(index) },
      onPreviousChannel = { viewModel.previousChannel() },
      onNextChannel = { viewModel.nextChannel() },
      onRefreshPlaylist = { viewModel.refreshPlaylist(silent = false) },
      onToggleAspect = { viewModel.toggleAspectRatio() },
      onCloseOverlay = { viewModel.hideOverlay() },
      onUserInteraction = { viewModel.resetOverlayAutoHide() },
    )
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
    is PlaybackStatus.Buffering -> {
      Row(
        modifier =
          modifier
            .clip(RoundedCornerShape(16.dp))
            .background(BroadcastSurface.copy(alpha = 0.88f))
            .border(1.dp, BroadcastBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("buffering_indicator"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        CircularProgressIndicator(
          modifier = Modifier.size(22.dp),
          strokeWidth = 2.5.dp,
          color = BroadcastCrimson,
        )
        Text(
          text = stringResource(R.string.status_buffering),
          style = MaterialTheme.typography.bodyLarge,
          color = BroadcastTextPrimary,
        )
      }
    }

    is PlaybackStatus.Reconnecting -> {
      Row(
        modifier =
          modifier
            .clip(RoundedCornerShape(16.dp))
            .background(BroadcastSurface.copy(alpha = 0.90f))
            .border(1.dp, BroadcastCrimson.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("reconnecting_indicator"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        CircularProgressIndicator(
          modifier = Modifier.size(22.dp),
          strokeWidth = 2.5.dp,
          color = BroadcastCrimson,
        )
        Text(
          text = stringResource(R.string.status_reconnecting, status.attempt, status.maxAttempts),
          style = MaterialTheme.typography.bodyLarge,
          color = BroadcastTextPrimary,
        )
      }
    }

    is PlaybackStatus.Offline,
    is PlaybackStatus.Error -> {
      if (!state.isOverlayVisible) {
        Column(
          modifier =
            modifier
              .padding(24.dp)
              .widthIn(max = 460.dp)
              .clip(RoundedCornerShape(24.dp))
              .background(BroadcastSurface.copy(alpha = 0.94f))
              .border(1.dp, BroadcastBorder, RoundedCornerShape(24.dp))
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
            color = BroadcastCrimson,
            textAlign = TextAlign.Center,
          )
          Text(
            text = stringResource(R.string.status_offline_subtitle),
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
