package com.example.ui.components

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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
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
import com.example.model.ChannelEpg
import com.example.model.EpgProgram
import com.example.ui.theme.BroadcastBackground
import com.example.ui.theme.BroadcastBorder
import com.example.ui.theme.BroadcastCardFocused
import com.example.ui.theme.BroadcastLiveDot
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastSurfaceElevated
import com.example.ui.theme.BroadcastSurfaceGlass
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun EpgScreenOverlay(
  visible: Boolean,
  channels: List<Channel>,
  activeChannelIndex: Int,
  epgProvider: (Channel) -> ChannelEpg,
  onWatchChannel: (Int) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (!visible) return

  val strings = LocalAppStrings.current
  val language = LocalAppLanguage.current
  var inspectedIndex by remember(activeChannelIndex) {
    mutableIntStateOf(activeChannelIndex.coerceIn(0, (channels.size - 1).coerceAtLeast(0)))
  }

  val channelListState = rememberLazyListState()
  val activeChannelFocusRequester = remember { FocusRequester() }
  val watchButtonFocusRequester = remember { FocusRequester() }

  LaunchedEffect(channels.size) {
    if (channels.isNotEmpty()) {
      val safeIdx = activeChannelIndex.coerceIn(0, channels.lastIndex)
      inspectedIndex = safeIdx
      channelListState.scrollToItem(safeIdx)
      delay(16L)
      runCatching { activeChannelFocusRequester.requestFocus() }
    }
  }

  val inspectedChannel = channels.getOrNull(inspectedIndex)
  val inspectedEpg = remember(inspectedChannel?.id, language) {
    inspectedChannel?.let(epgProvider)
  }
  val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

  BoxWithConstraints(
    modifier =
      modifier
        .fillMaxSize()
        .background(BroadcastBackground.copy(alpha = 0.96f))
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(16.dp)
        .testTag("epg_screen"),
  ) {
    val isCompact = maxWidth < 700.dp

    Column(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Top EPG Header: Prominently displays selected Channel Logo + Channel Name above the 24h EPG
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BroadcastSurfaceGlass)
            .border(1.dp, BroadcastBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.weight(1f),
        ) {
          if (inspectedChannel != null) {
            ChannelLogoBadge(
              logoUrl = inspectedChannel.logoUrl,
              channelName = inspectedChannel.displayName(language),
              size = 48.dp,
              isCircular = false,
              isHighlighted = true,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${inspectedChannel.number.toString().padStart(2, '0')} • ${inspectedChannel.displayName(language)}",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${strings.epgTitle} • 24h",
                style = MaterialTheme.typography.labelMedium,
                color = BroadcastTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          } else {
            Text(
              text = strings.epgTitle,
              style = MaterialTheme.typography.titleLarge,
              color = Color.White,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        var closeFocused by remember { mutableStateOf(false) }
        Surface(
          onClick = onClose,
          shape = RoundedCornerShape(10.dp),
          color = if (closeFocused) Color.White else BroadcastSurfaceElevated,
          border = BorderStroke(1.5.dp, if (closeFocused) Color.White else BroadcastBorder),
          modifier =
            Modifier
              .minimumInteractiveComponentSize()
              .onFocusChanged { closeFocused = it.isFocused }
              .testTag("epg_close_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              Icons.Rounded.Close,
              contentDescription = strings.actionClose,
              tint = if (closeFocused) Color(0xFF090A0D) else Color.White,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = strings.actionClose,
              style = MaterialTheme.typography.labelMedium,
              color = if (closeFocused) Color(0xFF090A0D) else Color.White,
            )
          }
        }
      }

      // Main Split EPG Layout
      if (isCompact) {
        Column(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          EpgChannelColumn(
            channels = channels,
            inspectedIndex = inspectedIndex,
            listState = channelListState,
            anchorFocusRequester = activeChannelFocusRequester,
            watchButtonFocusRequester = watchButtonFocusRequester,
            onInspect = { inspectedIndex = it },
            onSelectWatch = { onWatchChannel(it) },
            modifier = Modifier.weight(0.40f).fillMaxWidth(),
          )
          EpgSchedulePane(
            channel = inspectedChannel,
            epg = inspectedEpg,
            timeFormat = timeFormat,
            watchButtonFocusRequester = watchButtonFocusRequester,
            channelFocusRequester = activeChannelFocusRequester,
            onWatch = { onWatchChannel(inspectedIndex) },
            modifier = Modifier.weight(0.60f).fillMaxWidth(),
          )
        }
      } else {
        Row(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          EpgChannelColumn(
            channels = channels,
            inspectedIndex = inspectedIndex,
            listState = channelListState,
            anchorFocusRequester = activeChannelFocusRequester,
            watchButtonFocusRequester = watchButtonFocusRequester,
            onInspect = { inspectedIndex = it },
            onSelectWatch = { onWatchChannel(it) },
            modifier = Modifier.weight(0.34f).fillMaxHeight(),
          )
          EpgSchedulePane(
            channel = inspectedChannel,
            epg = inspectedEpg,
            timeFormat = timeFormat,
            watchButtonFocusRequester = watchButtonFocusRequester,
            channelFocusRequester = activeChannelFocusRequester,
            onWatch = { onWatchChannel(inspectedIndex) },
            modifier = Modifier.weight(0.66f).fillMaxHeight(),
          )
        }
      }
    }
  }
}

@Composable
private fun EpgChannelColumn(
  channels: List<Channel>,
  inspectedIndex: Int,
  listState: androidx.compose.foundation.lazy.LazyListState,
  anchorFocusRequester: FocusRequester,
  watchButtonFocusRequester: FocusRequester,
  onInspect: (Int) -> Unit,
  onSelectWatch: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val language = LocalAppLanguage.current
  val isRtl = language.layoutDirection == LayoutDirection.Rtl

  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(16.dp))
        .background(BroadcastSurfaceGlass)
        .border(1.dp, BroadcastBorder, RoundedCornerShape(16.dp))
        .padding(10.dp)
        .focusGroup(),
  ) {
    @OptIn(ExperimentalFoundationApi::class)
    CompositionLocalProvider(LocalBringIntoViewSpec provides EdgeOnlyBringIntoViewSpec) {
      LazyColumn(
        state = listState,
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        itemsIndexed(channels, key = { _, ch -> ch.id }) { idx, channel ->
          val isInspected = idx == inspectedIndex
          var isFocused by remember { mutableStateOf(false) }

          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .then(if (isInspected) Modifier.focusRequester(anchorFocusRequester) else Modifier)
                .focusProperties {
                  if (isRtl) left = watchButtonFocusRequester else right = watchButtonFocusRequester
                }
                .onFocusChanged {
                  isFocused = it.isFocused
                  if (it.isFocused) onInspect(idx)
                }
                .onKeyEvent { event ->
                  if (event.type == KeyEventType.KeyUp &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter)
                  ) {
                    onSelectWatch(idx)
                    true
                  } else {
                    false
                  }
                }
                .focusable()
                .clip(RoundedCornerShape(12.dp))
                .background(
                  when {
                    isFocused -> BroadcastCardFocused
                    isInspected -> Color.White.copy(alpha = 0.12f)
                    else -> BroadcastSurfaceElevated
                  }
                )
                .border(
                  width = if (isFocused) 2.dp else 1.dp,
                  color = if (isFocused) Color.White else if (isInspected) Color.White.copy(alpha = 0.65f) else BroadcastBorder,
                  shape = RoundedCornerShape(12.dp),
                )
                .clickable {
                  if (isInspected) onSelectWatch(idx) else onInspect(idx)
                }
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag("epg_channel_${channel.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            ChannelLogoBadge(
              logoUrl = channel.logoUrl,
              channelName = channel.displayName(language),
              size = 38.dp,
              isCircular = true,
              isHighlighted = isFocused || isInspected,
            )
            Text(
              text = "${channel.number.toString().padStart(2, '0')}  ${channel.displayName(language)}",
              style = MaterialTheme.typography.titleMedium,
              color = Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun EpgSchedulePane(
  channel: Channel?,
  epg: ChannelEpg?,
  timeFormat: SimpleDateFormat,
  watchButtonFocusRequester: FocusRequester,
  channelFocusRequester: FocusRequester,
  onWatch: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAppStrings.current
  val language = LocalAppLanguage.current
  val isRtl = language.layoutDirection == LayoutDirection.Rtl
  val nowMillis = System.currentTimeMillis()
  val scheduleListState = rememberLazyListState()
  val scheduleAnchorFocusRequester = remember { FocusRequester() }

  val programs =
    remember(channel?.id, epg) {
      val list = epg?.upcoming.orEmpty()
      if (list.isNotEmpty()) list else listOfNotNull(epg?.current, epg?.next)
    }

  val liveSlotIndex =
    remember(programs, nowMillis) {
      val idx = programs.indexOfFirst { nowMillis in it.startMillis..it.endMillis }
      if (idx >= 0) idx else 0
    }

  LaunchedEffect(channel?.id, programs.size) {
    if (programs.isNotEmpty()) {
      scheduleListState.scrollToItem((liveSlotIndex - 1).coerceAtLeast(0))
    }
  }

  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(16.dp))
        .background(BroadcastSurfaceGlass)
        .border(1.dp, BroadcastBorder, RoundedCornerShape(16.dp))
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (channel != null) {
      // Channel banner right above the 24-hour schedule list
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = channel.displayName(language),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${strings.epgScheduleHeader} • 24h",
            style = MaterialTheme.typography.labelMedium,
            color = BroadcastTextSecondary,
          )
        }

        var watchFocused by remember { mutableStateOf(false) }
        Surface(
          onClick = onWatch,
          shape = RoundedCornerShape(12.dp),
          color = if (watchFocused) Color.White else BroadcastCardFocused,
          border = BorderStroke(if (watchFocused) 2.dp else 1.dp, Color.White),
          modifier =
            Modifier
              .minimumInteractiveComponentSize()
              .focusRequester(watchButtonFocusRequester)
              .focusProperties {
                if (isRtl) right = channelFocusRequester else left = channelFocusRequester
                if (programs.isNotEmpty()) down = scheduleAnchorFocusRequester
              }
              .onFocusChanged { watchFocused = it.isFocused }
              .testTag("epg_watch_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              Icons.Rounded.PlayArrow,
              contentDescription = null,
              tint = if (watchFocused) Color(0xFF090A0D) else Color.White,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = strings.epgTuneButton,
              style = MaterialTheme.typography.labelMedium,
              color = if (watchFocused) Color(0xFF090A0D) else Color.White,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }

      if (programs.isEmpty()) {
        Text(
          text = strings.epgNoSchedule,
          style = MaterialTheme.typography.bodyLarge,
          color = BroadcastTextSecondary,
        )
      } else {
        @OptIn(ExperimentalFoundationApi::class)
        CompositionLocalProvider(LocalBringIntoViewSpec provides EdgeOnlyBringIntoViewSpec) {
          LazyColumn(
            state = scheduleListState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f).fillMaxWidth().focusGroup(),
          ) {
            itemsIndexed(
              items = programs,
              key = { idx, p -> "${channel.id}_${p.startMillis}_$idx" },
            ) { idx, program ->
              val isNow = nowMillis in program.startMillis..program.endMillis
              val isNext = !isNow && idx == liveSlotIndex + 1
              EpgTimelineCard(
                program = program,
                isNow = isNow,
                isNext = isNext,
                timeFormat = timeFormat,
                nowMillis = nowMillis,
                focusRequester = if (idx == liveSlotIndex) scheduleAnchorFocusRequester else null,
                channelFocusRequester = channelFocusRequester,
                isRtl = isRtl,
                onSelect = onWatch,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun EpgTimelineCard(
  program: EpgProgram,
  isNow: Boolean,
  isNext: Boolean,
  timeFormat: SimpleDateFormat,
  nowMillis: Long,
  focusRequester: FocusRequester?,
  channelFocusRequester: FocusRequester,
  isRtl: Boolean,
  onSelect: () -> Unit,
) {
  val strings = LocalAppStrings.current
  var isFocused by remember { mutableStateOf(false) }
  val timeRange =
    "${timeFormat.format(Date(program.startMillis))} – ${timeFormat.format(Date(program.endMillis))}"

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .focusProperties {
          if (isRtl) right = channelFocusRequester else left = channelFocusRequester
        }
        .onFocusChanged { isFocused = it.isFocused }
        .onKeyEvent { event ->
          if (event.type == KeyEventType.KeyUp &&
            (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter)
          ) {
            onSelect()
            true
          } else {
            false
          }
        }
        .focusable()
        .clip(RoundedCornerShape(12.dp))
        .background(
          when {
            isFocused -> BroadcastCardFocused
            isNow -> Color.White.copy(alpha = 0.12f)
            else -> BroadcastSurface
          }
        )
        .border(
          width = if (isFocused) 2.dp else if (isNow) 1.5.dp else 1.dp,
          color =
            when {
              isFocused -> Color.White
              isNow -> Color.White.copy(alpha = 0.7f)
              else -> BroadcastBorder
            },
          shape = RoundedCornerShape(12.dp),
        )
        .clickable(onClick = onSelect)
        .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (isNow || isNext) {
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(50))
              .background(if (isNow) BroadcastLiveDot else BroadcastSurfaceElevated)
              .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
          Text(
            text = if (isNow) strings.nowLabel else strings.nextLabel,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold,
          )
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          painter = painterResource(R.drawable.ic_schedule),
          contentDescription = null,
          tint = if (isFocused) Color.White else BroadcastTextSecondary,
          modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = timeRange,
          style = MaterialTheme.typography.labelSmall,
          color = if (isFocused || isNow) Color.White else BroadcastTextSecondary,
        )
      }
    }

    Text(
      text = program.title,
      style = MaterialTheme.typography.titleMedium,
      color = BroadcastTextPrimary,
      fontWeight = if (isFocused || isNow) FontWeight.Bold else FontWeight.SemiBold,
    )

    if (program.description.isNotBlank()) {
      Text(
        text = program.description,
        style = MaterialTheme.typography.bodySmall,
        color = if (isFocused) Color.White.copy(alpha = 0.85f) else BroadcastTextSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (isNow) {
      LinearProgressIndicator(
        progress = { program.progressFraction(nowMillis).coerceIn(0.04f, 1f) },
        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)),
        color = Color.White,
        trackColor = BroadcastBorder,
      )
    }
  }
}
