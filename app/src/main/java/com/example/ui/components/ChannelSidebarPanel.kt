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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Channel
import com.example.ui.MubasherUiState
import com.example.ui.theme.BroadcastAmber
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

@Composable
fun ChannelSidebarPanel(
  visible: Boolean,
  state: MubasherUiState,
  listState: LazyListState,
  activeChannelFocusRequester: FocusRequester,
  bottomBarFocusRequester: FocusRequester,
  programTitleProvider: (Channel) -> String,
  onSelectChannelId: (String) -> Unit,
  onSelectFilter: (Boolean) -> Unit,
  onRefreshPlaylist: () -> Unit,
  onCloseSidebar: () -> Unit,
  onUserInteraction: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val displayedChannels = state.sidebarChannels
  val allTabFocusRequester = remember { FocusRequester() }
  val favTabFocusRequester = remember { FocusRequester() }
  val refreshFocusRequester = remember { FocusRequester() }
  val closeFocusRequester = remember { FocusRequester() }

  AnimatedVisibility(
    visible = visible,
    enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
    exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
    modifier = modifier.fillMaxHeight(),
  ) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Column(
        modifier =
          Modifier
            .widthIn(min = 310.dp, max = 385.dp)
            .fillMaxHeight()
            .background(
              Brush.horizontalGradient(
                colors =
                  listOf(
                    Color(0xF5070A12),
                    BroadcastSurfaceGlass.copy(alpha = 0.94f),
                  )
              )
            )
            .border(1.dp, BroadcastBorder)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 14.dp, vertical = 14.dp)
            .focusGroup()
            .testTag("channel_sidebar_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Sidebar Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(
              modifier =
                Modifier
                  .size(36.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange))),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.LiveTv,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
              )
            }
            Column {
              Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                color = BroadcastTextPrimary,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = stringResource(R.string.channels_count_label, displayedChannels.size),
                style = MaterialTheme.typography.labelSmall,
                color = BroadcastTextSecondary,
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SidebarIconChip(
              testTag = "sidebar_refresh_button",
              focusRequester = refreshFocusRequester,
              leftFocusRequester = favTabFocusRequester,
              rightFocusRequester = closeFocusRequester,
              downFocusRequester = activeChannelFocusRequester,
              onClick = {
                onUserInteraction()
                onRefreshPlaylist()
              },
              onFocused = onUserInteraction,
            ) {
              if (state.isRefreshingPlaylist) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                  color = BroadcastOrange,
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.Refresh,
                  contentDescription = stringResource(R.string.cd_refresh_playlist),
                  tint = BroadcastTextPrimary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }

            SidebarIconChip(
              testTag = "sidebar_close_button",
              focusRequester = closeFocusRequester,
              leftFocusRequester = refreshFocusRequester,
              rightFocusRequester = bottomBarFocusRequester,
              downFocusRequester = activeChannelFocusRequester,
              onClick = onCloseSidebar,
              onFocused = onUserInteraction,
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.action_close),
                tint = BroadcastTextPrimary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }

        // All / Favorites Filter Row
        Row(
          modifier = Modifier.fillMaxWidth().focusGroup(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterTabButton(
            label = stringResource(R.string.filter_all_channels),
            selected = !state.showFavoritesOnly,
            testTag = "filter_all_tab",
            focusRequester = allTabFocusRequester,
            rightFocusRequester = favTabFocusRequester,
            downFocusRequester = activeChannelFocusRequester,
            onClick = {
              onUserInteraction()
              onSelectFilter(false)
            },
            onFocused = onUserInteraction,
            modifier = Modifier.weight(1f),
          )
          FilterTabButton(
            label = stringResource(R.string.filter_favorite_channels),
            selected = state.showFavoritesOnly,
            testTag = "filter_favorites_tab",
            focusRequester = favTabFocusRequester,
            leftFocusRequester = allTabFocusRequester,
            rightFocusRequester = refreshFocusRequester,
            downFocusRequester = activeChannelFocusRequester,
            onClick = {
              onUserInteraction()
              onSelectFilter(true)
            },
            onFocused = onUserInteraction,
            modifier = Modifier.weight(1f),
          )
        }

        // Vertical Channel List
        if (displayedChannels.isEmpty()) {
          Box(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = stringResource(R.string.empty_favorites_hint),
              style = MaterialTheme.typography.bodyMedium,
              color = BroadcastTextSecondary,
              textAlign = TextAlign.Center,
            )
          }
        } else {
          val activeId = state.currentChannel?.id
          LazyColumn(
            state = listState,
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
          ) {
            itemsIndexed(
              items = displayedChannels,
              key = { _, ch -> ch.id },
            ) { index, channel ->
              val isSelected = channel.id == activeId
              val isFavorite = channel.id in state.favoriteIds
              SidebarChannelRow(
                channel = channel,
                programTitle = programTitleProvider(channel),
                isSelected = isSelected,
                isFavorite = isFavorite,
                isFirstItem = index == 0,
                focusRequester =
                  if (isSelected || (activeId == null && index == 0)) activeChannelFocusRequester
                  else null,
                upFocusRequester = if (index == 0) allTabFocusRequester else null,
                rightFocusRequester = bottomBarFocusRequester,
                onClick = {
                  onUserInteraction()
                  onSelectChannelId(channel.id)
                },
                onFocused = onUserInteraction,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SidebarChannelRow(
  channel: Channel,
  programTitle: String,
  isSelected: Boolean,
  isFavorite: Boolean,
  isFirstItem: Boolean,
  focusRequester: FocusRequester?,
  upFocusRequester: FocusRequester?,
  rightFocusRequester: FocusRequester,
  onClick: () -> Unit,
  onFocused: () -> Unit,
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(if (isFocused) 1.02f else 1.0f, label = "sidebar_row_scale")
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
      isSelected -> BroadcastCrimson.copy(alpha = 0.18f)
      else -> BroadcastSurfaceElevated.copy(alpha = 0.60f)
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
          if (isFirstItem && upFocusRequester != null) up = upFocusRequester
          right = rightFocusRequester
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
        .padding(horizontal = 10.dp, vertical = 9.dp)
        .testTag("sidebar_channel_${channel.id}"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Channel Number
    Box(
      modifier =
        Modifier
          .clip(RoundedCornerShape(8.dp))
          .background(
            if (isHighlighted) Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange))
            else Brush.linearGradient(listOf(BroadcastSurface, BroadcastSurface))
          )
          .padding(horizontal = 7.dp, vertical = 4.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = channel.number.toString().padStart(2, '0'),
        style = MaterialTheme.typography.labelMedium,
        color = if (isHighlighted) Color.White else BroadcastTextSecondary,
      )
    }

    // Channel Logo
    ChannelLogoBadge(
      logoUrl = channel.logoUrl,
      channelName = channel.nameAr.ifBlank { channel.nameEn },
      size = 44.dp,
      isCircular = true,
      isHighlighted = isHighlighted,
    )

    // Channel Name & Program Name beneath it
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = channel.nameAr.ifBlank { channel.nameEn },
        style = MaterialTheme.typography.titleMedium,
        color = BroadcastTextPrimary,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = programTitle,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isHighlighted) BroadcastOrange.copy(alpha = 0.94f) else BroadcastTextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (isFavorite) {
      Icon(
        imageVector = Icons.Rounded.Star,
        contentDescription = null,
        tint = BroadcastAmber,
        modifier = Modifier.size(16.dp),
      )
    } else {
      Box(
        modifier =
          Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(if (isSelected) BroadcastEmerald else BroadcastBorder)
      )
    }
  }
}

@Composable
private fun FilterTabButton(
  label: String,
  selected: Boolean,
  testTag: String,
  focusRequester: FocusRequester,
  leftFocusRequester: FocusRequester? = null,
  rightFocusRequester: FocusRequester? = null,
  downFocusRequester: FocusRequester,
  onClick: () -> Unit,
  onFocused: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var isFocused by remember { mutableStateOf(false) }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(10.dp),
    color =
      when {
        isFocused -> BroadcastCardFocused
        selected -> BroadcastCrimson.copy(alpha = 0.25f)
        else -> BroadcastSurfaceElevated.copy(alpha = 0.7f)
      },
    border =
      BorderStroke(
        width = if (isFocused || selected) 1.5.dp else 1.dp,
        color = if (isFocused) BroadcastOrange else if (selected) BroadcastCrimson else BroadcastBorder,
      ),
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .height(42.dp)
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
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (isFocused || selected) Color.White else BroadcastTextSecondary,
      )
    }
  }
}

@Composable
private fun SidebarIconChip(
  testTag: String,
  focusRequester: FocusRequester,
  leftFocusRequester: FocusRequester?,
  rightFocusRequester: FocusRequester?,
  downFocusRequester: FocusRequester,
  onClick: () -> Unit,
  onFocused: () -> Unit,
  content: @Composable () -> Unit,
) {
  var isFocused by remember { mutableStateOf(false) }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(10.dp),
    color = if (isFocused) BroadcastCardFocused else BroadcastSurfaceElevated,
    border = BorderStroke(if (isFocused) 2.dp else 1.dp, if (isFocused) BroadcastOrange else BroadcastBorder),
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .size(40.dp)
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
      content()
    }
  }
}
