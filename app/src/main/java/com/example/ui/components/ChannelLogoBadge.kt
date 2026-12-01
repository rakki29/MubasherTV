package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.BroadcastCrimson
import com.example.ui.theme.BroadcastOrange
import com.example.ui.theme.BroadcastSurface

@Composable
fun ChannelLogoBadge(
  logoUrl: String,
  channelName: String,
  size: Dp = 48.dp,
  isCircular: Boolean = false,
  isHighlighted: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val strings = LocalAppStrings.current
  val shape = if (isCircular) CircleShape else RoundedCornerShape(12.dp)
  val borderBrush =
    if (isHighlighted) {
      Brush.linearGradient(listOf(BroadcastCrimson, BroadcastOrange))
    } else {
      Brush.linearGradient(listOf(Color(0xFFE2E8F0), Color(0xFFCBD5E1)))
    }

  Box(
    modifier =
      modifier
        .size(size)
        .clip(shape)
        .background(Color.White)
        .border(if (isHighlighted) 2.dp else 1.dp, borderBrush, shape)
        .padding(5.dp),
    contentAlignment = Alignment.Center,
  ) {
    if (logoUrl.isNotBlank()) {
      SubcomposeAsyncImage(
        model =
          ImageRequest.Builder(LocalContext.current)
            .data(logoUrl)
            .crossfade(true)
            .build(),
        contentDescription = "${strings.appName} - $channelName",
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize().clip(shape),
        loading = {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
              modifier = Modifier.size(size * 0.35f),
              strokeWidth = 2.dp,
              color = BroadcastCrimson,
            )
          }
        },
        error = {
          BrandedLogoFallback(channelName = channelName, size = size)
        },
      )
    } else {
      BrandedLogoFallback(channelName = channelName, size = size)
    }
  }
}

@Composable
private fun BrandedLogoFallback(
  channelName: String,
  size: Dp,
) {
  val shortLabel = channelName.trim().take(2).uppercase()
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .clip(RoundedCornerShape(8.dp))
        .background(
          Brush.linearGradient(listOf(BroadcastSurface, Color(0xFF1E293B)))
        ),
    contentAlignment = Alignment.Center,
  ) {
    if (shortLabel.isNotEmpty()) {
      Text(
        text = shortLabel,
        style = MaterialTheme.typography.labelMedium,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
      )
    } else {
      Icon(
        imageVector = Icons.Rounded.LiveTv,
        contentDescription = null,
        tint = BroadcastCrimson,
        modifier = Modifier.size(size * 0.45f),
      )
    }
  }
}
