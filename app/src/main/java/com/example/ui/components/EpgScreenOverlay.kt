package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.model.Channel
import com.example.model.ChannelEpg
import com.example.model.EpgProgram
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
  val strings = LocalAppStrings.current
  val language = LocalAppLanguage.current
  var inspectedIndex by remember(visible, activeChannelIndex) {
    mutableIntStateOf(activeChannelIndex.coerceIn(0, (channels.size - 1).coerceAtLeast(0)))
  }

  val channelListState = rememberLazyListState()
  val activeChannelFocusRequester = remember { FocusRequester() }
  val watchButtonFocusRequester = remember { FocusRequester() }

  LaunchedEffect(visible) {
    if (visible && channels.isNotEmpty()) {
      val safeIdx = activeChannelIndex.coerceIn(0, channels.lastIndex)
      inspectedIndex = safeIdx
      channelListState.scrollToItem(safeIdx)
      delay(80L)
      runCatching { activeChannelFocusRequester.requestFocus() }
    }
  }

  AnimatedVisibility(
    visible = visible,
    enter = slideInHorizontally(initialOffsetX = { it / 2 }) + fadeIn(),
    exit = slideOutHorizontally(targetOffsetX = { it / 2 }) + fadeOut(),
    modifier = modifier.fillMaxSize(),
  ) {
    BoxWithConstraints(
      modifier =
        Modifier
          .fillMaxSize()
          .background(BroadcastBackground.copy(alpha = 0.94f))
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(18.dp)
          .testTag("epg_screen"),
    ) {
      val isCompact = maxWidth < 700.dp
      val inspectedChannel = channels.getOrNull(inspectedIndex)
      val inspectedEpg = inspectedChannel?.let(epgProvider)
      val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

      Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // EPG Header
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(BroadcastSurfaceGlass)
              .border(1.dp, BroadcastBorder, RoundedCornerShape(18.dp))
              .padding(horizontal = 18.dp, vertical = 12.dp),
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
                imageVector = Icons.Rounded.CalendarMonth,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
              )
            }
            Column {
              Text(
                text = strings.epgTitle,
                style = MaterialTheme.typography.titleLarge,
                color = BroadcastTextPrimary,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = strings.epgSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = BroadcastTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          var closeFocused by remember { mutableStateOf(false) }
          Surface(
            onClick = onClose,
            shape = RoundedCornerShape(12.dp),
            color = if (closeFocused) BroadcastCardFocused else BroadcastSurfaceElevated,
            border = BorderStroke(1.5.dp, if (closeFocused) BroadcastOrange else BroadcastBorder),
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .onFocusChanged { closeFocused = it.isFocused }
                .testTag("epg_close_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = strings.actionClose, tint = BroadcastTextPrimary, modifier = Modifier.size(18.dp))
              Text(text = strings.actionClose, style = MaterialTheme.typography.labelMedium, color = BroadcastTextPrimary)
            }
          }
        }

        // Main Split EPG Layout
        if (isCompact) {
          Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            EpgChannelColumn(
              channels = channels,
              inspectedIndex = inspectedIndex,
              listState = channelListState,
              anchorFocusRequester = activeChannelFocusRequester,
              watchButtonFocusRequester = watchButtonFocusRequester,
              onInspect = { inspectedIndex = it },
              onSelectWatch = { onWatchChannel(it) },
              modifier = Modifier.weight(0.45f).fillMaxWidth(),
            )
            EpgSchedulePane(
              channel = inspectedChannel,
              epg = inspectedEpg,
              timeFormat = timeFormat,
              watchButtonFocusRequester = watchButtonFocusRequester,
              channelFocusRequester = activeChannelFocusRequester,
              onWatch = { onWatchChannel(inspectedIndex) },
              modifier = Modifier.weight(0.55f).fillMaxWidth(),
            )
          }
        } else {
          Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            EpgChannelColumn(
              channels = channels,
              inspectedIndex = inspectedIndex,
              listState = channelListState,
              anchorFocusRequester = activeChannelFocusRequester,
              watchButtonFocusRequester = watchButtonFocusRequester,
              onInspect = { inspectedIndex = it },
              onSelectWatch = { onWatchChannel(it) },
              modifier = Modifier.weight(0.36f).fillMaxHeight(),
            )
            EpgSchedulePane(
              channel = inspectedChannel,
              epg = inspectedEpg,
              timeFormat = timeFormat,
              watchButtonFocusRequester = watchButtonFocusRequester,
              channelFocusRequester = activeChannelFocusRequester,
              onWatch = { onWatchChannel(inspectedIndex) },
              modifier = Modifier.weight(0.64f).fillMaxHeight(),
            )
          }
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
        .clip(RoundedCornerShape(20.dp))
        .background(BroadcastSurfaceGlass)
        .border(1.dp, BroadcastBorder, RoundedCornerShape(20.dp))
        .padding(12.dp)
        .focusGroup(),
  ) {
    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      itemsIndexed(channels, key = { _, ch -> ch.id }) { idx, channel ->
        val isInspected = idx == inspectedIndex
        var isFocused by remember { mutableStateOf(false) }
        val isHighlighted = isFocused || isInspected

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
              .clip(RoundedCornerShape(14.dp))
              .background(
                when {
                  isFocused -> BroadcastCardFocused
                  isInspected -> BroadcastCrimson.copy(alpha = 0.20f)
                  else -> BroadcastSurfaceElevated.copy(alpha = 0.6f)
                }
              )
              .border(
                width = if (isHighlighted) 1.5.dp else 1.dp,
                brush =
                  if (isHighlighted) Brush.linearGradient(listOf(BroadcastCrimsonBright, BroadcastOrange))
                  else Brush.linearGradient(listOf(BroadcastBorder.copy(alpha = 0.4f), BroadcastBorder.copy(alpha = 0.4f))),
                shape = RoundedCornerShape(14.dp),
              )
              .clickable {
                if (isInspected) onSelectWatch(idx) else onInspect(idx)
              }
              .padding(horizontal = 10.dp, vertical = 9.dp)
              .testTag("epg_channel_${channel.id}"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          ChannelLogoBadge(
            logoUrl = channel.logoUrl,
            channelName = channel.displayName(language),
            size = 40.dp,
            isCircular = true,
            isHighlighted = isHighlighted,
          )
          Text(
            text = "${channel.number.toString().padStart(2, '0')}  ${channel.displayName(language)}",
            style = MaterialTheme.typography.titleMedium,
            color = if (isHighlighted) Color.White else BroadcastTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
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

  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(20.dp))
        .background(BroadcastSurfaceGlass)
        .border(1.dp, BroadcastBorder, RoundedCornerShape(20.dp))
        .padding(18.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    if (channel != null) {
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
          ChannelLogoBadge(
            logoUrl = channel.logoUrl,
            channelName = channel.displayName(language),
            size = 54.dp,
            isCircular = true,
            isHighlighted = true,
          )
          Column {
            Text(
              text = channel.displayName(language),
              style = MaterialTheme.typography.headlineMedium,
              color = BroadcastTextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = channel.category,
              style = MaterialTheme.typography.labelMedium,
              color = BroadcastOrange,
            )
          }
        }

        var watchFocused by remember { mutableStateOf(false) }
        Surface(
          onClick = onWatch,
          shape = RoundedCornerShape(14.dp),
          color = if (watchFocused) BroadcastCrimsonBright else BroadcastCrimson,
          border = BorderStroke(2.dp, if (watchFocused) Color.White else BroadcastOrange),
          modifier =
            Modifier
              .minimumInteractiveComponentSize()
              .focusRequester(watchButtonFocusRequester)
              .focusProperties {
                if (isRtl) right = channelFocusRequester else left = channelFocusRequester
              }
              .onFocusChanged { watchFocused = it.isFocused }
              .testTag("epg_watch_button"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            Text(text = strings.epgTuneButton, style = MaterialTheme.typography.labelMedium, color = Color.White)
          }
        }
      }

      Text(
        text = strings.epgScheduleHeader,
        style = MaterialTheme.typography.labelMedium,
        color = BroadcastTextSecondary,
      )

      val programs =
        remember(channel.id, epg) {
          val list = epg?.upcoming.orEmpty()
          if (list.isNotEmpty()) list
          else listOfNotNull(epg?.current, epg?.next)
        }

      if (programs.isEmpty()) {
        Text(
          text = strings.epgNoSchedule,
          style = MaterialTheme.typography.bodyLarge,
          color = BroadcastTextSecondary,
        )
      } else {
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
          itemsIndexed(programs) { idx, program ->
            val isNow = idx == 0 || (nowMillis in program.startMillis..program.endMillis)
            EpgTimelineCard(
              program = program,
              isNow = isNow,
              isNext = idx == 1 && !isNow,
              timeFormat = timeFormat,
              nowMillis = nowMillis,
            )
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
) {
  val strings = LocalAppStrings.current
  val timeRange =
    "${timeFormat.format(Date(program.startMillis))} – ${timeFormat.format(Date(program.endMillis))}"

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(if (isNow) BroadcastSurfaceElevated else BroadcastSurface.copy(alpha = 0.78f))
        .border(
          width = if (isNow) 1.5.dp else 1.dp,
          brush =
            if (isNow) Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange))
            else Brush.linearGradient(listOf(BroadcastBorder, BroadcastBorder)),
          shape = RoundedCornerShape(16.dp),
        )
        .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (isNow || isNext) {
          Box(
            modifier =
              Modifier
                .clip(RoundedCornerShape(50))
                .background(
                  if (isNow) BroadcastCrimson.copy(alpha = 0.25f)
                  else BroadcastOrange.copy(alpha = 0.20f)
                )
                .padding(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Text(
              text = if (isNow) strings.nowLabel else strings.nextLabel,
              style = MaterialTheme.typography.labelSmall,
              color = if (isNow) BroadcastCrimsonBright else BroadcastOrange,
              fontWeight = FontWeight.Bold,
            )
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Schedule,
            contentDescription = null,
            tint = BroadcastTextSecondary,
            modifier = Modifier.size(14.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = timeRange,
            style = MaterialTheme.typography.labelSmall,
            color = if (isNow) BroadcastEmerald else BroadcastTextSecondary,
          )
        }
      }
    }

    Text(
      text = program.title,
      style = MaterialTheme.typography.titleMedium,
      color = BroadcastTextPrimary,
      fontWeight = FontWeight.Bold,
    )

    if (program.description.isNotBlank()) {
      Text(
        text = program.description,
        style = MaterialTheme.typography.bodyMedium,
        color = BroadcastTextSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (isNow) {
      LinearProgressIndicator(
        progress = { program.progressFraction(nowMillis).coerceIn(0.04f, 1f) },
        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)),
        color = BroadcastOrange,
        trackColor = BroadcastBorder,
      )
    }
  }
}
