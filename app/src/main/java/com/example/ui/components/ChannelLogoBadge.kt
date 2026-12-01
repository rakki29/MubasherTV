package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.BroadcastBorder
import com.example.ui.theme.BroadcastCrimson
import com.example.ui.theme.BroadcastTextPrimary

@Composable
fun ChannelLogoBadge(
  logoUrl: String,
  channelName: String,
  size: Dp = 48.dp,
  modifier: Modifier = Modifier,
) {
  var loadFailed by remember(logoUrl) { mutableStateOf(false) }

  Box(
    modifier =
      modifier
        .size(size)
        .clip(RoundedCornerShape(12.dp))
        .background(Color.White.copy(alpha = 0.94f))
        .border(1.dp, BroadcastBorder.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
        .padding(6.dp),
    contentAlignment = Alignment.Center,
  ) {
    if (logoUrl.isNotBlank() && !loadFailed) {
      AsyncImage(
        model = logoUrl,
        contentDescription = stringResource(R.string.cd_channel_logo, channelName),
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
        onError = { loadFailed = true },
      )
    } else {
      Icon(
        imageVector = Icons.Rounded.LiveTv,
        contentDescription = stringResource(R.string.cd_channel_logo, channelName),
        tint = BroadcastCrimson,
        modifier = Modifier.size(size * 0.55f),
      )
    }
  }
}
