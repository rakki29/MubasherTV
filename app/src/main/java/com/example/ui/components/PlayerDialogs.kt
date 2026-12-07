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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.R
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.model.Channel
import com.example.model.ChannelEpg
import com.example.model.MediaTrackOption
import com.example.model.StreamTelemetry
import com.example.model.VideoQualityOption
import com.example.ui.OsdDialog
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.BroadcastBorder
import com.example.ui.theme.BroadcastCardFocused
import com.example.ui.theme.BroadcastCrimson
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastLiveDot
import com.example.ui.theme.BroadcastOrange
import com.example.ui.theme.BroadcastSurfaceElevated
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.util.AppUpdateChecker
import com.example.util.AppUpdateInfo
import com.example.util.AppUpdateState
import kotlinx.coroutines.delay

@Composable
fun PlayerDialogsOverlay(
  activeDialog: OsdDialog,
  channel: Channel?,
  epg: ChannelEpg?,
  telemetry: StreamTelemetry,
  videoQualities: List<VideoQualityOption>,
  audioTracks: List<MediaTrackOption>,
  subtitleTracks: List<MediaTrackOption>,
  onSelectQuality: (VideoQualityOption) -> Unit,
  onSelectAudio: (MediaTrackOption) -> Unit,
  onSelectSubtitle: (MediaTrackOption) -> Unit,
  onDismiss: () -> Unit,
) {
  if (activeDialog == OsdDialog.NONE) return

  val strings = LocalAppStrings.current
  val language = LocalAppLanguage.current
  val primaryFocusRequester = remember { FocusRequester() }

  LaunchedEffect(activeDialog) {
    delay(16L)
    runCatching { primaryFocusRequester.requestFocus() }
  }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = 0.68f))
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
          .widthIn(max = 500.dp)
          .clip(RoundedCornerShape(18.dp))
          .background(Color(0xF50E1014))
          .border(1.5.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {},
          )
          .padding(18.dp)
          .testTag("player_osd_dialog"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      val (titleText, iconPainter) =
        when (activeDialog) {
          OsdDialog.QUALITY -> strings.dialogQualityTitle to painterResource(R.drawable.ic_high_quality)
          OsdDialog.AUDIO -> strings.dialogAudioTitle to painterResource(R.drawable.ic_audiotrack)
          OsdDialog.SUBTITLES -> strings.dialogSubtitlesTitle to painterResource(R.drawable.ic_subtitles)
          OsdDialog.STREAM_INFO -> strings.dialogStreamInfoTitle to rememberVectorPainter(Icons.Rounded.Info)
          OsdDialog.NONE -> strings.dialogStreamInfoTitle to rememberVectorPainter(Icons.Rounded.Info)
        }

      DialogHeader(
        title = titleText,
        iconPainter = iconPainter,
        closeFocusRequester =
          if (activeDialog == OsdDialog.STREAM_INFO) primaryFocusRequester else null,
        onClose = onDismiss,
      )

      HorizontalDivider(color = BroadcastBorder)

      when (activeDialog) {
        OsdDialog.QUALITY -> {
          if (videoQualities.size <= 1) {
            if (videoQualities.size == 1) {
              OptionRow(
                label = videoQualities.first().label,
                isSelected = true,
                focusRequester = primaryFocusRequester,
                onClick = onDismiss,
              )
            }
            Text(
              text = strings.dialogNoQualities,
              style = MaterialTheme.typography.bodyMedium,
              color = BroadcastTextSecondary,
              modifier = Modifier.padding(vertical = 8.dp),
            )
            if (videoQualities.isEmpty()) {
              DialogActionCloseButton(
                focusRequester = primaryFocusRequester,
                onClick = onDismiss,
              )
            }
          } else {
            Column(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
              videoQualities.forEachIndexed { idx, quality ->
                val displayLabel =
                  if (quality.isAutoOption) strings.qualityAutoOption else quality.label
                OptionRow(
                  label = displayLabel,
                  isSelected = quality.isSelected,
                  focusRequester = if (idx == 0) primaryFocusRequester else null,
                  onClick = { onSelectQuality(quality) },
                )
              }
            }
          }
        }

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
                OptionRow(
                  label = track.label,
                  isSelected = track.isSelected,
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
              val label =
                if (track.isDisabledOption) strings.subtitleOffOption else track.label
              OptionRow(
                label = label,
                isSelected = track.isSelected,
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
            HorizontalDivider(color = BroadcastBorder)
            InfoKeyValue(strings.infoResolution, telemetry.resolutionLabel, valueColor = Color.White)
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
fun ExitConfirmDialog(
  visible: Boolean,
  onConfirmExit: () -> Unit,
  onDismiss: () -> Unit,
) {
  if (!visible) return

  val strings = LocalAppStrings.current
  val stayFocusRequester = remember { FocusRequester() }

  LaunchedEffect(visible) {
    delay(16L)
    runCatching { stayFocusRequester.requestFocus() }
  }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = 0.72f))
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
          .widthIn(max = 420.dp)
          .clip(RoundedCornerShape(18.dp))
          .background(Color(0xF70E1014))
          .border(1.5.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {},
          )
          .padding(20.dp)
          .testTag("exit_confirm_dialog"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(24.dp),
        )
        Text(
          text = strings.exitDialogTitle,
          style = MaterialTheme.typography.titleLarge,
          color = Color.White,
          fontWeight = FontWeight.Bold,
        )
      }

      Text(
        text = strings.exitDialogMessage,
        style = MaterialTheme.typography.bodyMedium,
        color = BroadcastTextSecondary,
      )

      Spacer(modifier = Modifier.height(4.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        var stayFocused by remember { mutableStateOf(false) }
        Surface(
          onClick = onDismiss,
          shape = RoundedCornerShape(12.dp),
          color = if (stayFocused) Color.White else BroadcastSurfaceElevated,
          border = BorderStroke(if (stayFocused) 2.dp else 1.dp, if (stayFocused) Color.White else BroadcastBorder),
          modifier =
            Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .height(46.dp)
              .focusRequester(stayFocusRequester)
              .onFocusChanged { stayFocused = it.isFocused }
              .testTag("exit_dialog_stay_button"),
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
              text = strings.exitCancelButton,
              style = MaterialTheme.typography.labelMedium,
              color = if (stayFocused) Color(0xFF090A0D) else Color.White,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        var exitFocused by remember { mutableStateOf(false) }
        Surface(
          onClick = onConfirmExit,
          shape = RoundedCornerShape(12.dp),
          color = if (exitFocused) BroadcastLiveDot else BroadcastSurfaceElevated,
          border = BorderStroke(if (exitFocused) 2.dp else 1.dp, if (exitFocused) Color.White else BroadcastLiveDot.copy(alpha = 0.6f)),
          modifier =
            Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .height(46.dp)
              .onFocusChanged { exitFocused = it.isFocused }
              .testTag("exit_dialog_confirm_button"),
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
              text = strings.exitConfirmButton,
              style = MaterialTheme.typography.labelMedium,
              color = Color.White,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }
    }
  }
}

@Composable
fun StartupUpdateDialog(
  visible: Boolean,
  updateState: AppUpdateState,
  onUpdateNow: (AppUpdateInfo) -> Unit,
  onRetryInstall: () -> Unit,
  onUninstallOldApp: () -> Unit,
  onOpenUrl: (String) -> Unit,
  onIgnore: () -> Unit,
) {
  if (!visible) return

  val latestInfo: AppUpdateInfo? =
    when (updateState) {
      is AppUpdateState.Available -> updateState.info
      is AppUpdateState.Downloading -> updateState.info
      is AppUpdateState.ReadyToInstall -> updateState.info
      is AppUpdateState.Error -> null
      else -> return
    }

  val strings = LocalAppStrings.current
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val lifecycleOwner = LocalLifecycleOwner.current
  var resumeTick by remember { mutableIntStateOf(0) }

  val primaryFocusRequester = remember { FocusRequester() }
  val ignoreFocusRequester = remember { FocusRequester() }
  val secondaryFocusRequester = remember { FocusRequester() }

  DisposableEffect(lifecycleOwner) {
    val observer =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
          resumeTick++
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(visible, updateState::class, resumeTick) {
    delay(24L)
    val target =
      when (updateState) {
        is AppUpdateState.Downloading -> ignoreFocusRequester
        else -> primaryFocusRequester
      }
    runCatching { target.requestFocus() }
  }

  val versionLabel = latestInfo?.latestVersion?.ifBlank { BuildConfig.VERSION_NAME } ?: BuildConfig.VERSION_NAME
  val highlightsText =
    formatStartupUpdateNotes(
      rawNotes = latestInfo?.releaseNotes.orEmpty(),
      fallbackHighlights = strings.startupUpdateDefaultHighlights,
    )

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = 0.74f))
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onIgnore,
        )
        .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .widthIn(max = 520.dp)
          .clip(RoundedCornerShape(20.dp))
          .background(Color(0xF70E1014))
          .border(
            1.5.dp,
            Brush.linearGradient(listOf(BroadcastEmerald, BroadcastOrange)),
            RoundedCornerShape(20.dp),
          )
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {},
          )
          .padding(20.dp)
          .testTag("startup_update_dialog"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            tint = BroadcastEmerald,
            modifier = Modifier.size(26.dp),
          )
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = strings.startupUpdateTitle(versionLabel),
              style = MaterialTheme.typography.titleLarge,
              color = Color.White,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (latestInfo != null) {
              Text(
                text = "v${BuildConfig.VERSION_NAME} → v$versionLabel",
                style = MaterialTheme.typography.labelMedium,
                color = BroadcastOrange,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }

      HorizontalDivider(color = BroadcastBorder)

      Text(
        text = strings.startupUpdateWhatsNewLabel,
        style = MaterialTheme.typography.labelLarge,
        color = BroadcastEmerald,
        fontWeight = FontWeight.Bold,
      )

      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(max = 170.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(BroadcastSurfaceElevated.copy(alpha = 0.72f))
            .border(1.dp, BroadcastBorder, RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
      ) {
        Text(
          text = highlightsText,
          style = MaterialTheme.typography.bodyMedium,
          color = BroadcastTextPrimary,
        )
      }

      when (updateState) {
        is AppUpdateState.Downloading -> {
          Text(
            text =
              strings.updateDownloadingProgress(
                updateState.progressPercent,
                updateState.downloadedMb,
                updateState.totalMb,
              ),
            style = MaterialTheme.typography.bodySmall,
            color = BroadcastEmerald,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("startup_update_progress_text"),
          )
          if (updateState.progressPercent > 0) {
            LinearProgressIndicator(
              progress = { (updateState.progressPercent / 100f).coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
              color = BroadcastEmerald,
              trackColor = BroadcastBorder,
            )
          } else {
            LinearProgressIndicator(
              modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
              color = BroadcastEmerald,
              trackColor = BroadcastBorder,
            )
          }
        }

        is AppUpdateState.ReadyToInstall -> {
          Text(
            text = strings.updateInstallFailedHint,
            style = MaterialTheme.typography.bodySmall,
            color = BroadcastEmerald,
          )
        }

        is AppUpdateState.Error -> {
          Text(
            text =
              if (updateState.isSignatureMismatch) strings.updateSignatureMismatchHint
              else updateState.message.ifBlank { strings.updateCheckFailed },
            style = MaterialTheme.typography.bodySmall,
            color = if (updateState.isSignatureMismatch) BroadcastAmber else BroadcastCrimson,
          )
        }

        else -> Unit
      }

      Text(
        text = strings.startupUpdateIgnoreHint,
        style = MaterialTheme.typography.labelSmall,
        color = BroadcastTextSecondary,
      )

      when (updateState) {
        is AppUpdateState.Available -> {
          val info = updateState.info
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            StartupUpdateDialogButton(
              label = strings.startupUpdateNowButton,
              onClick = {
                if (info.isDirectApk) onUpdateNow(info) else onOpenUrl(info.downloadUrl)
              },
              isPrimary = true,
              accentColor = BroadcastEmerald,
              modifier =
                Modifier
                  .weight(1f)
                  .focusRequester(primaryFocusRequester)
                  .focusProperties {
                    if (isRtl) left = ignoreFocusRequester else right = ignoreFocusRequester
                  }
                  .testTag("startup_update_now_button"),
            )
            StartupUpdateDialogButton(
              label = strings.startupUpdateIgnoreButton,
              onClick = onIgnore,
              isPrimary = false,
              accentColor = BroadcastBorder,
              modifier =
                Modifier
                  .weight(1f)
                  .focusRequester(ignoreFocusRequester)
                  .focusProperties {
                    if (isRtl) right = primaryFocusRequester else left = primaryFocusRequester
                  }
                  .testTag("startup_update_ignore_button"),
            )
          }
        }

        is AppUpdateState.Downloading -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            StartupUpdateDialogButton(
              label = strings.startupUpdateHideButton,
              onClick = onIgnore,
              isPrimary = false,
              accentColor = BroadcastBorder,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .focusRequester(ignoreFocusRequester)
                  .testTag("startup_update_hide_button"),
            )
          }
        }

        is AppUpdateState.ReadyToInstall -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            StartupUpdateDialogButton(
              label =
                if (updateState.needsInstallPermission) strings.updateAllowUnknownSourcesButton
                else strings.updateInstallNowButton,
              onClick = onRetryInstall,
              isPrimary = true,
              accentColor = BroadcastEmerald,
              modifier =
                Modifier
                  .weight(1f)
                  .focusRequester(primaryFocusRequester)
                  .focusProperties {
                    if (isRtl) left = ignoreFocusRequester else right = ignoreFocusRequester
                  }
                  .testTag("startup_update_install_button"),
            )
            StartupUpdateDialogButton(
              label = strings.startupUpdateIgnoreButton,
              onClick = onIgnore,
              isPrimary = false,
              accentColor = BroadcastBorder,
              modifier =
                Modifier
                  .weight(1f)
                  .focusRequester(ignoreFocusRequester)
                  .focusProperties {
                    if (isRtl) right = primaryFocusRequester else left = primaryFocusRequester
                  }
                  .testTag("startup_update_ignore_button"),
            )
          }
        }

        is AppUpdateState.Error -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (updateState.isSignatureMismatch) {
              StartupUpdateDialogButton(
                label = strings.updateUninstallOldButton,
                onClick = onUninstallOldApp,
                isPrimary = true,
                accentColor = BroadcastAmber,
                iconVector = Icons.Rounded.Delete,
                modifier =
                  Modifier
                    .weight(1f)
                    .focusRequester(primaryFocusRequester)
                    .focusProperties {
                      if (isRtl) left = secondaryFocusRequester else right = secondaryFocusRequester
                    }
                    .testTag("startup_update_uninstall_button"),
              )
              StartupUpdateDialogButton(
                label = strings.updateDownloadButton,
                onClick = { onOpenUrl(AppUpdateChecker.GITHUB_RELEASES_PAGE_URL) },
                isPrimary = false,
                accentColor = BroadcastBorder,
                modifier =
                  Modifier
                    .weight(1f)
                    .focusRequester(secondaryFocusRequester)
                    .focusProperties {
                      if (isRtl) {
                        right = primaryFocusRequester
                        left = ignoreFocusRequester
                      } else {
                        left = primaryFocusRequester
                        right = ignoreFocusRequester
                      }
                    }
                    .testTag("startup_update_open_url_button"),
              )
              StartupUpdateDialogButton(
                label = strings.startupUpdateIgnoreButton,
                onClick = onIgnore,
                isPrimary = false,
                accentColor = BroadcastBorder,
                modifier =
                  Modifier
                    .weight(1f)
                    .focusRequester(ignoreFocusRequester)
                    .focusProperties {
                      if (isRtl) right = secondaryFocusRequester else left = secondaryFocusRequester
                    }
                    .testTag("startup_update_ignore_button"),
              )
            } else {
              StartupUpdateDialogButton(
                label = strings.updateDownloadButton,
                onClick = { onOpenUrl(AppUpdateChecker.GITHUB_RELEASES_PAGE_URL) },
                isPrimary = true,
                accentColor = BroadcastEmerald,
                modifier =
                  Modifier
                    .weight(1f)
                    .focusRequester(primaryFocusRequester)
                    .focusProperties {
                      if (isRtl) left = ignoreFocusRequester else right = ignoreFocusRequester
                    }
                    .testTag("startup_update_open_url_button"),
              )
              StartupUpdateDialogButton(
                label = strings.startupUpdateIgnoreButton,
                onClick = onIgnore,
                isPrimary = false,
                accentColor = BroadcastBorder,
                modifier =
                  Modifier
                    .weight(1f)
                    .focusRequester(ignoreFocusRequester)
                    .focusProperties {
                      if (isRtl) right = primaryFocusRequester else left = primaryFocusRequester
                    }
                    .testTag("startup_update_ignore_button"),
              )
            }
          }
        }

        else -> Unit
      }
    }
  }
}

