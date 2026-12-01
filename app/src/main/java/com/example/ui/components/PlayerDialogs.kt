package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.model.Channel
import com.example.model.ChannelEpg
import com.example.model.MediaTrackOption
import com.example.model.StreamTelemetry
import com.example.ui.OsdDialog
import com.example.ui.theme.BroadcastBorder
import com.example.ui.theme.BroadcastCardFocused
import com.example.ui.theme.BroadcastCrimson
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastOrange
import com.example.ui.theme.BroadcastSurfaceElevated
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import kotlinx.coroutines.delay

@Composable
fun PlayerDialogsOverlay(
  activeDialog: OsdDialog,
  channel: Channel?,
  epg: ChannelEpg?,
  telemetry: StreamTelemetry,
  audioTracks: List<MediaTrackOption>,
  subtitleTracks: List<MediaTrackOption>,
  onSelectAudio: (MediaTrackOption) -> Unit,
  onSelectSubtitle: (MediaTrackOption) -> Unit,
  onDismiss: () -> Unit,
) {
  if (activeDialog == OsdDialog.NONE) return

  val strings = LocalAppStrings.current
  val language = LocalAppLanguage.current
  val primaryFocusRequester = remember { FocusRequester() }

  LaunchedEffect(activeDialog) {
    delay(60L)
    runCatching { primaryFocusRequester.requestFocus() }
  }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = 0.62f))
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onDismiss,
        )
        .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .widthIn(max = 520.dp)
          .clip(RoundedCornerShape(22.dp))
          .background(Color(0xF50B101C))
          .border(
            1.5.dp,
            Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange)),
            RoundedCornerShape(22.dp),
          )
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {},
          )
          .padding(20.dp)
          .testTag("player_osd_dialog"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      val (titleText, icon) =
        when (activeDialog) {
          OsdDialog.AUDIO -> strings.dialogAudioTitle to Icons.Rounded.Audiotrack
          OsdDialog.SUBTITLES -> strings.dialogSubtitlesTitle to Icons.Rounded.Subtitles
          OsdDialog.STREAM_INFO -> strings.dialogStreamInfoTitle to Icons.Rounded.Info
          OsdDialog.NONE -> strings.dialogStreamInfoTitle to Icons.Rounded.Info
        }

      DialogHeader(
        title = titleText,
        icon = icon,
        closeFocusRequester =
          if (activeDialog == OsdDialog.STREAM_INFO) primaryFocusRequester else null,
        onClose = onDismiss,
      )

      HorizontalDivider(color = BroadcastBorder)

      when (activeDialog) {
        OsdDialog.AUDIO -> {
          if (audioTracks.isEmpty()) {
            Text(
              text = strings.dialogNoAudio,
              style = MaterialTheme.typography.bodyMedium,
              color = BroadcastTextSecondary,
              modifier = Modifier.padding(vertical = 12.dp),
            )
            DialogActionCloseButton(
              focusRequester = primaryFocusRequester,
              onClick = onDismiss,
            )
          } else {
            Column(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
              audioTracks.forEachIndexed { idx, track ->
                TrackOptionRow(
                  option = track,
                  focusRequester = if (idx == 0) primaryFocusRequester else null,
                  onClick = { onSelectAudio(track) },
                )
              }
            }
          }
        }

        OsdDialog.SUBTITLES -> {
          if (subtitleTracks.size <= 1) {
            Text(
              text = strings.dialogNoSubtitles,
              style = MaterialTheme.typography.bodyMedium,
              color = BroadcastTextSecondary,
              modifier = Modifier.padding(vertical = 8.dp),
            )
          }
          Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.verticalScroll(rememberScrollState()),
          ) {
            subtitleTracks.forEachIndexed { idx, track ->
              val localizedTrack =
                if (track.isDisabledOption) track.copy(label = strings.subtitleOffOption)
                else track
              TrackOptionRow(
                option = localizedTrack,
                focusRequester = if (idx == 0) primaryFocusRequester else null,
                onClick = { onSelectSubtitle(track) },
              )
            }
          }
        }

        OsdDialog.STREAM_INFO -> {
          Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.verticalScroll(rememberScrollState()),
          ) {
            if (channel != null) {
              InfoKeyValue(strings.infoChannel, channel.displayName(language))
            }
            epg?.current?.let { cur ->
              InfoKeyValue(strings.infoCurrentProg, cur.title)
              if (cur.description.isNotBlank()) {
                Text(
                  text = cur.description,
                  style = MaterialTheme.typography.bodyMedium,
                  color = BroadcastTextSecondary,
                )
              }
            }
            epg?.next?.let { nxt ->
              InfoKeyValue(strings.infoNextProg, nxt.title)
            }
            HorizontalDivider(color = BroadcastBorder.copy(alpha = 0.6f))
            InfoKeyValue(strings.infoResolution, telemetry.resolutionLabel, valueColor = BroadcastEmerald)
            InfoKeyValue(strings.infoCodecs, "${telemetry.videoCodec} • ${telemetry.audioCodec}")
            InfoKeyValue(strings.infoBitrate, telemetry.bitrateLabel)
            InfoKeyValue(strings.infoFramerate, telemetry.frameRateLabel)
            InfoKeyValue(strings.infoBuffer, telemetry.bufferStateLabel)
            if (telemetry.streamUrl.isNotBlank()) {
              InfoKeyValue(strings.infoSource, telemetry.streamUrl)
            }
          }
        }

        OsdDialog.NONE -> Unit
      }
    }
  }
}

