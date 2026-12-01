package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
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
import com.example.ui.OverlayFocusTarget
import com.example.ui.ProgramFocusTab
import com.example.ui.theme.BroadcastBackground
import com.example.ui.theme.BroadcastBorder
import com.example.ui.theme.BroadcastCardFocused
import com.example.ui.theme.BroadcastCrimson
import com.example.ui.theme.BroadcastCrimsonBright
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastOrange
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastSurfaceElevated
import com.example.ui.theme.BroadcastSurfaceGlass
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.util.AppLogger
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BroadcastOverlay(
  state: MubasherUiState,
  onSelectChannel: (Int) -> Unit,
  onPreviousChannel: () -> Unit,
  onNextChannel: () -> Unit,
  onRefreshPlaylist: () -> Unit,
  onToggleAspect: () -> Unit,
  onSelectProgramTab: (ProgramFocusTab) -> Unit,
  onCloseOverlay: () -> Unit,
  onUserInteraction: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()

  val activeChannelFocusRequester = remember { FocusRequester() }
  val currentProgramFocusRequester = remember { FocusRequester() }
  val nextProgramFocusRequester = remember { FocusRequester() }
  val topActionFocusRequesters = remember { List(6) { FocusRequester() } }

  LaunchedEffect(state.isOverlayVisible, state.focusTargetRequestId, state.channels.size) {
    if (state.isOverlayVisible && state.channels.isNotEmpty()) {
      try {
        val safeIndex = state.currentIndex.coerceIn(0, state.channels.lastIndex)
        listState.scrollToItem(safeIndex)
        delay(80L)
        when (state.focusRequestTarget) {
          OverlayFocusTarget.CHANNEL_LIST -> activeChannelFocusRequester.requestFocus()
          OverlayFocusTarget.CURRENT_PROGRAM -> currentProgramFocusRequester.requestFocus()
          OverlayFocusTarget.NEXT_PROGRAM -> nextProgramFocusRequester.requestFocus()
          OverlayFocusTarget.TOP_BAR -> topActionFocusRequesters[0].requestFocus()
        }
      } catch (t: Throwable) {
        AppLogger.logError("BroadcastOverlay focus request", t)
      }
    }
  }

  AnimatedVisibility(
    visible = state.isOverlayVisible,
    enter = fadeIn(),
    exit = fadeOut(),
    modifier = modifier.fillMaxSize(),
  ) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      BoxWithConstraints(
      modifier =
        Modifier
          .fillMaxSize()
          .background(
            Brush.horizontalGradient(
              colors =
                listOf(
                  BroadcastBackground.copy(alpha = 0.94f),
                  BroadcastBackground.copy(alpha = 0.78f),
                  BroadcastBackground.copy(alpha = 0.56f),
                )
            )
          )
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(16.dp)
    ) {
      val isCompactWidth = maxWidth < 680.dp

      Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // 1. Top Action Bar (Full D-Pad Left/Right + Down navigation)
        TopActionBar(
          isRefreshing = state.isRefreshingPlaylist,
          isZoomFill = state.isZoomFill,
          lastUpdated = state.lastUpdatedLabel,
          statusMessage = state.statusBannerMessage,
          buttonFocusRequesters = topActionFocusRequesters,
          downTargetFocusRequester = activeChannelFocusRequester,
          onPreviousChannel = {
            onUserInteraction()
            onPreviousChannel()
          },
          onNextChannel = {
            onUserInteraction()
            onNextChannel()
          },
          onToggleAspect = {
            onUserInteraction()
            onToggleAspect()
          },
          onRefreshPlaylist = {
            onUserInteraction()
            onRefreshPlaylist()
          },
          onOpenInfoPanel = {
            onUserInteraction()
            onSelectProgramTab(ProgramFocusTab.CURRENT)
            runCatching { currentProgramFocusRequester.requestFocus() }
          },
          onCloseOverlay = onCloseOverlay,
          onUserInteraction = onUserInteraction,
        )

        // 2. Main NexTV Split Content: Sidebar Channel List + Info & EPG Panel
        if (isCompactWidth) {
          Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            ChannelSidebar(
              state = state,
              listState = listState,
              activeChannelFocusRequester = activeChannelFocusRequester,
              topBarFocusRequester = topActionFocusRequesters[0],
              infoPanelFocusRequester = currentProgramFocusRequester,
              onSelectChannel = { index ->
                onUserInteraction()
                onSelectChannel(index)
              },
              onFocused = onUserInteraction,
              modifier = Modifier.weight(1f).fillMaxWidth(),
            )

            state.currentChannel?.let { activeChannel ->
              NexTvInfoPanel(
                channel = activeChannel,
                epg = state.currentChannelEpg,
                resolvedProgramTitle = state.resolvedProgramTitle(activeChannel),
                focusedProgramTab = state.focusedProgramTab,
                currentProgramFocusRequester = currentProgramFocusRequester,
                nextProgramFocusRequester = nextProgramFocusRequester,
                channelListFocusRequester = activeChannelFocusRequester,
                topBarFocusRequester = topActionFocusRequesters[4],
                onSelectProgramTab = onSelectProgramTab,
                onUserInteraction = onUserInteraction,
                compact = true,
              )
            }
          }
        } else {
          Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Bottom,
          ) {
            AnimatedVisibility(
              visible = state.isOverlayVisible,
              enter = slideInHorizontally { -it / 3 } + fadeIn(),
              exit = slideOutHorizontally { -it / 3 } + fadeOut(),
              modifier = Modifier.widthIn(min = 340.dp, max = 420.dp).fillMaxHeight(),
            ) {
              ChannelSidebar(
                state = state,
                listState = listState,
                activeChannelFocusRequester = activeChannelFocusRequester,
                topBarFocusRequester = topActionFocusRequesters[0],
                infoPanelFocusRequester = currentProgramFocusRequester,
                onSelectChannel = { index ->
                  onUserInteraction()
                  onSelectChannel(index)
                },
                onFocused = onUserInteraction,
                modifier = Modifier.fillMaxSize(),
              )
            }

            Box(
              modifier = Modifier.weight(1f).fillMaxHeight(),
              contentAlignment = Alignment.BottomEnd,
            ) {
              state.currentChannel?.let { activeChannel ->
                NexTvInfoPanel(
                  channel = activeChannel,
                  epg = state.currentChannelEpg,
                  resolvedProgramTitle = state.resolvedProgramTitle(activeChannel),
                  focusedProgramTab = state.focusedProgramTab,
                  currentProgramFocusRequester = currentProgramFocusRequester,
                  nextProgramFocusRequester = nextProgramFocusRequester,
                  channelListFocusRequester = activeChannelFocusRequester,
                  topBarFocusRequester = topActionFocusRequesters[4],
                  onSelectProgramTab = onSelectProgramTab,
                  onUserInteraction = onUserInteraction,
                  compact = false,
                )
              }
            }
          }
        }
      }
    }
    }
  }
}