@Composable
private fun StartupUpdateDialogButton(
  label: String,
  onClick: () -> Unit,
  isPrimary: Boolean,
  accentColor: Color,
  modifier: Modifier = Modifier,
  iconVector: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
  var focused by remember { mutableStateOf(false) }
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color =
      when {
        focused && isPrimary -> accentColor
        focused -> Color.White
        isPrimary -> accentColor.copy(alpha = 0.24f)
        else -> BroadcastSurfaceElevated
      },
    border =
      BorderStroke(
        width = if (focused) 2.dp else 1.5.dp,
        color = if (focused) Color.White else accentColor,
      ),
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .height(48.dp)
        .onFocusChanged { focused = it.isFocused },
  ) {
    Row(
      modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      if (iconVector != null) {
        Icon(
          imageVector = iconVector,
          contentDescription = null,
          tint = if (focused) Color(0xFF090A0D) else Color.White,
          modifier = Modifier.size(18.dp).padding(end = 4.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (focused) Color(0xFF090A0D) else Color.White,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

internal fun formatStartupUpdateNotes(
  rawNotes: String,
  fallbackHighlights: String,
): String {
  val lines =
    rawNotes
      .lineSequence()
      .map { it.trim() }
      .filter { it.isNotBlank() }
      .filterNot { line ->
        line.startsWith("http://", ignoreCase = true) ||
          line.startsWith("https://", ignoreCase = true) ||
          line.contains("Full Changelog", ignoreCase = true) ||
          line.startsWith("**Full Changelog", ignoreCase = true)
      }
      .map { line ->
        line
          .replace(Regex("^#+\\s*"), "")
          .replace(Regex("^[*•-]\\s*"), "• ")
          .replace("**", "")
          .trim()
      }
      .filter { it.isNotBlank() && it != "•" }
      .take(6)
      .toList()
  return if (lines.isNotEmpty()) lines.joinToString("\n") else fallbackHighlights
}

@Composable
private fun DialogHeader(
  title: String,
  iconPainter: Painter,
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
        painter = iconPainter,
        contentDescription = null,
        tint = Color.White,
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
      color = if (closeFocused) Color.White else BroadcastSurfaceElevated,
      border = BorderStroke(1.5.dp, if (closeFocused) Color.White else BroadcastBorder),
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
          tint = if (closeFocused) Color(0xFF090A0D) else BroadcastTextPrimary,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
private fun OptionRow(
  label: String,
  isSelected: Boolean,
  focusRequester: FocusRequester?,
  onClick: () -> Unit,
) {
  var isFocused by remember { mutableStateOf(false) }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color =
      when {
        isFocused -> Color.White
        isSelected -> BroadcastCardFocused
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
        .onFocusChanged { isFocused = it.isFocused },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        color = if (isFocused) Color(0xFF090A0D) else BroadcastTextPrimary,
        fontWeight = if (isFocused || isSelected) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (isSelected) {
        Icon(
          imageVector = Icons.Rounded.CheckCircle,
          contentDescription = null,
          tint = if (isFocused) Color(0xFF090A0D) else BroadcastEmerald,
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
    color = if (isFocused) Color.White else BroadcastSurfaceElevated,
    border = BorderStroke(1.5.dp, if (isFocused) Color.White else BroadcastBorder),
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
        color = if (isFocused) Color(0xFF090A0D) else Color.White,
        fontWeight = FontWeight.Bold,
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
