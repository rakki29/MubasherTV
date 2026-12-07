package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.model.CatchUpChannel
import com.example.model.CatchUpEpisode
import com.example.model.CatchUpShow
import com.example.player.PlaybackProgressState
import com.example.player.PlaybackStatus
import com.example.ui.MubasherUiState
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastBackground
import com.example.ui.theme.BroadcastBorder
import com.example.ui.theme.BroadcastCardFocused
import com.example.ui.theme.BroadcastCrimson
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastSurfaceElevated
import com.example.ui.theme.BroadcastSurfaceGlass
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.util.UiSoundEffects
import kotlinx.coroutines.delay

@Composable
fun CatchUpScreenOverlay(
  visible: Boolean,
  state: MubasherUiState,
  onSelectChannel: (CatchUpChannel) -> Unit,
  onSelectShow: (CatchUpShow) -> Unit,
  onWatchEpisode: (CatchUpEpisode) -> Unit,
  onRefresh: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (!visible) return

  val strings = LocalAppStrings.current
  val language = LocalAppLanguage.current
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  var compactStep by remember { mutableIntStateOf(0) }

  val channelsFocusRequester = remember { FocusRequester() }
  val showsFocusRequester = remember { FocusRequester() }
  val episodesFocusRequester = remember { FocusRequester() }

  LaunchedEffect(visible) {
    if (visible) {
      delay(40L)
      runCatching { channelsFocusRequester.requestFocus() }
    }
  }

  BoxWithConstraints(
    modifier =
      modifier
        .fillMaxSize()
        .background(BroadcastBackground.copy(alpha = 0.96f))
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = {},
        )
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(16.dp)
        .testTag("catchup_screen_overlay"),
  ) {
    val isCompact = maxWidth < 720.dp

    BackHandler(enabled = true) {
      if (isCompact && compactStep > 0) {
        compactStep -= 1
      } else {
        onClose()
      }
    }

    Column(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Top Header Bar
      Row(
        modifier = Modifier.fillMaxWidth(),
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
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(BroadcastAmber.copy(alpha = 0.16f))
                .border(1.dp, BroadcastAmber.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_catchup),
              contentDescription = strings.catchUpTitle,
              tint = BroadcastAmber,
              modifier = Modifier.size(22.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = strings.catchUpTitle,
              style = MaterialTheme.typography.titleLarge,
              color = BroadcastTextPrimary,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = strings.catchUpSubtitle,
              style = MaterialTheme.typography.bodySmall,
              color = BroadcastTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CatchUpHeaderButton(
            label = strings.catchUpRefresh,
            iconPainter = rememberVectorPainter(Icons.Rounded.Refresh),
            onClick = onRefresh,
            testTag = "catchup_refresh_button",
          )
          CatchUpHeaderButton(
            label = strings.actionClose,
            iconPainter = rememberVectorPainter(Icons.Rounded.Close),
            onClick = onClose,
            testTag = "catchup_close_button",
          )
        }
      }

      if (state.isCatchUpResolvingVideo) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(BroadcastAmber.copy(alpha = 0.14f))
              .border(1.dp, BroadcastAmber.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
              .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = BroadcastAmber,
          )
          Text(
            text = strings.catchUpResolvingVideo,
            style = MaterialTheme.typography.bodyMedium,
            color = BroadcastTextPrimary,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      if (isCompact) {
        // Mobile Compact Step Header
        if (compactStep > 0) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CatchUpHeaderButton(
              label =
                if (compactStep == 1) strings.catchUpBackToChannels
                else strings.catchUpBackToShows,
              iconPainter = rememberVectorPainter(Icons.Rounded.Close),
              onClick = { compactStep -= 1 },
              testTag = "catchup_compact_back_button",
            )
            val crumbTitle =
              when (compactStep) {
                1 -> state.selectedCatchUpChannel?.displayName(language).orEmpty()
                else -> state.selectedCatchUpShow?.displayTitle(language).orEmpty()
              }
            Text(
              text = crumbTitle,
              style = MaterialTheme.typography.titleMedium,
              color = BroadcastAmber,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
          }
        }

        when (compactStep) {
          0 ->
            CatchUpChannelsPane(
              channels = state.catchUpChannels,
              selectedChannel = state.selectedCatchUpChannel,
              language = language,
              isRtl = isRtl,
              firstItemFocusRequester = channelsFocusRequester,
              nextPaneFocusRequester = showsFocusRequester,
              onSelectChannel = { ch ->
                onSelectChannel(ch)
                compactStep = 1
              },
              modifier = Modifier.fillMaxWidth().weight(1f),
            )
          1 ->
            CatchUpShowsPane(
              shows = state.catchUpShows,
              selectedShow = state.selectedCatchUpShow,
              isLoading = state.isCatchUpLoadingShows,
              language = language,
              isRtl = isRtl,
              firstItemFocusRequester = showsFocusRequester,
              prevPaneFocusRequester = channelsFocusRequester,
              nextPaneFocusRequester = episodesFocusRequester,
              onSelectShow = { show ->
                onSelectShow(show)
                compactStep = 2
              },
              modifier = Modifier.fillMaxWidth().weight(1f),
            )
          else ->
            CatchUpEpisodesPane(
              episodes = state.catchUpEpisodes,
              isLoading = state.isCatchUpLoadingEpisodes,
              isRtl = isRtl,
              firstItemFocusRequester = episodesFocusRequester,
              prevPaneFocusRequester = showsFocusRequester,
              onWatchEpisode = onWatchEpisode,
              modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
      } else {
        // Wide / TV 3-Pane Catch-Up Hub: Channels -> Famous Shows & News -> Episodes
        Row(
          modifier = Modifier.fillMaxWidth().weight(1f),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CatchUpChannelsPane(
            channels = state.catchUpChannels,
            selectedChannel = state.selectedCatchUpChannel,
            language = language,
            isRtl = isRtl,
            firstItemFocusRequester = channelsFocusRequester,
            nextPaneFocusRequester = showsFocusRequester,
            onSelectChannel = onSelectChannel,
            modifier = Modifier.weight(0.24f).fillMaxHeight(),
          )

          CatchUpShowsPane(
            shows = state.catchUpShows,
            selectedShow = state.selectedCatchUpShow,
            isLoading = state.isCatchUpLoadingShows,
            language = language,
            isRtl = isRtl,
            firstItemFocusRequester = showsFocusRequester,
            prevPaneFocusRequester = channelsFocusRequester,
            nextPaneFocusRequester = episodesFocusRequester,
            onSelectShow = onSelectShow,
            modifier = Modifier.weight(0.32f).fillMaxHeight(),
          )

          CatchUpEpisodesPane(
            episodes = state.catchUpEpisodes,
            isLoading = state.isCatchUpLoadingEpisodes,
            isRtl = isRtl,
            firstItemFocusRequester = episodesFocusRequester,
            prevPaneFocusRequester = showsFocusRequester,
            onWatchEpisode = onWatchEpisode,
            modifier = Modifier.weight(0.44f).fillMaxHeight(),
          )
        }
      }
    }
  }
}

@Composable
private fun CatchUpChannelsPane(
  channels: List<CatchUpChannel>,
  selectedChannel: CatchUpChannel?,
  language: AppLanguage,
  isRtl: Boolean,
  firstItemFocusRequester: FocusRequester,
  nextPaneFocusRequester: FocusRequester,
  onSelectChannel: (CatchUpChannel) -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAppStrings.current
  val context = LocalContext.current
  val forwardKey = if (isRtl) Key.DirectionLeft else Key.DirectionRight

  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(16.dp))
        .background(BroadcastSurfaceGlass)
        .border(1.dp, BroadcastBorder, RoundedCornerShape(16.dp))
        .padding(12.dp)
        .focusGroup()
        .testTag("catchup_channels_pane"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = strings.catchUpChannelsHeader,
      style = MaterialTheme.typography.titleSmall,
      color = BroadcastAmber,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 4.dp),
    )

    @OptIn(ExperimentalFoundationApi::class)
    CompositionLocalProvider(LocalBringIntoViewSpec provides EdgeOnlyBringIntoViewSpec) {
      LazyColumn(
        contentPadding = PaddingValues(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        itemsIndexed(channels, key = { _, ch -> ch.id }) { index, ch ->
          val isSelected = selectedChannel?.id == ch.id
          val isAnchor = if (selectedChannel != null) isSelected else index == 0
          var isFocused by remember { mutableStateOf(false) }

          Surface(
            onClick = { onSelectChannel(ch) },
            shape = RoundedCornerShape(12.dp),
            color =
              when {
                isFocused -> BroadcastCardFocused
                isSelected -> Color.White.copy(alpha = 0.14f)
                else -> BroadcastSurfaceElevated.copy(alpha = 0.72f)
              },
            border =
              BorderStroke(
                width = if (isFocused) 2.dp else if (isSelected) 1.5.dp else 1.dp,
                color =
                  when {
                    isFocused -> Color.White
                    isSelected -> BroadcastAmber
                    else -> BroadcastBorder
                  },
              ),
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .then(if (isAnchor) Modifier.focusRequester(firstItemFocusRequester) else Modifier)
                .focusProperties {
                  if (isRtl) left = nextPaneFocusRequester else right = nextPaneFocusRequester
                }
                .onFocusChanged {
                  isFocused = it.isFocused
                  if (it.isFocused) UiSoundEffects.playFocusTick(context)
                }
                .onPreviewKeyEvent { ev ->
                  if (ev.type == KeyEventType.KeyDown && ev.key == forwardKey) {
                    runCatching { nextPaneFocusRequester.requestFocus() }
                    true
                  } else {
                    false
                  }
                }
                .testTag("catchup_channel_${ch.id}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              ChannelLogoBadge(
                logoUrl = ch.logoUrl,
                channelName = ch.displayName(language),
                size = 40.dp,
                isCircular = true,
                isHighlighted = isSelected || isFocused,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = ch.displayName(language),
                  style = MaterialTheme.typography.titleSmall,
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = ch.countryCode,
                  style = MaterialTheme.typography.labelSmall,
                  color = BroadcastTextSecondary,
                )
              }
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
      }
    }
  }
}

