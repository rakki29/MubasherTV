package com.example

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MubasherPlayerScreen
import com.example.ui.MubasherViewModel
import com.example.ui.OverlayFocusTarget
import com.example.ui.theme.MubasherTvTheme

class MainActivity : ComponentActivity() {

  private val viewModel: MubasherViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    hideSystemBarsForFullscreenPlayback()

    setContent {
      MubasherTvTheme {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()

        BackHandler(enabled = uiState.isOverlayVisible) {
          viewModel.hideOverlay()
        }

        MubasherPlayerScreen(
          viewModel = viewModel,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus) {
      hideSystemBarsForFullscreenPlayback()
    }
  }

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    if (event.action == KeyEvent.ACTION_DOWN) {
      val overlayVisible = viewModel.uiState.value.isOverlayVisible
      when (event.keyCode) {
        KeyEvent.KEYCODE_CHANNEL_UP -> {
          viewModel.nextChannel()
          return true
        }
        KeyEvent.KEYCODE_CHANNEL_DOWN -> {
          viewModel.previousChannel()
          return true
        }
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE -> {
          viewModel.playerManager.togglePlayPause()
          return true
        }
        KeyEvent.KEYCODE_MENU,
        KeyEvent.KEYCODE_INFO -> {
          viewModel.toggleOverlay()
          return true
        }
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER -> {
          if (!overlayVisible) {
            viewModel.showOverlay(OverlayFocusTarget.CHANNEL_LIST)
            return true
          } else {
            viewModel.resetOverlayAutoHide()
          }
        }
        KeyEvent.KEYCODE_DPAD_UP -> {
          if (!overlayVisible) {
            // Pressing DPAD_UP opens and focuses Current Program details in the Info Panel
            viewModel.openInfoCurrentProgram()
            return true
          } else {
            viewModel.resetOverlayAutoHide()
          }
        }
        KeyEvent.KEYCODE_DPAD_RIGHT -> {
          if (!overlayVisible) {
            // Pressing DPAD_RIGHT opens and focuses Next Program details in the Info Panel
            viewModel.openInfoNextProgram()
            return true
          } else {
            viewModel.resetOverlayAutoHide()
          }
        }
        KeyEvent.KEYCODE_DPAD_DOWN -> {
          if (!overlayVisible) {
            viewModel.nextChannel()
            return true
          } else {
            viewModel.resetOverlayAutoHide()
          }
        }
        KeyEvent.KEYCODE_DPAD_LEFT -> {
          if (!overlayVisible) {
            viewModel.showOverlay(OverlayFocusTarget.CHANNEL_LIST)
            return true
          } else {
            viewModel.resetOverlayAutoHide()
          }
        }
      }
    }
    return super.dispatchKeyEvent(event)
  }

  private fun hideSystemBarsForFullscreenPlayback() {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior =
      WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
  }
}
