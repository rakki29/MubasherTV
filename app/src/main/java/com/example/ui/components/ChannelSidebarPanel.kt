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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.model.Channel
import com.example.model.PlaylistSource
import com.example.ui.CategoryKeys
import com.example.ui.MubasherUiState
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastBorder
import com.example.ui.theme.BroadcastCardFocused
import com.example.ui.theme.BroadcastCrimson
import com.example.ui.theme.BroadcastCrimsonBright
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastOrange
import com.example.ui.theme.BroadcastSurfaceElevated
import com.example.ui.theme.BroadcastSurfaceGlass
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary

@Composable
fun ChannelSidebarPanel(
  visible: Boolean,
  drawerVisible: Boolean,
  state: MubasherUiState,
  listState: LazyListState,
  activeChannelFocusRequester: FocusRequester,
  drawerFocusRequester: FocusRequester,
  programTitleProvider: (Channel) -> String,
  onSelectChannelId: (String) -> Unit,
  onSecondDpadLeft: () -> Unit,
  onStepBackToChannels: () -> Unit,
  onCloseSidebar: () -> Unit,
  onSelectPlaylist: (String) -> Unit,
  onSelectCategory: (String) -> Unit,
  onUserInteraction: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAppStrings.current
  val language = LocalAppLanguage.current
  val displayedChannels = state.sidebarChannels

  // Anchor physically on the LEFT side of the screen regardless of RTL/LTR locale,
  // while restoring the user's selected language LayoutDirection inside rows/cards.
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(
      modifier = modifier.fillMaxHeight(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Secondary Playlist & Category Drawer (slides in behind/beside channel list on 2nd DPAD_LEFT)
      AnimatedVisibility(
        visible = visible && drawerVisible,
        enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
        exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
        modifier = Modifier.fillMaxHeight(),
      ) {
        CompositionLocalProvider(LocalLayoutDirection provides language.layoutDirection) {
          PlaylistCategoryDrawer(
            playlists = state.playlistSources,
            activePlaylistId = state.activePlaylistId,
            categories = state.availableCategories,
            selectedCategory = state.selectedCategory,
            drawerFocusRequester = drawerFocusRequester,
            channelListFocusRequester = activeChannelFocusRequester,
            onSelectPlaylist = onSelectPlaylist,
            onSelectCategory = onSelectCategory,
            onStepBackToChannels = onStepBackToChannels,
            onUserInteraction = onUserInteraction,
          )
        }
      }

      // Clean Primary Vertical Channel List (1st DPAD_LEFT)
      // Strictly clean: ONLY Channel Logo, Channel Name, and Current Program underneath.
      AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
        exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
        modifier = Modifier.fillMaxHeight(),
      ) {
        CompositionLocalProvider(LocalLayoutDirection provides language.layoutDirection) {
          Column(
            modifier =
              Modifier
                .widthIn(min = 290.dp, max = 355.dp)
                .fillMaxHeight()
                .background(
                  Brush.verticalGradient(
                    colors =
                      listOf(
                        Color(0xF2070A12),
                        BroadcastSurfaceGlass.copy(alpha = 0.94f),
                      )
                  )
                )
                .border(1.dp, BroadcastBorder.copy(alpha = 0.7f))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 14.dp)
                .focusGroup()
                .testTag("channel_sidebar_panel"),
          ) {
            val activeId = state.currentChannel?.id
            if (displayedChannels.isEmpty()) {
              Box(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(16.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = strings.favoritesCategory,
                  style = MaterialTheme.typography.bodyMedium,
                  color = BroadcastTextSecondary,
                )
              }
            } else {
              LazyColumn(
                state = listState,
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
              ) {
                itemsIndexed(
                  items = displayedChannels,
                  key = { _, ch -> ch.id },
                ) { index, channel ->
                  val isSelected = channel.id == activeId
                  val isAnchor = isSelected || (activeId == null && index == 0)
                  CleanNexTvChannelRow(
                    channelName = channel.displayName(language),
                    logoUrl = channel.logoUrl,
                    programTitle = programTitleProvider(channel),
                    isSelected = isSelected,
                    focusRequester = if (isAnchor) activeChannelFocusRequester else null,
                    onClick = {
                      onUserInteraction()
                      onSelectChannelId(channel.id)
                    },
                    onSecondLeft = {
                      onUserInteraction()
                      onSecondDpadLeft()
                    },
                    onCloseRight = onCloseSidebar,
                    onFocused = onUserInteraction,
                    testTag = "sidebar_channel_${channel.id}",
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
private fun CleanNexTvChannelRow(
  channelName: String,
  logoUrl: String,
  programTitle: String,
  isSelected: Boolean,
  focusRequester: FocusRequester?,
  onClick: () -> Unit,
  onSecondLeft: () -> Unit,
  onCloseRight: () -> Unit,
  onFocused: () -> Unit,
  testTag: String,
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(if (isFocused) 1.03f else 1.0f, label = "clean_row_scale")
  val isHighlighted = isFocused || isSelected

  val borderBrush =
    when {
      isFocused -> Brush.linearGradient(listOf(BroadcastCrimsonBright, BroadcastOrange))
      isSelected -> Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange))
      else -> Brush.linearGradient(listOf(BroadcastBorder.copy(alpha = 0.4f), BroadcastBorder.copy(alpha = 0.4f)))
    }

  val containerColor =
    when {
      isFocused -> BroadcastCardFocused
      isSelected -> BroadcastCrimson.copy(alpha = 0.18f)
      else -> BroadcastSurfaceElevated.copy(alpha = 0.52f)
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
        .onFocusChanged {
          isFocused = it.isFocused
          if (it.isFocused) onFocused()
        }
        .onPreviewKeyEvent { event ->
          if (event.type == KeyEventType.KeyDown) {
            when (event.key) {
              Key.DirectionLeft -> {
                onSecondLeft()
                true
              }
              Key.DirectionRight -> {
                onCloseRight()
                true
              }
              else -> false
            }
          } else {
            false
          }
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
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ChannelLogoBadge(
      logoUrl = logoUrl,
      channelName = channelName,
      size = 46.dp,
      isCircular = true,
      isHighlighted = isHighlighted,
    )

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = channelName,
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
  }
}

@Composable
private fun PlaylistCategoryDrawer(
  playlists: List<PlaylistSource>,
  activePlaylistId: String,
  categories: List<String>,
  selectedCategory: String,
  drawerFocusRequester: FocusRequester,
  channelListFocusRequester: FocusRequester,
  onSelectPlaylist: (String) -> Unit,
  onSelectCategory: (String) -> Unit,
  onStepBackToChannels: () -> Unit,
  onUserInteraction: () -> Unit,
) {
  val strings = LocalAppStrings.current

  Column(
    modifier =
      Modifier
        .widthIn(min = 240.dp, max = 285.dp)
        .fillMaxHeight()
        .background(Color(0xF705080F))
        .border(1.dp, BroadcastBorder)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 12.dp, vertical = 16.dp)
        .verticalScroll(rememberScrollState())
        .focusGroup()
        .testTag("playlist_category_drawer"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = strings.customPlaylistsHeader,
      style = MaterialTheme.typography.labelMedium,
      color = BroadcastOrange,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 6.dp),
    )

    playlists.forEach { source ->
      val isActive = source.id == activePlaylistId
      DrawerItemRow(
        label = source.name,
        isSelected = isActive,
        icon = Icons.Rounded.PlaylistPlay,
        focusRequester = if (isActive) drawerFocusRequester else null,
        channelListFocusRequester = channelListFocusRequester,
        onStepRight = onStepBackToChannels,
        onClick = {
          onUserInteraction()
          onSelectPlaylist(source.id)
        },
        onFocused = onUserInteraction,
        testTag = "drawer_playlist_${source.id}",
      )
    }

    HorizontalDivider(
      color = BroadcastBorder.copy(alpha = 0.6f),
      modifier = Modifier.padding(vertical = 6.dp),
    )

    Text(
      text = strings.categoriesHeader,
      style = MaterialTheme.typography.labelMedium,
      color = BroadcastTextSecondary,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 6.dp),
    )

    categories.forEach { category ->
      val isSelected = category == selectedCategory
      val label =
        when (category) {
          CategoryKeys.ALL -> strings.allChannelsCategory
          CategoryKeys.FAVORITES -> strings.favoritesCategory
          else -> category
        }
      DrawerItemRow(
        label = label,
        isSelected = isSelected,
        icon = if (category == CategoryKeys.FAVORITES) Icons.Rounded.Star else null,
        iconTint = if (category == CategoryKeys.FAVORITES) BroadcastAmber else BroadcastEmerald,
        focusRequester = null,
        channelListFocusRequester = channelListFocusRequester,
        onStepRight = onStepBackToChannels,
        onClick = {
          onUserInteraction()
          onSelectCategory(category)
        },
        onFocused = onUserInteraction,
        testTag = "drawer_category_$category",
      )
    }

    Text(
      text = strings.drawerHint,
      style = MaterialTheme.typography.labelSmall,
      color = BroadcastTextSecondary.copy(alpha = 0.75f),
      modifier = Modifier.padding(top = 8.dp, start = 6.dp, end = 6.dp),
    )
  }
}

@Composable
private fun DrawerItemRow(
  label: String,
  isSelected: Boolean,
  icon: androidx.compose.ui.graphics.vector.ImageVector?,
  iconTint: Color = BroadcastOrange,
  focusRequester: FocusRequester?,
  channelListFocusRequester: FocusRequester,
  onStepRight: () -> Unit,
  onClick: () -> Unit,
  onFocused: () -> Unit,
  testTag: String,
) {
  var isFocused by remember { mutableStateOf(false) }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color =
      when {
        isFocused -> BroadcastCardFocused
        isSelected -> BroadcastCrimson.copy(alpha = 0.22f)
        else -> BroadcastSurfaceElevated.copy(alpha = 0.65f)
      },
    border =
      BorderStroke(
        width = if (isFocused || isSelected) 1.5.dp else 1.dp,
        color = if (isFocused) BroadcastOrange else if (isSelected) BroadcastCrimson else BroadcastBorder,
      ),
    modifier =
      Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .focusProperties { right = channelListFocusRequester }
        .onPreviewKeyEvent { event ->
          if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
            onStepRight()
            true
          } else {
            false
          }
        }
        .onFocusChanged {
          isFocused = it.isFocused
          if (it.isFocused) onFocused()
        }
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = if (isSelected) iconTint else BroadcastTextSecondary,
          modifier = Modifier.size(18.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isFocused || isSelected) Color.White else BroadcastTextPrimary,
        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (isSelected) {
        Icon(
          imageVector = Icons.Rounded.Check,
          contentDescription = null,
          tint = BroadcastEmerald,
          modifier = Modifier.size(16.dp),
        )
      }
    }
  }
}