@Composable
private fun TopActionBar(
  isRefreshing: Boolean,
  isZoomFill: Boolean,
  lastUpdated: String,
  statusMessage: String?,
  buttonFocusRequesters: List<FocusRequester>,
  downTargetFocusRequester: FocusRequester,
  onPreviousChannel: () -> Unit,
  onNextChannel: () -> Unit,
  onToggleAspect: () -> Unit,
  onRefreshPlaylist: () -> Unit,
  onOpenInfoPanel: () -> Unit,
  onCloseOverlay: () -> Unit,
  onUserInteraction: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(BroadcastSurfaceGlass)
        .border(1.dp, BroadcastBorder, RoundedCornerShape(18.dp))
        .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.weight(1f),
    ) {
      Box(
        modifier =
          Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange))),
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
                .background(BroadcastCrimson.copy(alpha = 0.25f))
                .border(1.dp, BroadcastCrimson.copy(alpha = 0.6f), RoundedCornerShape(50))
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
            ?: if (lastUpdated.isNotBlank()) "بث مباشر على الجهاز • $lastUpdated"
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

    // D-Pad Focus Group for Top Action Buttons
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.focusGroup().testTag("top_action_buttons_row"),
    ) {
      TvActionButton(
        testTag = "prev_channel_button",
        icon = Icons.Rounded.SkipPrevious,
        contentDescription = stringResource(R.string.action_prev_channel),
        focusRequester = buttonFocusRequesters[0],
        leftFocusRequester = null,
        rightFocusRequester = buttonFocusRequesters[1],
        downFocusRequester = downTargetFocusRequester,
        onClick = onPreviousChannel,
        onFocused = onUserInteraction,
      )

      TvActionButton(
        testTag = "next_channel_button",
        icon = Icons.Rounded.SkipNext,
        contentDescription = stringResource(R.string.action_next_channel),
        focusRequester = buttonFocusRequesters[1],
        leftFocusRequester = buttonFocusRequesters[0],
        rightFocusRequester = buttonFocusRequesters[2],
        downFocusRequester = downTargetFocusRequester,
        onClick = onNextChannel,
        onFocused = onUserInteraction,
      )

      TvActionButton(
        testTag = "aspect_ratio_button",
        icon = Icons.Rounded.AspectRatio,
        contentDescription = stringResource(R.string.cd_aspect_ratio),
        isActive = isZoomFill,
        focusRequester = buttonFocusRequesters[2],
        leftFocusRequester = buttonFocusRequesters[1],
        rightFocusRequester = buttonFocusRequesters[3],
        downFocusRequester = downTargetFocusRequester,
        onClick = onToggleAspect,
        onFocused = onUserInteraction,
      )

      TvActionButton(
        testTag = "refresh_playlist_button",
        icon = Icons.Rounded.Refresh,
        contentDescription = stringResource(R.string.cd_refresh_playlist),
        isLoading = isRefreshing,
        focusRequester = buttonFocusRequesters[3],
        leftFocusRequester = buttonFocusRequesters[2],
        rightFocusRequester = buttonFocusRequesters[4],
        downFocusRequester = downTargetFocusRequester,
        onClick = onRefreshPlaylist,
        onFocused = onUserInteraction,
      )

      TvActionButton(
        testTag = "info_panel_button",
        icon = Icons.Rounded.Info,
        contentDescription = stringResource(R.string.cd_info_panel),
        focusRequester = buttonFocusRequesters[4],
        leftFocusRequester = buttonFocusRequesters[3],
        rightFocusRequester = buttonFocusRequesters[5],
        downFocusRequester = downTargetFocusRequester,
        onClick = onOpenInfoPanel,
        onFocused = onUserInteraction,
      )

      TvActionButton(
        testTag = "close_overlay_button",
        icon = Icons.Rounded.Close,
        contentDescription = stringResource(R.string.cd_close_menu),
        focusRequester = buttonFocusRequesters[5],
        leftFocusRequester = buttonFocusRequesters[4],
        rightFocusRequester = null,
        downFocusRequester = downTargetFocusRequester,
        onClick = onCloseOverlay,
        onFocused = onUserInteraction,
      )
    }
  }
}

