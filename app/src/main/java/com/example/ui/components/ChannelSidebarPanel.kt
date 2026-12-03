package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.model.Channel
import com.example.model.PlaylistSource
import com.example.ui.CategoryKeys
import com.example.ui.MubasherUiState
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastBorder
import com.example.ui.theme.BroadcastCardFocused
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastSurfaceElevated
import com.example.ui.theme.BroadcastSurfaceGlass
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
  if (!visible) return

  val strings = LocalAppStrings.current
  val language = LocalAppLanguage.current
  val displayedChannels = state.sidebarChannels

  // Anchor physically on the LEFT side of the screen regardless of RTL/LTR locale,
  // while preserving the user's selected language LayoutDirection inside rows/cards.
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(
      modifier = modifier.fillMaxHeight(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Secondary Playlist & Category Drawer (slides in behind/beside channel list on 2nd DPAD_LEFT)
      AnimatedVisibility(
        visible = drawerVisible,
        enter = slideInHorizontally(tween(110), initialOffsetX = { -it }) + fadeIn(tween(110)),
        exit = slideOutHorizontally(tween(90), targetOffsetX = { -it }) + fadeOut(tween(90)),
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
      CompositionLocalProvider(LocalLayoutDirection provides language.layoutDirection) {
        Column(
          modifier =
            Modifier
              .widthIn(min = 280.dp, max = 340.dp)
              .fillMaxHeight()
              .background(BroadcastSurfaceGlass)
              .border(1.dp, BroadcastBorder)
              .windowInsetsPadding(WindowInsets.safeDrawing)
              .padding(horizontal = 10.dp, vertical = 12.dp)
              .focusGroup()
              .testTag("channel_sidebar_panel"),
        ) {
          val activeId = state.currentChannel?.id
          val hasActiveInList =
            remember(displayedChannels, activeId) {
              activeId != null && displayedChannels.any { it.id == activeId }
            }
          val firstChannelFocusRequester = remember { FocusRequester() }
          val lastChannelFocusRequester = remember { FocusRequester() }
          val wrapScope = rememberCoroutineScope()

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
            @OptIn(ExperimentalFoundationApi::class)
            CompositionLocalProvider(LocalBringIntoViewSpec provides EdgeOnlyBringIntoViewSpec) {
              LazyColumn(
                state = listState,
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
              ) {
                itemsIndexed(
                  items = displayedChannels,
                  key = { _, ch -> ch.id },
                ) { index, channel ->
                  val isSelected = channel.id == activeId
                  val isAnchor = if (hasActiveInList) isSelected else index == 0
                  val isFirst = index == 0
                  val isLast = index == displayedChannels.lastIndex
                  CleanNexTvChannelRow(
                    channelName = channel.displayName(language),
                    logoUrl = channel.logoUrl,
                    programTitle = programTitleProvider(channel),
                    isSelected = isSelected,
                    focusRequester = if (isAnchor) activeChannelFocusRequester else null,
                    firstFocusRequester = if (isFirst) firstChannelFocusRequester else null,
                    lastFocusRequester = if (isLast) lastChannelFocusRequester else null,
                    onWrapUpToLast =
                      if (isFirst && displayedChannels.size > 1) {
                        {
                          wrapScope.launch {
                            listState.scrollToItem(displayedChannels.lastIndex)
                            withFrameNanos { }
                            delay(16L)
                            runCatching { lastChannelFocusRequester.requestFocus() }
                          }
                        }
                      } else {
                        null
                      },
                    onWrapDownToFirst =
                      if (isLast && displayedChannels.size > 1) {
                        {
                          wrapScope.launch {
                            listState.scrollToItem(0)
                            withFrameNanos { }
                            delay(16L)
                            runCatching { firstChannelFocusRequester.requestFocus() }
                          }
                        }
                      } else {
                        null
                      },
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
  firstFocusRequester: FocusRequester?,
  lastFocusRequester: FocusRequester?,
  onWrapUpToLast: (() -> Unit)?,
  onWrapDownToFirst: (() -> Unit)?,
  onClick: () -> Unit,
  onSecondLeft: () -> Unit,
  onCloseRight: () -> Unit,
  onFocused: () -> Unit,
  testTag: String,
) {
  var isFocused by remember { mutableStateOf(false) }

  val borderColor =
    when {
      isFocused -> Color.White
      isSelected -> Color.White.copy(alpha = 0.65f)
      else -> BroadcastBorder.copy(alpha = 0.45f)
    }

  val containerColor =
    when {
      isFocused -> BroadcastCardFocused
      isSelected -> Color.White.copy(alpha = 0.10f)
      else -> BroadcastSurfaceElevated.copy(alpha = 0.60f)
    }

  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .then(if (firstFocusRequester != null) Modifier.focusRequester(firstFocusRequester) else Modifier)
        .then(if (lastFocusRequester != null) Modifier.focusRequester(lastFocusRequester) else Modifier)
        .onFocusChanged {
          isFocused = it.isFocused
          if (it.isFocused) onFocused()
        }
        .onPreviewKeyEvent { event ->
          if (event.type == KeyEventType.KeyDown) {
            when (event.key) {
              Key.DirectionUp -> {
                if (onWrapUpToLast != null) {
                  onWrapUpToLast()
                  true
                } else {
                  false
                }
              }
              Key.DirectionDown -> {
                if (onWrapDownToFirst != null) {
                  onWrapDownToFirst()
                  true
                } else {
                  false
                }
              }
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
        .clip(RoundedCornerShape(12.dp))
        .background(containerColor)
        .border(if (isFocused) 2.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 9.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ChannelLogoBadge(
      logoUrl = logoUrl,
      channelName = channelName,
      size = 44.dp,
      isCircular = true,
      isHighlighted = isFocused || isSelected,
    )

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = channelName,
        style = MaterialTheme.typography.titleMedium,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = programTitle,
        style = MaterialTheme.typography.bodySmall,
        color = if (isFocused) Color.White.copy(alpha = 0.88f) else BroadcastTextSecondary,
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
        .widthIn(min = 230.dp, max = 275.dp)
        .fillMaxHeight()
        .background(Color(0xF5090A0D))
        .border(1.dp, BroadcastBorder)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 12.dp, vertical = 14.dp)
        .verticalScroll(rememberScrollState())
        .focusGroup()
        .testTag("playlist_category_drawer"),
    verticalArrangement = Arrangement.spacedBy(7.dp),
  ) {
    Text(
      text = strings.customPlaylistsHeader,
      style = MaterialTheme.typography.labelMedium,
      color = Color.White,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 6.dp),
    )

    playlists.forEach { source ->
      val isActive = source.id == activePlaylistId
      DrawerItemRow(
        label = source.name,
        isSelected = isActive,
        iconPainter = painterResource(R.drawable.ic_playlist_play),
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
      color = BroadcastBorder,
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
          CategoryKeys.NEWS -> strings.newsCategory
          CategoryKeys.SNRT_MAROC -> strings.snrtMarocCategory
          CategoryKeys.FRANCE_TNT -> strings.franceTntCategory
          else -> category
        }
      DrawerItemRow(
        label = label,
        isSelected = isSelected,
        iconPainter =
          if (category == CategoryKeys.FAVORITES) rememberVectorPainter(Icons.Rounded.Star)
          else null,
        iconTint = if (category == CategoryKeys.FAVORITES) BroadcastAmber else Color.White,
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
      color = BroadcastTextSecondary,
      modifier = Modifier.padding(top = 6.dp, start = 6.dp, end = 6.dp),
    )
  }
}

@Composable
private fun DrawerItemRow(
  label: String,
  isSelected: Boolean,
  iconPainter: Painter?,
  iconTint: Color = Color.White,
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
    shape = RoundedCornerShape(10.dp),
    color =
      when {
        isFocused -> BroadcastCardFocused
        isSelected -> Color.White.copy(alpha = 0.14f)
        else -> BroadcastSurfaceElevated
      },
    border =
      BorderStroke(
        width = if (isFocused || isSelected) 1.5.dp else 1.dp,
        color = if (isFocused) Color.White else if (isSelected) Color.White.copy(alpha = 0.65f) else BroadcastBorder,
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
      if (iconPainter != null) {
        Icon(
          painter = iconPainter,
          contentDescription = null,
          tint = if (isSelected || isFocused) iconTint else BroadcastTextSecondary,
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
