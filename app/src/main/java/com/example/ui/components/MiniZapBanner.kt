package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Channel
import com.example.ui.theme.BroadcastCrimson
import com.example.ui.theme.BroadcastOrange
import com.example.ui.theme.BroadcastSurfaceGlass
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary

@Composable
fun MiniZapBanner(
  visible: Boolean,
  channel: Channel?,
  programTitle: String,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(
    visible = visible && channel != null,
    enter = fadeIn() + slideInVertically { it / 2 },
    exit = fadeOut() + slideOutVertically { it / 2 },
    modifier = modifier,
  ) {
    if (channel != null) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.BottomCenter,
      ) {
        Row(
          modifier =
            Modifier
              .widthIn(max = 640.dp)
              .fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(BroadcastSurfaceGlass)
              .border(
                1.5.dp,
                Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange)),
                RoundedCornerShape(18.dp),
              )
              .padding(horizontal = 18.dp, vertical = 14.dp)
              .testTag("mini_zap_banner"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Box(
            modifier =
              Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange)))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = channel.number.toString().padStart(2, '0'),
              style = MaterialTheme.typography.titleMedium,
              color = BroadcastTextPrimary,
              fontWeight = FontWeight.Bold,
            )
          }

          ChannelLogoBadge(
            logoUrl = channel.logoUrl,
            channelName = channel.nameAr.ifBlank { channel.nameEn },
            size = 48.dp,
            isCircular = true,
            isHighlighted = true,
          )

          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = channel.nameAr.ifBlank { channel.nameEn },
                style = MaterialTheme.typography.titleLarge,
                color = BroadcastTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(50))
                    .background(BroadcastCrimson.copy(alpha = 0.25f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
              ) {
                Box(
                  modifier =
                    Modifier
                      .size(6.dp)
                      .clip(CircleShape)
                      .background(BroadcastCrimson)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                  text = stringResource(R.string.live_badge),
                  style = MaterialTheme.typography.labelSmall,
                  color = BroadcastTextPrimary,
                )
              }
            }

            Text(
              text = programTitle,
              style = MaterialTheme.typography.bodyMedium,
              color = BroadcastTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}