@Composable
private fun CatchUpShowsPane(
  shows: List<CatchUpShow>,
  selectedShow: CatchUpShow?,
  isLoading: Boolean,
  language: AppLanguage,
  isRtl: Boolean,
  firstItemFocusRequester: FocusRequester,
  prevPaneFocusRequester: FocusRequester,
  nextPaneFocusRequester: FocusRequester,
  onSelectShow: (CatchUpShow) -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAppStrings.current
  val context = LocalContext.current
  val forwardKey = if (isRtl) Key.DirectionLeft else Key.DirectionRight
  val backKey = if (isRtl) Key.DirectionRight else Key.DirectionLeft

  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(16.dp))
        .background(BroadcastSurfaceGlass)
        .border(1.dp, BroadcastBorder, RoundedCornerShape(16.dp))
        .padding(12.dp)
        .focusGroup()
        .testTag("catchup_shows_pane"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = strings.catchUpShowsHeader,
      style = MaterialTheme.typography.titleSmall,
      color = BroadcastAmber,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 4.dp),
    )

    if (isLoading && shows.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          CircularProgressIndicator(color = BroadcastAmber, strokeWidth = 2.5.dp)
          Text(
            text = strings.catchUpLoadingShows,
            style = MaterialTheme.typography.bodyMedium,
            color = BroadcastTextSecondary,
          )
        }
      }
    } else if (shows.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Text(
          text = strings.catchUpEmptyShows,
          style = MaterialTheme.typography.bodyMedium,
          color = BroadcastTextSecondary,
        )
      }
    } else {
      @OptIn(ExperimentalFoundationApi::class)
      CompositionLocalProvider(LocalBringIntoViewSpec provides EdgeOnlyBringIntoViewSpec) {
        LazyColumn(
          contentPadding = PaddingValues(vertical = 2.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          itemsIndexed(shows, key = { _, sh -> sh.id }) { index, show ->
            val isSelected = selectedShow?.id == show.id
            val isAnchor = if (selectedShow != null) isSelected else index == 0
            var isFocused by remember { mutableStateOf(false) }

            Surface(
              onClick = { onSelectShow(show) },
              shape = RoundedCornerShape(12.dp),
              color =
                when {
                  isFocused -> BroadcastCardFocused
                  isSelected -> Color.White.copy(alpha = 0.14f)
                  else -> BroadcastSurfaceElevated.copy(alpha = 0.72f)
                },
              border =
                BorderStroke(
                  width = if (isFocused) 2.dp else if (isSelected) 1.5.dp else 1.dp,
                  color =
                    when {
                      isFocused -> Color.White
                      isSelected -> BroadcastAmber
                      else -> BroadcastBorder
                    },
                ),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .minimumInteractiveComponentSize()
                  .then(if (isAnchor) Modifier.focusRequester(firstItemFocusRequester) else Modifier)
                  .focusProperties {
                    if (isRtl) {
                      right = prevPaneFocusRequester
                      left = nextPaneFocusRequester
                    } else {
                      left = prevPaneFocusRequester
                      right = nextPaneFocusRequester
                    }
                  }
                  .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) UiSoundEffects.playFocusTick(context)
                  }
                  .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown) {
                      when (ev.key) {
                        backKey -> {
                          runCatching { prevPaneFocusRequester.requestFocus() }
                          true
                        }
                        forwardKey -> {
                          runCatching { nextPaneFocusRequester.requestFocus() }
                          true
                        }
                        else -> false
                      }
                    } else {
                      false
                    }
                  }
                  .testTag("catchup_show_${show.id}"),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Box(
                    modifier =
                      Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (show.isNewsBulletin) BroadcastCrimson else BroadcastAmber),
                  )
                  Text(
                    text = show.displayTitle(language),
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                }
                if (show.description.isNotBlank()) {
                  Text(
                    text = show.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = BroadcastTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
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
private fun CatchUpEpisodesPane(
  episodes: List<CatchUpEpisode>,
  isLoading: Boolean,
  isRtl: Boolean,
  firstItemFocusRequester: FocusRequester,
  prevPaneFocusRequester: FocusRequester,
  onWatchEpisode: (CatchUpEpisode) -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAppStrings.current
  val context = LocalContext.current
  val backKey = if (isRtl) Key.DirectionRight else Key.DirectionLeft

  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(16.dp))
        .background(BroadcastSurfaceGlass)
        .border(1.dp, BroadcastBorder, RoundedCornerShape(16.dp))
        .padding(12.dp)
        .focusGroup()
        .testTag("catchup_episodes_pane"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = strings.catchUpEpisodesHeader,
      style = MaterialTheme.typography.titleSmall,
      color = BroadcastAmber,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = 4.dp),
    )

    if (isLoading && episodes.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          CircularProgressIndicator(color = BroadcastAmber, strokeWidth = 2.5.dp)
          Text(
            text = strings.catchUpLoadingEpisodes,
            style = MaterialTheme.typography.bodyMedium,
            color = BroadcastTextSecondary,
          )
        }
      }
    } else if (episodes.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Text(
          text = strings.catchUpEmptyEpisodes,
          style = MaterialTheme.typography.bodyMedium,
          color = BroadcastTextSecondary,
        )
      }
    } else {
      @OptIn(ExperimentalFoundationApi::class)
      CompositionLocalProvider(LocalBringIntoViewSpec provides EdgeOnlyBringIntoViewSpec) {
        LazyColumn(
          contentPadding = PaddingValues(vertical = 2.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          itemsIndexed(episodes, key = { _, ep -> ep.id }) { index, ep ->
            var isFocused by remember { mutableStateOf(false) }

            Surface(
              onClick = { onWatchEpisode(ep) },
              shape = RoundedCornerShape(12.dp),
              color =
                if (isFocused) BroadcastCardFocused
                else BroadcastSurfaceElevated.copy(alpha = 0.78f),
              border =
                BorderStroke(
                  width = if (isFocused) 2.dp else 1.dp,
                  color = if (isFocused) Color.White else BroadcastBorder,
                ),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .minimumInteractiveComponentSize()
                  .then(if (index == 0) Modifier.focusRequester(firstItemFocusRequester) else Modifier)
                  .focusProperties {
                    if (isRtl) right = prevPaneFocusRequester else left = prevPaneFocusRequester
                  }
                  .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) UiSoundEffects.playFocusTick(context)
                  }
                  .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && ev.key == backKey) {
                      runCatching { prevPaneFocusRequester.requestFocus() }
                      true
                    } else {
                      false
                    }
                  }
                  .testTag("catchup_episode_${ep.id}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Box(
                  modifier =
                    Modifier
                      .size(width = 88.dp, height = 58.dp)
                      .clip(RoundedCornerShape(8.dp))
                      .background(BroadcastSurface)
                      .border(1.dp, BroadcastBorder, RoundedCornerShape(8.dp)),
                  contentAlignment = Alignment.Center,
                ) {
                  if (ep.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                      model = ImageRequest.Builder(context).data(ep.thumbnailUrl).build(),
                      contentDescription = ep.title,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize(),
                    )
                  }
                  Box(
                    modifier =
                      Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.PlayArrow,
                      contentDescription = strings.catchUpWatchEpisode,
                      tint = if (isFocused) BroadcastAmber else Color.White,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }

                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                  Text(
                    text = ep.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    if (ep.dateLabel.isNotBlank()) {
                      Text(
                        text = ep.dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = BroadcastAmber,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                      )
                    }
                    if (ep.durationLabel.isNotBlank()) {
                      Text(
                        text = "• ${ep.durationLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = BroadcastTextSecondary,
                        maxLines = 1,
                      )
                    }
                  }
                  if (ep.summary.isNotBlank()) {
                    Text(
                      text = ep.summary,
                      style = MaterialTheme.typography.labelSmall,
                      color = BroadcastTextSecondary,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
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
}

@Composable
private fun CatchUpHeaderButton(
  label: String,
  iconPainter: Painter,
  onClick: () -> Unit,
  testTag: String,
) {
  var isFocused by remember { mutableStateOf(false) }
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(10.dp),
    color = if (isFocused) Color.White else BroadcastSurfaceElevated,
    border = BorderStroke(if (isFocused) 2.dp else 1.dp, if (isFocused) Color.White else BroadcastBorder),
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .onFocusChanged { isFocused = it.isFocused }
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        painter = iconPainter,
        contentDescription = label,
        tint = if (isFocused) Color(0xFF090A0D) else Color.White,
        modifier = Modifier.size(17.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (isFocused) Color(0xFF090A0D) else Color.White,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
    }
  }
}

@Composable
fun CatchUpVodPlayerOverlay(
  episode: CatchUpEpisode?,
  channel: CatchUpChannel?,
  isPlaying: Boolean,
  playbackStatus: PlaybackStatus = PlaybackStatus.Idle,
  controlsVisible: Boolean,
  playbackProgress: PlaybackProgressState,
  showTopIcons: Boolean = true,
  primaryFocusRequester: FocusRequester,
  onToggleControls: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onSeekBy: (Long) -> Unit,
  onSeekTo: (Long) -> Unit,
  onBackToEpisodes: () -> Unit,
  onOpenExternalUrl: (String) -> Unit = {},
  onUserInteraction: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  if (episode == null) return

  val context = LocalContext.current
  val strings = LocalAppStrings.current
  val language = LocalAppLanguage.current
  val seekBarFocusRequester = remember { FocusRequester() }
  val errorBackFocusRequester = remember { FocusRequester() }

  LaunchedEffect(controlsVisible, playbackStatus) {
    if (playbackStatus is PlaybackStatus.Error) {
      delay(24L)
      runCatching { errorBackFocusRequester.requestFocus() }
    } else if (controlsVisible) {
      delay(24L)
      runCatching { primaryFocusRequester.requestFocus() }
    }
  }

  val channelName = channel?.displayName(language).orEmpty()
  val totalMs = playbackProgress.durationMs.takeIf { it > 0L } ?: 1_000L
  val positionMs = playbackProgress.positionMs.coerceIn(0L, totalMs)
  val sliderFraction = (positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onToggleControls,
        )
        .testTag("catchup_vod_player_overlay"),
  ) {
    if (!isPlaying && episode.thumbnailUrl.isNotBlank()) {
      AsyncImage(
        model = ImageRequest.Builder(context).data(episode.thumbnailUrl).crossfade(false).build(),
        contentDescription = episode.title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().alpha(0.30f),
      )
    }

    AnimatedVisibility(
      visible = controlsVisible,
      enter = fadeIn(tween(120)),
      exit = fadeOut(tween(120)),
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                colors =
                  listOf(
                    Color.Black.copy(alpha = 0.65f),
                    Color.Transparent,
                    Color.Black.copy(alpha = 0.88f),
                  ),
              )
            ),
      ) {
        if (showTopIcons) {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier =
                Modifier
                  .clip(RoundedCornerShape(14.dp))
                  .background(BroadcastSurfaceGlass)
                  .border(1.dp, BroadcastBorder, RoundedCornerShape(14.dp))
                  .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
              Box(
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(BroadcastAmber)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
              ) {
                Text(
                  text = strings.catchUpPlaybackBadge,
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFF090A0D),
                  fontWeight = FontWeight.ExtraBold,
                )
              }
              if (channelName.isNotBlank()) {
                Text(
                  text = channelName,
                  style = MaterialTheme.typography.titleMedium,
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              if (episode.dateLabel.isNotBlank()) {
                Text(
                  text = episode.dateLabel,
                  style = MaterialTheme.typography.labelMedium,
                  color = BroadcastTextSecondary,
                )
              }
            }

            CatchUpPlayerPill(
              testTag = "catchup_top_back_button",
              iconPainter = rememberVectorPainter(Icons.Rounded.Close),
              label = strings.catchUpBackToEpisodes,
              focusRequester = null,
              onFocused = onUserInteraction,
              onClick = {
                onUserInteraction()
                onBackToEpisodes()
              },
            )
          }
        }

        BoxWithConstraints(
          modifier =
            Modifier
              .fillMaxWidth()
              .align(Alignment.BottomCenter)
              .windowInsetsPadding(WindowInsets.navigationBars)
              .padding(horizontal = 16.dp, vertical = 14.dp),
          contentAlignment = Alignment.BottomCenter,
        ) {
          val isCompact = maxWidth < 600.dp
          Column(
            modifier =
              Modifier
                .fillMaxWidth(if (isCompact) 0.98f else 0.78f)
                .widthIn(min = 300.dp, max = 720.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(BroadcastSurfaceGlass)
                .border(1.dp, BroadcastBorder, RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              ChannelLogoBadge(
                logoUrl = channel?.logoUrl.orEmpty(),
                channelName = channelName.ifBlank { strings.catchUpPlaybackBadge },
                size = if (isCompact) 44.dp else 52.dp,
                isCircular = true,
                isHighlighted = true,
              )
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Text(
                  text = episode.title,
                  style = if (isCompact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                  color = BroadcastTextPrimary,
                  fontWeight = FontWeight.Bold,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  if (channelName.isNotBlank()) {
                    Text(
                      text = channelName,
                      style = MaterialTheme.typography.labelMedium,
                      color = BroadcastAmber,
                      fontWeight = FontWeight.SemiBold,
                    )
                  }
                  if (episode.dateLabel.isNotBlank()) {
                    Text(
                      text = "• ${episode.dateLabel}",
                      style = MaterialTheme.typography.labelMedium,
                      color = BroadcastTextSecondary,
                    )
                  }
                }
              }
            }

            var isSeekFocused by remember { mutableStateOf(false) }
            Column(
              verticalArrangement = Arrangement.spacedBy(4.dp),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(
                    if (isSeekFocused) Color.White.copy(alpha = 0.14f) else Color.Transparent
                  )
                  .border(
                    width = if (isSeekFocused) 1.5.dp else 0.dp,
                    color = if (isSeekFocused) BroadcastAmber else Color.Transparent,
                    shape = RoundedCornerShape(12.dp),
                  )
                  .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
              Slider(
                value = sliderFraction,
                onValueChange = { fraction ->
                  onUserInteraction()
                  onSeekTo((fraction * totalMs).toLong().coerceIn(0L, totalMs))
                },
                colors =
                  SliderDefaults.colors(
                    thumbColor = if (isSeekFocused) BroadcastAmber else Color.White,
                    activeTrackColor = BroadcastAmber,
                    inactiveTrackColor = BroadcastBorder,
                  ),
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .focusRequester(seekBarFocusRequester)
                    .focusProperties { down = primaryFocusRequester }
                    .onFocusChanged {
                      if (it.isFocused && !isSeekFocused) {
                        UiSoundEffects.playFocusTick()
                      }
                      isSeekFocused = it.isFocused
                      if (it.isFocused) onUserInteraction()
                    }
                    .onPreviewKeyEvent { event ->
                      if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                          Key.DirectionLeft -> {
                            onUserInteraction()
                            onSeekBy(-15_000L)
                            true
                          }
                          Key.DirectionRight -> {
                            onUserInteraction()
                            onSeekBy(15_000L)
                            true
                          }
                          Key.DirectionDown -> {
                            runCatching { primaryFocusRequester.requestFocus() }
                            true
                          }
                          else -> false
                        }
                      } else {
                        false
                      }
                    }
                    .focusable()
                    .testTag("catchup_seek_slider"),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = formatRecordingDuration(positionMs),
                  style = MaterialTheme.typography.labelSmall,
                  color = if (isSeekFocused) BroadcastAmber else BroadcastTextPrimary,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = formatRecordingDuration(totalMs),
                  style = MaterialTheme.typography.labelSmall,
                  color = BroadcastTextSecondary,
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth().focusGroup(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              CatchUpPlayerPill(
                testTag = "catchup_rewind_button",
                iconPainter = painterResource(R.drawable.ic_fast_rewind),
                label = strings.recPlayerRewind15s,
                focusRequester = null,
                upFocusRequester = seekBarFocusRequester,
                onFocused = onUserInteraction,
                onClick = {
                  onUserInteraction()
                  onSeekBy(-15_000L)
                },
              )
              CatchUpPlayerPill(
                testTag = "catchup_play_pause_button",
                iconPainter =
                  if (isPlaying) painterResource(R.drawable.ic_pause)
                  else rememberVectorPainter(Icons.Rounded.PlayArrow),
                label = if (isPlaying) strings.actionPause else strings.actionPlay,
                isHighlighted = true,
                focusRequester = primaryFocusRequester,
                upFocusRequester = seekBarFocusRequester,
                onFocused = onUserInteraction,
                onClick = {
                  onUserInteraction()
                  onTogglePlayPause()
                },
              )
              CatchUpPlayerPill(
                testTag = "catchup_forward_button",
                iconPainter = painterResource(R.drawable.ic_fast_forward),
                label = strings.recPlayerForward15s,
                focusRequester = null,
                upFocusRequester = seekBarFocusRequester,
                onFocused = onUserInteraction,
                onClick = {
                  onUserInteraction()
                  onSeekBy(15_000L)
                },
              )
              Spacer(modifier = Modifier.weight(1f))
              CatchUpPlayerPill(
                testTag = "catchup_back_to_episodes_button",
                iconPainter = painterResource(R.drawable.ic_playlist_play),
                label = strings.catchUpBackToEpisodes,
                focusRequester = null,
                upFocusRequester = seekBarFocusRequester,
                onFocused = onUserInteraction,
                onClick = {
                  onUserInteraction()
                  onBackToEpisodes()
                },
              )
            }
          }
        }
      }
    }

    if (playbackStatus is PlaybackStatus.Error) {
      Column(
        modifier =
          Modifier
            .align(Alignment.Center)
            .padding(20.dp)
            .fillMaxWidth()
            .widthIn(max = 460.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(BroadcastSurfaceGlass)
            .border(1.dp, BroadcastBorder, RoundedCornerShape(18.dp))
            .padding(20.dp)
            .focusGroup()
            .testTag("catchup_vod_error_card"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = episode.title,
          style = MaterialTheme.typography.titleMedium,
          color = Color.White,
          fontWeight = FontWeight.Bold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = playbackStatus.message.ifBlank { strings.errorSubtitle },
          style = MaterialTheme.typography.bodyMedium,
          color = BroadcastTextSecondary,
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CatchUpPlayerPill(
            testTag = "catchup_error_back_button",
            iconPainter = painterResource(R.drawable.ic_playlist_play),
            label = strings.catchUpBackToEpisodes,
            isHighlighted = true,
            focusRequester = errorBackFocusRequester,
            onFocused = onUserInteraction,
            onClick = {
              onUserInteraction()
              onBackToEpisodes()
            },
          )
          if (episode.episodeUrl.startsWith("http", ignoreCase = true)) {
            CatchUpPlayerPill(
              testTag = "catchup_error_external_button",
              iconPainter = rememberVectorPainter(Icons.Rounded.PlayArrow),
              label = strings.catchUpOpenWebFallback,
              focusRequester = null,
              onFocused = onUserInteraction,
              onClick = {
                onUserInteraction()
                onOpenExternalUrl(episode.episodeUrl)
              },
            )
          }
        }
      }
    }

    if (showTopIcons && !controlsVisible && playbackStatus !is PlaybackStatus.Error) {
      Box(
        modifier =
          Modifier
            .align(Alignment.TopEnd)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp)
            .clip(RoundedCornerShape(50))
            .background(BroadcastSurfaceGlass)
            .border(1.dp, BroadcastBorder, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
      ) {
        Text(
          text = "${strings.catchUpPlaybackBadge} • ${strings.recPlayerShowControls}",
          style = MaterialTheme.typography.labelSmall,
          color = Color.White,
        )
      }
    }
  }
}

