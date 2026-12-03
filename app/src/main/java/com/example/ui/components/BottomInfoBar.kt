package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.model.Channel
import com.example.model.ChannelEpg
import com.example.model.StreamTelemetry
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastBorder
import com.example.ui.theme.BroadcastCardFocused
import com.example.ui.theme.BroadcastLiveDot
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
  hasMultipleQualities: Boolean,
  actionFocusRequesters: List<FocusRequester>,
  onTogglePlayPause: () -> Unit,
  onOpenChannels: () -> Unit,
  onOpenQuality: () -> Unit,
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
    enter = fadeIn(tween(110)) + slideInVertically(tween(110)) { it / 3 },
    exit = fadeOut(tween(90)) + slideOutVertically(tween(90)) { it / 3 },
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

      BoxWithConstraints(
        modifier =
          Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(
              horizontal = if (visible) 12.dp else 16.dp,
              vertical = 10.dp,
            ),
        contentAlignment = Alignment.BottomCenter,
      ) {
        val isCompact = maxWidth < 600.dp
        val barWidthFraction = if (isCompact) 0.98f else 0.72f

        Column(
          modifier =
            Modifier
              .fillMaxWidth(barWidthFraction)
              .widthIn(min = 280.dp, max = 660.dp)
              .clip(RoundedCornerShape(18.dp))
              .background(BroadcastSurfaceGlass)
              .border(1.dp, BroadcastBorder, RoundedCornerShape(18.dp))
              .padding(
                horizontal = if (isCompact) 11.dp else 14.dp,
                vertical = if (isCompact) 9.dp else 11.dp,
              )
              .testTag("bottom_info_bar"),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          // 1. Prominent Larger Channel Logo + Name + Program + Clock
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 10.dp else 14.dp),
          ) {
            ChannelLogoBadge(
              logoUrl = channel.logoUrl,
              channelName = channel.displayName(language),
              size = if (isCompact) 52.dp else 70.dp,
              isCircular = false,
              isHighlighted = true,
            )

            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
              ) {
                Box(
                  modifier =
                    Modifier
                      .clip(RoundedCornerShape(6.dp))
                      .background(Color.White)
                      .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                  Text(
                    text = channel.number.toString().padStart(2, '0'),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF090A0D),
                    fontWeight = FontWeight.ExtraBold,
                  )
                }

                Text(
                  text = channel.displayName(language),
                  style = if (isCompact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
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
                      .background(BroadcastSurfaceElevated)
                      .border(1.dp, BroadcastBorder, RoundedCornerShape(50))
                      .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                  Box(
                    modifier =
                      Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(BroadcastLiveDot)
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = strings.liveBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }

              // Current Program
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Text(
                  text = "${strings.nowLabel}:",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = currentTitle,
                  style = MaterialTheme.typography.bodyMedium,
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
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Text(
                  text = "${strings.nextLabel}:",
                  style = MaterialTheme.typography.labelSmall,
                  color = BroadcastTextSecondary,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = if (nextStartLabel.isNotEmpty()) "$nextStartLabel  $nextTitle" else nextTitle,
                  style = MaterialTheme.typography.labelMedium,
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
                    .padding(horizontal = 6.dp, vertical = 2.dp),
              ) {
                Text(
                  text = telemetry.resolutionLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White,
                )
              }
            }
          }

          // 2. Crisp Monochrome Progress Bar
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                  .height(3.5.dp)
                  .clip(RoundedCornerShape(50))
                  .background(BroadcastBorder),
            ) {
              Box(
                modifier =
                  Modifier
                    .fillMaxWidth(progress)
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White),
              )
            }

            Text(
              text = endLabel,
              style = MaterialTheme.typography.labelSmall,
              color = BroadcastTextSecondary,
            )
          }

          // 3. Compact Quick Action Pills (with Quality Selector + Settings)
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .focusGroup()
                .horizontalScroll(rememberScrollState())
                .testTag("bottom_quick_actions_row"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            BottomActionPill(
              testTag = "play_pause_button",
              iconPainter =
                if (isPlaying) painterResource(R.drawable.ic_pause)
                else rememberVectorPainter(Icons.Rounded.PlayArrow),
              label = if (isPlaying) strings.actionPause else strings.actionPlay,
              isHighlighted = !isPlaying,
              focusRequester = actionFocusRequesters.getOrNull(0),
              onClick = {
                onUserInteraction()
                onTogglePlayPause()
              },
              onFocused = onUserInteraction,
            )

            BottomActionPill(
              testTag = "open_channels_button",
              iconPainter = painterResource(R.drawable.ic_playlist_play),
              label = strings.actionChannels,
              focusRequester = actionFocusRequesters.getOrNull(1),
              onClick = {
                onUserInteraction()
                onOpenChannels()
              },
              onFocused = onUserInteraction,
            )

            BottomActionPill(
              testTag = "video_quality_button",
              iconPainter = painterResource(R.drawable.ic_high_quality),
              label = strings.actionQuality,
              isHighlighted = hasMultipleQualities,
              focusRequester = actionFocusRequesters.getOrNull(2),
              onClick = {
                onUserInteraction()
                onOpenQuality()
              },
              onFocused = onUserInteraction,
            )

            BottomActionPill(
              testTag = "audio_track_button",
              iconPainter = painterResource(R.drawable.ic_audiotrack),
              label = strings.actionAudio,
              focusRequester = actionFocusRequesters.getOrNull(3),
              onClick = {
                onUserInteraction()
                onOpenAudio()
              },
              onFocused = onUserInteraction,
            )

            BottomActionPill(
              testTag = "subtitles_track_button",
              iconPainter = painterResource(R.drawable.ic_subtitles),
              label = strings.actionSubtitles,
              focusRequester = actionFocusRequesters.getOrNull(4),
              onClick = {
                onUserInteraction()
                onOpenSubtitles()
              },
              onFocused = onUserInteraction,
            )

            BottomActionPill(
              testTag = "stream_info_button",
              iconPainter = rememberVectorPainter(Icons.Rounded.Info),
              label = strings.actionInfo,
              focusRequester = actionFocusRequesters.getOrNull(5),
              onClick = {
                onUserInteraction()
                onOpenStreamInfo()
              },
              onFocused = onUserInteraction,
            )

            BottomActionPill(
              testTag = "favorite_channel_button",
              iconPainter =
                if (isFavorite) rememberVectorPainter(Icons.Rounded.Star)
                else painterResource(R.drawable.ic_star_outline),
              label = strings.actionFavorite,
              isHighlighted = isFavorite,
              highlightTint = BroadcastAmber,
              focusRequester = actionFocusRequesters.getOrNull(6),
              onClick = {
                onUserInteraction()
                onToggleFavorite()
              },
              onFocused = onUserInteraction,
            )

            BottomActionPill(
              testTag = "open_epg_button",
              iconPainter = painterResource(R.drawable.ic_calendar),
              label = strings.actionEpg,
              focusRequester = actionFocusRequesters.getOrNull(7),
              onClick = {
                onUserInteraction()
                onOpenEpg()
              },
              onFocused = onUserInteraction,
            )

            BottomActionPill(
              testTag = "open_settings_button",
              iconPainter = rememberVectorPainter(Icons.Rounded.Settings),
              label = strings.actionSettings,
              focusRequester = actionFocusRequesters.getOrNull(8),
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
  iconPainter: Painter,
  label: String,
  isHighlighted: Boolean = false,
  highlightTint: Color = Color.White,
  focusRequester: FocusRequester?,
  onClick: () -> Unit,
  onFocused: () -> Unit,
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
        color = if (isFocused) Color.White else if (isHighlighted) highlightTint.copy(alpha = 0.6f) else BroadcastBorder,
      ),
    modifier =
      Modifier
        .heightIn(min = 48.dp)
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .onFocusChanged {
          isFocused = it.isFocused
          if (it.isFocused) onFocused()
        }
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        painter = iconPainter,
        contentDescription = label,
        tint =
          when {
            isFocused -> Color(0xFF090A0D)
            isHighlighted -> highlightTint
            else -> BroadcastTextPrimary
          },
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (isFocused) Color(0xFF090A0D) else BroadcastTextPrimary,
        fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1,
      )
    }
  }
}