@Composable
private fun TvActionButton(
  testTag: String,
  icon: ImageVector,
  contentDescription: String,
  isActive: Boolean = false,
  isLoading: Boolean = false,
  focusRequester: FocusRequester,
  leftFocusRequester: FocusRequester?,
  rightFocusRequester: FocusRequester?,
  downFocusRequester: FocusRequester,
  onClick: () -> Unit,
  onFocused: () -> Unit,
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(if (isFocused) 1.08f else 1.0f, label = "btn_scale")

  val borderBrush =
    when {
      isFocused -> Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange))
      isActive -> Brush.linearGradient(listOf(BroadcastCrimson, BroadcastCrimson))
      else -> Brush.linearGradient(listOf(BroadcastBorder, BroadcastBorder))
    }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color =
      when {
        isFocused -> BroadcastCardFocused
        isActive -> BroadcastCrimson.copy(alpha = 0.30f)
        else -> BroadcastSurfaceElevated
      },
    border = BorderStroke(if (isFocused) 2.dp else 1.dp, borderBrush),
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .size(48.dp)
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
        }
        .focusRequester(focusRequester)
        .focusProperties {
          if (leftFocusRequester != null) left = leftFocusRequester
          if (rightFocusRequester != null) right = rightFocusRequester
          down = downFocusRequester
        }
        .onFocusChanged {
          isFocused = it.isFocused
          if (it.isFocused) onFocused()
        }
        .testTag(testTag),
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
      if (isLoading) {
        CircularProgressIndicator(
          modifier = Modifier.size(18.dp),
          strokeWidth = 2.dp,
          color = BroadcastOrange,
        )
      } else {
        Icon(
          imageVector = icon,
          contentDescription = contentDescription,
          tint = if (isFocused) Color.White else BroadcastTextPrimary,
          modifier = Modifier.size(22.dp),
        )
      }
    }
  }
}