@Composable
private fun DialogHeader(
  title: String,
  icon: ImageVector,
  closeFocusRequester: FocusRequester?,
  onClose: () -> Unit,
) {
  val strings = LocalAppStrings.current
  var closeFocused by remember { mutableStateOf(false) }

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = BroadcastOrange,
        modifier = Modifier.size(22.dp),
      )
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = BroadcastTextPrimary,
        fontWeight = FontWeight.Bold,
      )
    }

    Surface(
      onClick = onClose,
      shape = RoundedCornerShape(10.dp),
      color = if (closeFocused) BroadcastCardFocused else BroadcastSurfaceElevated,
      border = BorderStroke(1.5.dp, if (closeFocused) BroadcastOrange else BroadcastBorder),
      modifier =
        Modifier
          .minimumInteractiveComponentSize()
          .size(44.dp)
          .then(if (closeFocusRequester != null) Modifier.focusRequester(closeFocusRequester) else Modifier)
          .onFocusChanged { closeFocused = it.isFocused }
          .testTag("dialog_close_button"),
    ) {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = strings.actionClose,
          tint = BroadcastTextPrimary,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
private fun TrackOptionRow(
  option: MediaTrackOption,
  focusRequester: FocusRequester?,
  onClick: () -> Unit,
) {
  var isFocused by remember { mutableStateOf(false) }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color =
      when {
        isFocused -> BroadcastCardFocused
        option.isSelected -> BroadcastCrimson.copy(alpha = 0.22f)
        else -> BroadcastSurfaceElevated
      },
    border =
      BorderStroke(
        width = if (isFocused || option.isSelected) 1.5.dp else 1.dp,
        color = if (isFocused) BroadcastOrange else if (option.isSelected) BroadcastCrimson else BroadcastBorder,
      ),
    modifier =
      Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .onFocusChanged { isFocused = it.isFocused },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = option.label,
        style = MaterialTheme.typography.bodyLarge,
        color = BroadcastTextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (option.isSelected) {
        Icon(
          imageVector = Icons.Rounded.CheckCircle,
          contentDescription = null,
          tint = BroadcastEmerald,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
private fun DialogActionCloseButton(
  focusRequester: FocusRequester,
  onClick: () -> Unit,
) {
  val strings = LocalAppStrings.current
  var isFocused by remember { mutableStateOf(false) }
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color = if (isFocused) BroadcastCrimson else BroadcastSurfaceElevated,
    border = BorderStroke(1.5.dp, if (isFocused) BroadcastOrange else BroadcastBorder),
    modifier =
      Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .height(48.dp)
        .focusRequester(focusRequester)
        .onFocusChanged { isFocused = it.isFocused },
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
      Text(
        text = strings.actionClose,
        style = MaterialTheme.typography.labelMedium,
        color = Color.White,
      )
    }
  }
}

@Composable
private fun InfoKeyValue(
  label: String,
  value: String,
  valueColor: Color = BroadcastTextPrimary,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = BroadcastTextSecondary,
      modifier = Modifier.padding(end = 12.dp),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      color = valueColor,
      fontWeight = FontWeight.SemiBold,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
