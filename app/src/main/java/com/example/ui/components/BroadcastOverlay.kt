package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Channel
import com.example.model.ChannelEpg
import com.example.ui.MubasherUiState
import com.example.ui.theme.BroadcastBackground
import com.example.ui.theme.BroadcastBorder
import com.example.ui.theme.BroadcastCardFocused
import com.example.ui.theme.BroadcastCrimson
import com.example.ui.theme.BroadcastCrimsonBright
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastSurfaceElevated
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary

@Composable
fun BroadcastOverlay(
  state: MubasherUiState,
  onSelectChannel: (Int) -> Unit,
  onPreviousChannel: () -> Unit,
  onNextChannel: () -> Unit,
  onRefreshPlaylist: () -> Unit,
  onToggleAspect: () -> Unit,
  onCloseOverlay: () -> Unit,
  onUserInteraction: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()
  val activeFocusRequester = remember { FocusRequester() }

  LaunchedEffect(state.isOverlayVisible, state.currentIndex) {
    if (state.isOverlayVisible && state.channels.isNotEmpty()) {
      val safeIndex = state.currentIndex.coerceIn(0, state.channels.lastIndex)
      listState.scrollToItem(safeIndex)
      runCatching { activeFocusRequester.requestFocus() }
    }
  }

  AnimatedVisibility(
    visible = state.isOverlayVisible,
    enter = fadeIn(),
    exit = fadeOut(),
    modifier = modifier.fillMaxSize(),
  ) {
    BoxWithConstraints(
      modifier =
        Modifier
          .fillMaxSize()
          .background(
            Brush.horizontalGradient(
              colors =
                listOf(
                  BroadcastBackground.copy(alpha = 0.94f),
                  BroadcastBackground.copy(alpha = 0.72f),
                  BroadcastBackground.copy(alpha = 0.42f),
                )
            )
          )
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(16.dp)
    ) {
      val isCompactWidth = maxWidth < 600.dp

      Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        // Top Broadcast Header & Quick Controls
        TopBroadcastBar(
          isRefreshing = state.isRefreshingPlaylist,
          isZoomFill = state.isZoomFill,
          lastUpdated = state.lastUpdatedLabel,
          statusMessage = state.statusBannerMessage,
          onPreviousChannel = {
            onUserInteraction()
            onPreviousChannel()
          },
          onNextChannel = {
            onUserInteraction()
            onNextChannel()
          },
          onRefreshPlaylist = {
            onUserInteraction()
            onRefreshPlaylist()
          },
          onToggleAspect = {
            onUserInteraction()
            onToggleAspect()
          },
          onCloseOverlay = onCloseOverlay,
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Channel List Rail (Left side on TV/Tablet, full width panel on compact phones)
        Row(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          horizontalArrangement = Arrangement.Start,
        ) {
          AnimatedVisibility(
            visible = state.isOverlayVisible,
            enter = slideInHorizontally { -it / 3 } + fadeIn(),
            exit = slideOutHorizontally { -it / 3 } + fadeOut(),
          ) {
            LazyColumn(
              state = listState,
              contentPadding = PaddingValues(vertical = 4.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier =
                Modifier
                  .then(
                    if (isCompactWidth) Modifier.fillMaxWidth()
                    else Modifier.widthIn(min = 340.dp, max = 420.dp).fillMaxHeight()
                  )
                  .clip(RoundedCornerShape(20.dp))
                  .background(BroadcastSurface.copy(alpha = 0.88f))
                  .border(1.dp, BroadcastBorder, RoundedCornerShape(20.dp))
                  .padding(12.dp)
                  .testTag("channel_list_rail"),
            ) {
              itemsIndexed(
                items = state.channels,
                key = { _, ch -> ch.id },
              ) { index, channel ->
                val isSelected = index == state.currentIndex
                ChannelListItem(
                  channel = channel,
                  epg = state.epgMap[channel.epgId] ?: state.epgMap[channel.id],
                  isSelected = isSelected,
                  focusRequester = if (isSelected) activeFocusRequester else null,
                  onClick = {
                    onUserInteraction()
                    onSelectChannel(index)
                  },
                  onFocused = onUserInteraction,
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Bottom Lightweight EPG Bar (Current & Next Program)
        state.currentChannel?.let { activeChannel ->
          EpgBottomBar(
            channel = activeChannel,
            epg = state.currentChannelEpg,
          )
        }
      }
    }
  }
}

@Composable
private fun TopBroadcastBar(
  isRefreshing: Boolean,
  isZoomFill: Boolean,
  lastUpdated: String,
  statusMessage: String?,
  onPreviousChannel: () -> Unit,
  onNextChannel: () -> Unit,
  onRefreshPlaylist: () -> Unit,
  onToggleAspect: () -> Unit,
  onCloseOverlay: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(BroadcastSurface.copy(alpha = 0.9f))
        .border(1.dp, BroadcastBorder, RoundedCornerShape(18.dp))
        .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.weight(1f),
    ) {
      Box(
        modifier =
          Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(BroadcastCrimson),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.LiveTv,
          contentDescription = null,
          tint = BroadcastTextPrimary,
          modifier = Modifier.size(22.dp),
        )
      }

      Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            color = BroadcastTextPrimary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Box(
            modifier =
              Modifier
                .clip(RoundedCornerShape(50))
                .background(BroadcastCrimson.copy(alpha = 0.22f))
                .padding(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Text(
              text = stringResource(R.string.live_badge),
              style = MaterialTheme.typography.labelSmall,
              color = BroadcastCrimsonBright,
            )
          }
        }

        val subtitle =
          statusMessage
            ?: if (lastUpdated.isNotBlank()) "آخر تحديث: $lastUpdated"
            else stringResource(R.string.app_tagline)
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = BroadcastTextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      BroadcastActionButton(
        testTag = "prev_channel_button",
        contentDescription = stringResource(R.string.action_prev_channel),
        onClick = onPreviousChannel,
      ) {
        Icon(Icons.Rounded.SkipPrevious, contentDescription = null, tint = BroadcastTextPrimary)
      }

      BroadcastActionButton(
        testTag = "next_channel_button",
        contentDescription = stringResource(R.string.action_next_channel),
        onClick = onNextChannel,
      ) {
        Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = BroadcastTextPrimary)
      }

      BroadcastActionButton(
        testTag = "aspect_ratio_button",
        contentDescription = stringResource(R.string.cd_aspect_ratio),
        isHighlighted = isZoomFill,
        onClick = onToggleAspect,
      ) {
        Icon(Icons.Rounded.AspectRatio, contentDescription = null, tint = BroadcastTextPrimary)
      }

      BroadcastActionButton(
        testTag = "refresh_playlist_button",
        contentDescription = stringResource(R.string.cd_refresh_playlist),
        onClick = onRefreshPlaylist,
      ) {
        if (isRefreshing) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = BroadcastCrimsonBright,
          )
        } else {
          Icon(Icons.Rounded.Refresh, contentDescription = null, tint = BroadcastTextPrimary)
        }
      }

      BroadcastActionButton(
        testTag = "close_overlay_button",
        contentDescription = stringResource(R.string.cd_close_menu),
        onClick = onCloseOverlay,
      ) {
        Icon(Icons.Rounded.Close, contentDescription = null, tint = BroadcastTextPrimary)
      }
    }
  }
}