@Composable
private fun ChannelSidebar(
  state: MubasherUiState,
  listState: androidx.compose.foundation.lazy.LazyListState,
  activeChannelFocusRequester: FocusRequester,
  topBarFocusRequester: FocusRequester,
  infoPanelFocusRequester: FocusRequester,
  onSelectChannel: (Int) -> Unit,
  onFocused: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(22.dp))
        .background(BroadcastSurfaceGlass)
        .border(1.dp, BroadcastBorder, RoundedCornerShape(22.dp))
        .padding(12.dp)
        .focusGroup()
        .testTag("channel_list_rail"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = stringResource(R.string.channels_count_label, state.channels.size),
        style = MaterialTheme.typography.labelMedium,
        color = BroadcastTextSecondary,
      )
      Text(
        text = "HD • LIVE",
        style = MaterialTheme.typography.labelSmall,
        color = BroadcastOrange,
        fontWeight = FontWeight.Bold,
      )
    }

    Spacer(modifier = Modifier.height(6.dp))

    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      itemsIndexed(
        items = state.channels,
        key = { _, ch -> ch.id },
      ) { index, channel ->
        val isSelected = index == state.currentIndex
        NexTvChannelRow(
          channel = channel,
          programTitle = state.resolvedProgramTitle(channel),
          isSelected = isSelected,
          isFirstItem = index == 0,
          focusRequester = if (isSelected) activeChannelFocusRequester else null,
          topBarFocusRequester = topBarFocusRequester,
          infoPanelFocusRequester = infoPanelFocusRequester,
          onClick = { onSelectChannel(index) },
          onFocused = onFocused,
        )
      }
    }
  }
}

@Composable
private fun NexTvChannelRow(
  channel: Channel,
  programTitle: String,
  isSelected: Boolean,
  isFirstItem: Boolean,
  focusRequester: FocusRequester?,
  topBarFocusRequester: FocusRequester,
  infoPanelFocusRequester: FocusRequester,
  onClick: () -> Unit,
  onFocused: () -> Unit,
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(if (isFocused) 1.02f else 1.0f, label = "row_scale")

  val isHighlighted = isFocused || isSelected
  val borderBrush =
    when {
      isFocused -> Brush.linearGradient(listOf(BroadcastCrimsonBright, BroadcastOrange))
      isSelected -> Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange))
      else -> Brush.linearGradient(listOf(BroadcastBorder.copy(alpha = 0.5f), BroadcastBorder.copy(alpha = 0.5f)))
    }

  val containerColor =
    when {
      isFocused -> BroadcastCardFocused
      isSelected -> BroadcastCrimson.copy(alpha = 0.16f)
      else -> BroadcastSurfaceElevated.copy(alpha = 0.65f)
    }

  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
        }
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .focusProperties {
          if (isFirstItem) up = topBarFocusRequester
          right = infoPanelFocusRequester
        }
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
        .border(if (isHighlighted) 2.dp else 1.dp, borderBrush, RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp)
        .testTag("channel_item_${channel.id}"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Channel Number Badge
    Box(
      modifier =
        Modifier
          .clip(RoundedCornerShape(8.dp))
          .background(
            if (isHighlighted) Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange))
            else Brush.linearGradient(listOf(BroadcastSurface, BroadcastSurface))
          )
          .padding(horizontal = 8.dp, vertical = 5.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = channel.number.toString().padStart(2, '0'),
        style = MaterialTheme.typography.labelMedium,
        color = if (isHighlighted) Color.White else BroadcastTextSecondary,
      )
    }

    ChannelLogoBadge(
      logoUrl = channel.logoUrl,
      channelName = channel.nameAr.ifBlank { channel.nameEn },
      size = 46.dp,
      isCircular = true,
      isHighlighted = isHighlighted,
    )

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = channel.nameAr.ifBlank { channel.nameEn },
        style = MaterialTheme.typography.titleMedium,
        color = BroadcastTextPrimary,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      // Program title directly beneath the channel name
      Text(
        text = programTitle,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isHighlighted) BroadcastOrange.copy(alpha = 0.92f) else BroadcastTextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    Box(
      modifier =
        Modifier
          .size(9.dp)
          .clip(CircleShape)
          .background(if (isSelected) BroadcastEmerald else BroadcastBorder)
    )
  }
}

