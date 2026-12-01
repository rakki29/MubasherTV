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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Subtitles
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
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
  isZoomFill: Boolean,
  actionFocusRequesters: List<FocusRequester>,
  upFocusRequester: FocusRequester?,
  onTogglePlayPause: () -> Unit,
  onOpenAudio: () -> Unit,
  onOpenSubtitles: () -> Unit,
  onOpenStreamInfo: () -> Unit,
  onToggleFavorite: () -> Unit,
  onOpenSidebar: () -> Unit,
  onToggleAspect: () -> Unit,
  onUserInteraction: () -> Unit,
  modifier: Modifier = Modifier,
) {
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

      val programTitle = currentProgram?.title ?: channel.programTitle.ifBlank {
        stringResource(R.string.epg_default_current)
      }
      val startLabel = currentProgram?.let { timeFormatter.format(Date(it.startMillis)) } ?: "--:--"
      val endLabel = currentProgram?.let { timeFormatter.format(Date(it.endMillis)) } ?: "--:--"
      val progress = (currentProgram?.progressFraction(nowMillis) ?: 0.5f).coerceIn(0.03f, 1f)
      val currentClock = timeFormatter.format(Date(nowMillis))

      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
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
            // 1. Top Row: Channel Logo + Number + Arabic/English Name + Live Pill + Clock/Resolution
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              ChannelLogoBadge(
                logoUrl = channel.logoUrl,
                channelName = channel.nameAr.ifBlank { channel.nameEn },
                size = 54.dp,
                isCircular = false,
                isHighlighted = true,
              )

              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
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
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                  ) {
                    Text(
                      text = channel.number.toString().padStart(2, '0'),
                      style = MaterialTheme.typography.labelMedium,
                      color = Color.White,
                      fontWeight = FontWeight.Bold,
                    )
                  }

                  Text(
                    text = channel.nameAr.ifBlank { channel.nameEn },
                    style = MaterialTheme.typography.titleLarge,
                    color = BroadcastTextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                  )

                  if (isFavorite) {
                    Icon(
                      imageVector = Icons.Rounded.Star,
                      contentDescription = null,
                      tint = BroadcastAmber,
                      modifier = Modifier.size(18.dp),
                    )
                  }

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
                      text = "LIVE",
                      style = MaterialTheme.typography.labelSmall,
                      color = BroadcastCrimsonBright,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }

                // Current Program Title + Next teaser
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Text(
                    text = programTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = BroadcastTextPrimary.copy(alpha = 0.94f),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  if (nextProgram != null) {
                    Text(
                      text = "${stringResource(R.string.epg_next_label)} ${nextProgram.title}",
                      style = MaterialTheme.typography.labelSmall,
                      color = BroadcastTextSecondary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.widthIn(max = 220.dp),
                    )
                  }
                }
              }

              // Right-aligned live clock & technical pill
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

            // 2. Progress Bar with Start & End Times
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

            // 3. Quick Action Buttons Row directly below the progress bar
            Row(
              modifier = Modifier.fillMaxWidth().focusGroup().testTag("bottom_quick_actions_row"),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              // 0: Play / Pause
              BottomActionPill(
                testTag = "play_pause_button",
                icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                label = stringResource(if (isPlaying) R.string.action_pause else R.string.action_play),
                isHighlighted = !isPlaying,
                focusRequester = actionFocusRequesters[0],
                leftFocusRequester = null,
                rightFocusRequester = actionFocusRequesters[1],
                upFocusRequester = upFocusRequester,
                onClick = {
                  onUserInteraction()
                  onTogglePlayPause()
                },
                onFocused = onUserInteraction,
              )

              // 1: Audio
              BottomActionPill(
                testTag = "audio_track_button",
                icon = Icons.Rounded.Audiotrack,
                label = stringResource(R.string.action_audio),
                focusRequester = actionFocusRequesters[1],
                leftFocusRequester = actionFocusRequesters[0],
                rightFocusRequester = actionFocusRequesters[2],
                upFocusRequester = upFocusRequester,
                onClick = {
                  onUserInteraction()
                  onOpenAudio()
                },
                onFocused = onUserInteraction,
              )

              // 2: Subtitles
              BottomActionPill(
                testTag = "subtitles_track_button",
                icon = Icons.Rounded.Subtitles,
                label = stringResource(R.string.action_subtitles),
                focusRequester = actionFocusRequesters[2],
                leftFocusRequester = actionFocusRequesters[1],
                rightFocusRequester = actionFocusRequesters[3],
                upFocusRequester = upFocusRequester,
                onClick = {
                  onUserInteraction()
                  onOpenSubtitles()
                },
                onFocused = onUserInteraction,
              )

              // 3: Stream Info
              BottomActionPill(
                testTag = "stream_info_button",
                icon = Icons.Rounded.Info,
                label = stringResource(R.string.action_info),
                focusRequester = actionFocusRequesters[3],
                leftFocusRequester = actionFocusRequesters[2],
                rightFocusRequester = actionFocusRequesters[4],
                upFocusRequester = upFocusRequester,
                onClick = {
                  onUserInteraction()
                  onOpenStreamInfo()
                },
                onFocused = onUserInteraction,
              )

              // 4: Favorite
              BottomActionPill(
                testTag = "favorite_channel_button",
                icon = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                label = stringResource(R.string.action_favorite),
                isHighlighted = isFavorite,
                highlightTint = BroadcastAmber,
                focusRequester = actionFocusRequesters[4],
                leftFocusRequester = actionFocusRequesters[3],
                rightFocusRequester = actionFocusRequesters[5],
                upFocusRequester = upFocusRequester,
                onClick = {
                  onUserInteraction()
                  onToggleFavorite()
                },
                onFocused = onUserInteraction,
              )

              Spacer(modifier = Modifier.weight(1f))

              // 5: Aspect Ratio
              BottomActionPill(
                testTag = "aspect_ratio_button",
                icon = Icons.Rounded.AspectRatio,
                label = stringResource(R.string.action_aspect),
                isHighlighted = isZoomFill,
                focusRequester = actionFocusRequesters[5],
                leftFocusRequester = actionFocusRequesters[4],
                rightFocusRequester = actionFocusRequesters[6],
                upFocusRequester = upFocusRequester,
                onClick = {
                  onUserInteraction()
                  onToggleAspect()
                },
                onFocused = onUserInteraction,
              )

              // 6: Channels Sidebar Toggle
              BottomActionPill(
                testTag = "open_channels_sidebar_button",
                icon = Icons.Rounded.List,
                label = stringResource(R.string.action_channels),
                focusRequester = actionFocusRequesters[6],
                leftFocusRequester = actionFocusRequesters[5],
                rightFocusRequester = null,
                upFocusRequester = upFocusRequester,
                onClick = {
                  onUserInteraction()
                  onOpenSidebar()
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
private fun BottomActionPill(
  testTag: String,
  icon: ImageVector,
  label: String,
  isHighlighted: Boolean = false,
  highlightTint: Color = BroadcastOrange,
  focusRequester: FocusRequester,
  leftFocusRequester: FocusRequester?,
  rightFocusRequester: FocusRequester?,
  upFocusRequester: FocusRequester?,
  onClick: () -> Unit,
  onFocused: () -> Unit,
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(if (isFocused) 1.06f else 1.0f, label = "osd_btn_scale")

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
          if (leftFocusRequester != null) left = leftFocusRequester
          if (rightFocusRequester != null) right = rightFocusRequester
          if (upFocusRequester != null) up = upFocusRequester
        }
        .onFocusChanged {
          isFocused = it.isFocused
          if (it.isFocused) onFocused()
        }
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