@Composable
private fun BroadcastActionButton(
  testTag: String,
  contentDescription: String,
  isHighlighted: Boolean = false,
  onClick: () -> Unit,
  content: @Composable () -> Unit,
) {
  var isFocused by remember { mutableStateOf(false) }

  IconButton(
    onClick = onClick,
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .size(48.dp)
        .onFocusChanged { isFocused = it.isFocused }
        .clip(RoundedCornerShape(12.dp))
        .background(
          when {
            isFocused -> BroadcastCrimson
            isHighlighted -> BroadcastCrimson.copy(alpha = 0.28f)
            else -> BroadcastSurfaceElevated
          }
        )
        .border(
          width = if (isFocused) 2.dp else 1.dp,
          color = if (isFocused) BroadcastTextPrimary else BroadcastBorder,
          shape = RoundedCornerShape(12.dp),
        )
        .testTag(testTag),
  ) {
    Box(contentAlignment = Alignment.Center) {
      content()
    }
  }
}

@Composable
private fun ChannelListItem(
  channel: Channel,
  epg: ChannelEpg?,
  isSelected: Boolean,
  focusRequester: FocusRequester?,
  onClick: () -> Unit,
  onFocused: () -> Unit,
) {
  var isFocused by remember { mutableStateOf(false) }

  val containerColor =
    when {
      isFocused -> BroadcastCardFocused
      isSelected -> BroadcastCrimson.copy(alpha = 0.20f)
      else -> BroadcastSurfaceElevated.copy(alpha = 0.65f)
    }

  val borderColor =
    when {
      isFocused -> BroadcastTextPrimary
      isSelected -> BroadcastCrimson
      else -> BroadcastBorder.copy(alpha = 0.55f)
    }

  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .onFocusChanged {
          isFocused = it.isFocused
          if (it.isFocused) onFocused()
        }
        .onKeyEvent { event ->
          if (
            event.type == KeyEventType.KeyUp &&
              (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter)
          ) {
            onClick()
            true
          } else {
            false
          }
        }
        .focusable()
        .clip(RoundedCornerShape(14.dp))
        .background(containerColor)
        .border(if (isFocused || isSelected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp)
        .testTag("channel_item_${channel.id}"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = channel.number.toString().padStart(2, '0'),
      style = MaterialTheme.typography.labelMedium,
      color = if (isSelected) BroadcastCrimsonBright else BroadcastTextSecondary,
      modifier = Modifier.width(24.dp),
    )

    ChannelLogoBadge(
      logoUrl = channel.logoUrl,
      channelName = channel.nameAr.ifBlank { channel.nameEn },
      size = 44.dp,
    )

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = channel.nameAr.ifBlank { channel.nameEn },
        style = MaterialTheme.typography.titleMedium,
        color = BroadcastTextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = epg?.current?.title ?: channel.nameEn,
        style = MaterialTheme.typography.bodyMedium,
        color = BroadcastTextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    val isOnline = channel.hasPlayableStream && channel.status != "offline"
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        Modifier
          .clip(RoundedCornerShape(50))
          .background(
            if (isOnline) BroadcastEmerald.copy(alpha = 0.16f)
            else Color.White.copy(alpha = 0.08f)
          )
          .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(if (isOnline) BroadcastEmerald else BroadcastTextSecondary)
      )
      if (isSelected) {
        Spacer(modifier = Modifier.width(5.dp))
        Text(
          text = "NOW",
          style = MaterialTheme.typography.labelSmall,
          color = BroadcastTextPrimary,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
private fun EpgBottomBar(
  channel: Channel,
  epg: ChannelEpg?,
) {
  val nowMillis = System.currentTimeMillis()
  val currentTitle = epg?.current?.title ?: stringResource(R.string.epg_default_current)
  val nextTitle = epg?.next?.title ?: stringResource(R.string.epg_default_next)
  val progress = epg?.current?.progressFraction(nowMillis)

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(BroadcastSurface.copy(alpha = 0.92f))
        .border(1.dp, BroadcastBorder, RoundedCornerShape(18.dp))
        .padding(horizontal = 18.dp, vertical = 14.dp)
        .testTag("epg_bottom_bar"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ChannelLogoBadge(
        logoUrl = channel.logoUrl,
        channelName = channel.nameAr.ifBlank { channel.nameEn },
        size = 44.dp,
      )

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${channel.nameAr} • ${channel.nameEn}",
          style = MaterialTheme.typography.titleMedium,
          color = BroadcastTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = stringResource(R.string.epg_now_label),
            style = MaterialTheme.typography.labelSmall,
            color = BroadcastCrimsonBright,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = currentTitle,
            style = MaterialTheme.typography.bodyMedium,
            color = BroadcastTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Column(
        horizontalAlignment = Alignment.End,
        modifier = Modifier.widthIn(max = 260.dp),
      ) {
        Text(
          text = stringResource(R.string.epg_next_label),
          style = MaterialTheme.typography.labelSmall,
          color = BroadcastTextSecondary,
        )
        Text(
          text = nextTitle,
          style = MaterialTheme.typography.bodyMedium,
          color = BroadcastTextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (progress != null) {
      LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)),
        color = BroadcastCrimson,
        trackColor = BroadcastBorder,
      )
    }
  }
}