@Composable
private fun NexTvInfoPanel(
  channel: Channel,
  epg: ChannelEpg?,
  resolvedProgramTitle: String,
  focusedProgramTab: ProgramFocusTab,
  currentProgramFocusRequester: FocusRequester,
  nextProgramFocusRequester: FocusRequester,
  channelListFocusRequester: FocusRequester,
  topBarFocusRequester: FocusRequester,
  onSelectProgramTab: (ProgramFocusTab) -> Unit,
  onUserInteraction: () -> Unit,
  compact: Boolean,
) {
  val nowMillis = System.currentTimeMillis()
  val currentTitle = epg?.current?.title ?: resolvedProgramTitle
  val currentDesc = epg?.current?.description?.takeIf { it.isNotBlank() }
    ?: stringResource(R.string.epg_default_current_desc)
  val nextTitle = epg?.next?.title ?: stringResource(R.string.epg_default_next)
  val nextDesc = epg?.next?.description?.takeIf { it.isNotBlank() }
    ?: stringResource(R.string.epg_default_next_desc)

  val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
  val currentTimeRange =
    epg?.current?.let {
      "${timeFormatter.format(Date(it.startMillis))} – ${timeFormatter.format(Date(it.endMillis))}"
    } ?: stringResource(R.string.live_badge)
  val nextTimeRange =
    epg?.next?.let {
      "${timeFormatter.format(Date(it.startMillis))} – ${timeFormatter.format(Date(it.endMillis))}"
    } ?: "قريباً"

  val progress = epg?.current?.progressFraction(nowMillis)

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .widthIn(max = 680.dp)
        .clip(RoundedCornerShape(22.dp))
        .background(BroadcastSurfaceGlass)
        .border(1.dp, BroadcastBorder, RoundedCornerShape(22.dp))
        .padding(if (compact) 14.dp else 18.dp)
        .focusGroup()
        .testTag("epg_info_panel"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Channel Header inside Info Panel
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ChannelLogoBadge(
        logoUrl = channel.logoUrl,
        channelName = channel.nameAr.ifBlank { channel.nameEn },
        size = if (compact) 46.dp else 56.dp,
        isCircular = true,
        isHighlighted = true,
      )

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = channel.nameAr.ifBlank { channel.nameEn },
          style = MaterialTheme.typography.titleLarge,
          color = BroadcastTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${channel.nameEn} • #${channel.number.toString().padStart(2, '0')}",
          style = MaterialTheme.typography.bodyMedium,
          color = BroadcastTextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (!compact) {
        Text(
          text = stringResource(R.string.epg_remote_hint),
          style = MaterialTheme.typography.labelSmall,
          color = BroadcastTextSecondary,
        )
      }
    }

    // Current & Next Program Interactive Cards
    // Pressing DPAD_UP opens/focuses Current Program; pressing DPAD_RIGHT switches/focuses Next Program
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ProgramDetailCard(
        label = stringResource(R.string.epg_now_label),
        timeText = currentTimeRange,
        title = currentTitle,
        description = currentDesc,
        progress = progress,
        isSelectedTab = focusedProgramTab == ProgramFocusTab.CURRENT,
        isCurrent = true,
        focusRequester = currentProgramFocusRequester,
        modifier =
          Modifier
            .weight(1f)
            .focusProperties {
              left = channelListFocusRequester
              right = nextProgramFocusRequester
              up = topBarFocusRequester
            }
            .onPreviewKeyEvent { event ->
              if (event.type == KeyEventType.KeyDown) {
                when (event.key) {
                  Key.DirectionRight -> {
                    onSelectProgramTab(ProgramFocusTab.NEXT)
                    runCatching { nextProgramFocusRequester.requestFocus() }
                    true
                  }
                  Key.DirectionUp -> {
                    if (focusedProgramTab != ProgramFocusTab.CURRENT) {
                      onSelectProgramTab(ProgramFocusTab.CURRENT)
                      true
                    } else {
                      false // allow natural D-Pad up to top action bar
                    }
                  }
                  else -> false
                }
              } else {
                false
              }
            }
            .testTag("current_program_card"),
        onFocusOrClick = {
          onUserInteraction()
          onSelectProgramTab(ProgramFocusTab.CURRENT)
        },
      )

      ProgramDetailCard(
        label = stringResource(R.string.epg_next_label),
        timeText = nextTimeRange,
        title = nextTitle,
        description = nextDesc,
        progress = null,
        isSelectedTab = focusedProgramTab == ProgramFocusTab.NEXT,
        isCurrent = false,
        focusRequester = nextProgramFocusRequester,
        modifier =
          Modifier
            .weight(1f)
            .focusProperties {
              left = currentProgramFocusRequester
              up = currentProgramFocusRequester
            }
            .onPreviewKeyEvent { event ->
              if (event.type == KeyEventType.KeyDown) {
                when (event.key) {
                  Key.DirectionUp -> {
                    onSelectProgramTab(ProgramFocusTab.CURRENT)
                    runCatching { currentProgramFocusRequester.requestFocus() }
                    true
                  }
                  else -> false
                }
              } else {
                false
              }
            }
            .testTag("next_program_card"),
        onFocusOrClick = {
          onUserInteraction()
          onSelectProgramTab(ProgramFocusTab.NEXT)
        },
      )
    }
  }
}

