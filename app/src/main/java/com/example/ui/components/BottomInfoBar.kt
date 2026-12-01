package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.model.Channel
import com.example.model.ChannelEpg
import com.example.model.StreamTelemetry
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BottomInfoBar(
  visible: Boolean,
  channel: Channel?,
  epg: ChannelEpg?,
  telemetry: StreamTelemetry,
  isPlaying: Boolean,
  isFavorite: Boolean,
  actionFocusRequesters: List<FocusRequester>,
  onTogglePlayPause: () -> Unit,
  onOpenAudio: () -> Unit,
  onOpenSubtitles: () -> Unit,
  onOpenStreamInfo: () -> Unit,
  onToggleFavorite: () -> Unit,
  onOpenEpg: () -> Unit,
  onOpenSettings: () -> Unit,
  onUserInteraction: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAppStrings.current
  val language = LocalAppLanguage.current

  AnimatedVisibility(
    visible = visible && channel != null,
    enter = fadeIn() + slideInVertically { it / 2 },
    exit = fadeOut() + slideOutVertically { it / 2 },
    modifier = modifier.fillMaxWidth(),
  ) {
    if (channel != null) {
      val nowMillis = System.currentTimeMillis()
      val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
      val currentProgram = epg?.current
      val nextProgram = epg?.next

      val currentTitle =
        currentProgram?.title ?: channel.programTitle.ifBlank { strings.defaultCurrentProgram }
      val nextTitle = nextProgram?.title ?: strings.defaultNextProgram
      val startLabel = currentProgram?.let { timeFormatter.format(Date(it.startMillis)) } ?: "--:--"
      val endLabel = currentProgram?.let { timeFormatter.format(Date(it.endMillis)) } ?: "--:--"
      val nextStartLabel = nextProgram?.let { timeFormatter.format(Date(it.startMillis)) } ?: ""
      val progress = (currentProgram?.progressFraction(nowMillis) ?: 0.5f).coerceIn(0.03f, 1f)
      val currentClock = timeFormatter.format(Date(nowMillis))

      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.BottomCenter,
      ) {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .widthIn(max = 980.dp)
              .clip(RoundedCornerShape(22.dp))
              .background(
                Brush.verticalGradient(
                  colors =
                    listOf(
                      BroadcastSurfaceGlass.copy(alpha = 0.94f),
                      Color(0xF2060911),
                    )
                )
              )
              .border(
                1.2.dp,
                Brush.horizontalGradient(
                  listOf(
                    BroadcastCrimson.copy(alpha = 0.65f),
                    BroadcastBorder,
                    BroadcastOrange.copy(alpha = 0.45f),
                  )
                ),
                RoundedCornerShape(22.dp),
              )
              .padding(horizontal = 18.dp, vertical = 14.dp)
              .testTag("bottom_info_bar"),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          // 1. Header Row: Channel Logo, Name, Current & Next Program, Live Clock
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            ChannelLogoBadge(
              logoUrl = channel.logoUrl,
              channelName = channel.displayName(language),
              size = 56.dp,
              isCircular = false,
              isHighlighted = true,
            )

            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Box(
                  modifier =
                    Modifier
                      .clip(RoundedCornerShape(8.dp))
                      .background(Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange)))
                      .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                  Text(
                    text = channel.number.toString().padStart(2, '0'),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                  )
                }

                Text(
                  text = channel.displayName(language),
                  style = MaterialTheme.typography.titleLarge,
                  color = BroadcastTextPrimary,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f, fill = false),
                )

                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier =
                    Modifier
                      .clip(RoundedCornerShape(50))
                      .background(BroadcastCrimson.copy(alpha = 0.22f))
                      .border(1.dp, BroadcastCrimson.copy(alpha = 0.6f), RoundedCornerShape(50))
                      .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                  Box(
                    modifier =
                      Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(BroadcastCrimsonBright)
                  )
                  Spacer(modifier = Modifier.width(5.dp))
                  Text(
                    text = strings.liveBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = BroadcastCrimsonBright,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }

              // Current Program
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = "${strings.nowLabel}:",
                  style = MaterialTheme.typography.labelSmall,
                  color = BroadcastOrange,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = currentTitle,
                  style = MaterialTheme.typography.bodyLarge,
                  color = BroadcastTextPrimary,
                  fontWeight = FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
              }

              // Next Program
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = "${strings.nextLabel}:",
                  style = MaterialTheme.typography.labelSmall,
                  color = BroadcastTextSecondary,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = if (nextStartLabel.isNotEmpty()) "$nextStartLabel  $nextTitle" else nextTitle,
                  style = MaterialTheme.typography.bodyMedium,
                  color = BroadcastTextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
              }
            }

            Column(
              horizontalAlignment = Alignment.End,
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = currentClock,
                style = MaterialTheme.typography.titleMedium,
                color = BroadcastTextPrimary,
                fontWeight = FontWeight.Bold,
              )
              Box(
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(BroadcastSurfaceElevated)
                    .border(1.dp, BroadcastBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
              ) {
                Text(
                  text = telemetry.resolutionLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = BroadcastEmerald,
                )
              }
            }
          }

          // 2. Time Progress Bar
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = startLabel,
              style = MaterialTheme.typography.labelSmall,
              color = BroadcastTextSecondary,
            )

            Box(
              modifier =
                Modifier
                  .weight(1f)
                  .height(5.dp)
                  .clip(RoundedCornerShape(50))
                  .background(BroadcastBorder.copy(alpha = 0.7f)),
            ) {
              Box(
                modifier =
                  Modifier
                    .fillMaxWidth(progress)
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(BroadcastCrimson, BroadcastOrange))),
              )
            }

            Text(
              text = endLabel,
              style = MaterialTheme.typography.labelSmall,
              color = BroadcastTextSecondary,
            )
          }

          // 3. Quick Controls + Settings Icon Button
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .focusGroup()
                .testTag("bottom_quick_actions_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            BottomActionPill(
              testTag = "play_pause_button",
              icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
              label = if (isPlaying) strings.actionPause else strings.actionPlay,
              isHighlighted = !isPlaying,
              focusRequester = actionFocusRequesters[0],
              prevFocusRequester = null,
              nextFocusRequester = actionFocusRequesters[1],
              onClick = {
                onUserInteraction()
                onTogglePlayPause()
              },
              onFocused = onUserInteraction,
            )

            BottomActionPill(
              testTag = "audio_track_button",
              icon = Icons.Rounded.Audiotrack,
              label = strings.actionAudio,
              focusRequester = actionFocusRequesters[1],
              prevFocusRequester = actionFocusRequesters[0],
              nextFocusRequester = actionFocusRequesters[2],
              onClick = {
                onUserInteraction()
                onOpenAudio()
              },
              onFocused = onUserInteraction,
            )

            BottomActionPill(
              testTag = "subtitles_track_button",
              icon = Icons.Rounded.Subtitles,
              label = strings.actionSubtitles,
              focusRequester = actionFocusRequesters[2],
              prevFocusRequester = actionFocusRequesters[1],
              nextFocusRequester = actionFocusRequesters[3],
              onClick = {
                onUserInteraction()
                onOpenSubtitles()
              },
              onFocused = onUserInteraction,
            )

            BottomActionPill(
              testTag = "stream_info_button",
              icon = Icons.Rounded.Info,
              label = strings.actionInfo,
              focusRequester = actionFocusRequesters[3],
              prevFocusRequester = actionFocusRequesters[2],
              nextFocusRequester = actionFocusRequesters[4],
              onClick = {
                onUserInteraction()
                onOpenStreamInfo()
              },
              onFocused = onUserInteraction,
            )

            BottomActionPill(
              testTag = "favorite_channel_button",
              icon = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
              label = strings.actionFavorite,
              isHighlighted = isFavorite,
              highlightTint = BroadcastAmber,
              focusRequester = actionFocusRequesters[4],
              prevFocusRequester = actionFocusRequesters[3],
              nextFocusRequester = actionFocusRequesters[5],
              onClick = {
                onUserInteraction()
                onToggleFavorite()
              },
              onFocused = onUserInteraction,
            )

            Spacer(modifier = Modifier.width(6.dp))

            BottomActionPill(
              testTag = "open_epg_button",
              icon = Icons.Rounded.CalendarMonth,
              label = strings.actionEpg,
              focusRequester = actionFocusRequesters[5],
              prevFocusRequester = actionFocusRequesters[4],
              nextFocusRequester = actionFocusRequesters[6],
              onClick = {
                onUserInteraction()
                onOpenEpg()
              },
              onFocused = onUserInteraction,
            )

            BottomActionPill(
              testTag = "open_settings_button",
              icon = Icons.Rounded.Settings,
              label = strings.actionSettings,
              focusRequester = actionFocusRequesters[6],
              prevFocusRequester = actionFocusRequesters[5],
              nextFocusRequester = null,
              onClick = {
                onUserInteraction()
                onOpenSettings()
              },
              onFocused = onUserInteraction,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun BottomActionPill(
  testTag: String,
  icon: ImageVector,
  label: String,
  isHighlighted: Boolean = false,
  highlightTint: Color = BroadcastOrange,
  focusRequester: FocusRequester,
  prevFocusRequester: FocusRequester?,
  nextFocusRequester: FocusRequester?,
  onClick: () -> Unit,
  onFocused: () -> Unit,
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(if (isFocused) 1.06f else 1.0f, label = "osd_btn_scale")
  val isRtl = LocalAppLanguage.current.layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl

  val borderBrush =
    when {
      isFocused -> Brush.linearGradient(listOf(BroadcastCrimsonBright, BroadcastOrange))
      isHighlighted -> Brush.linearGradient(listOf(highlightTint, BroadcastOrange))
      else -> Brush.linearGradient(listOf(BroadcastBorder, BroadcastBorder))
    }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color =
      when {
        isFocused -> BroadcastCardFocused
        isHighlighted -> highlightTint.copy(alpha = 0.18f)
        else -> BroadcastSurfaceElevated.copy(alpha = 0.85f)
      },
    border = BorderStroke(if (isFocused) 2.dp else 1.dp, borderBrush),
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .height(48.dp)
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
        }
        .focusRequester(focusRequester)
        .focusProperties {
          if (isRtl) {
            if (prevFocusRequester != null) right = prevFocusRequester
            if (nextFocusRequester != null) left = nextFocusRequester
          } else {
            if (prevFocusRequester != null) left = prevFocusRequester
            if (nextFocusRequester != null) right = nextFocusRequester
          }
        }
        .onFocusChanged {
          isFocused = it.isFocused
          if (it.isFocused) onFocused()
        }
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (isHighlighted) highlightTint else if (isFocused) Color.White else BroadcastTextPrimary,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (isFocused) Color.White else BroadcastTextPrimary,
        maxLines = 1,
      )
    }
  }
}