@Composable
private fun CatchUpPlayerPill(
  testTag: String,
  iconPainter: Painter,
  label: String,
  isHighlighted: Boolean = false,
  focusRequester: FocusRequester?,
  upFocusRequester: FocusRequester? = null,
  onFocused: () -> Unit = {},
  onClick: () -> Unit,
) {
  var isFocused by remember { mutableStateOf(false) }
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(10.dp),
    color =
      when {
        isFocused -> Color.White
        isHighlighted -> BroadcastCardFocused
        else -> BroadcastSurfaceElevated
      },
    border =
      BorderStroke(
        width = if (isFocused) 2.dp else 1.dp,
        color = if (isFocused) Color.White else BroadcastBorder,
      ),
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .then(if (upFocusRequester != null) Modifier.focusProperties { up = upFocusRequester } else Modifier)
        .onFocusChanged {
          if (it.isFocused && !isFocused) {
            UiSoundEffects.playFocusTick()
          }
          isFocused = it.isFocused
          if (it.isFocused) onFocused()
        }
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        painter = iconPainter,
        contentDescription = label,
        tint = if (isFocused) Color(0xFF090A0D) else Color.White,
        modifier = Modifier.size(17.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (isFocused) Color(0xFF090A0D) else Color.White,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
    }
  }
}