@Composable
private fun ProgramDetailCard(
  label: String,
  timeText: String,
  title: String,
  description: String,
  progress: Float?,
  isSelectedTab: Boolean,
  isCurrent: Boolean,
  focusRequester: FocusRequester,
  modifier: Modifier = Modifier,
  onFocusOrClick: () -> Unit,
) {
  var isFocused by remember { mutableStateOf(false) }

  val borderBrush =
    when {
      isFocused -> Brush.linearGradient(listOf(BroadcastCrimsonBright, BroadcastOrange))
      isSelectedTab -> Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange))
      else -> Brush.linearGradient(listOf(BroadcastBorder, BroadcastBorder))
    }

  Surface(
    onClick = onFocusOrClick,
    shape = RoundedCornerShape(16.dp),
    color =
      when {
        isFocused -> BroadcastCardFocused
        isSelectedTab -> BroadcastSurfaceElevated
        else -> BroadcastSurface.copy(alpha = 0.85f)
      },
    border = BorderStroke(if (isFocused || isSelectedTab) 2.dp else 1.dp, borderBrush),
    modifier =
      modifier
        .focusRequester(focusRequester)
        .onFocusChanged {
          isFocused = it.isFocused
          if (it.isFocused) onFocusOrClick()
        },
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(50))
              .background(
                if (isCurrent) BroadcastCrimson.copy(alpha = 0.25f)
                else BroadcastOrange.copy(alpha = 0.20f)
              )
              .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
          Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isCurrent) BroadcastCrimsonBright else BroadcastOrange,
            fontWeight = FontWeight.Bold,
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Schedule,
            contentDescription = null,
            tint = BroadcastTextSecondary,
            modifier = Modifier.size(13.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = timeText,
            style = MaterialTheme.typography.labelSmall,
            color = BroadcastTextSecondary,
          )
        }
      }

      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = BroadcastTextPrimary,
        fontWeight = FontWeight.SemiBold,
        maxLines = if (isFocused || isSelectedTab) 2 else 1,
        overflow = TextOverflow.Ellipsis,
      )

      if (isFocused || isSelectedTab) {
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = BroadcastTextSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (progress != null) {
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)),
          color = BroadcastOrange,
          trackColor = BroadcastBorder,
        )
      }
    }
  }
}
