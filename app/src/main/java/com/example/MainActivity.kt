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
import com.example.util.AppLogger

class MainActivity : ComponentActivity() {

  private val viewModel: MubasherViewModel by viewModels()
  private var dpadCenterLongPressHandled = false

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    try {
      enableEdgeToEdge()
    } catch (t: Throwable) {
      AppLogger.logError("MainActivity.enableEdgeToEdge", t)
    }

    try {
      window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } catch (t: Throwable) {
      AppLogger.logError("MainActivity.addFlags", t)
    }

    setContent {
      MubasherTvTheme {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()

        BackHandler(enabled = uiState.isDebugLogVisible) {
          viewModel.hideDebugLog()
        }

        BackHandler(enabled = !uiState.isDebugLogVisible && uiState.isOverlayVisible) {
          viewModel.hideOverlay()
        }

        MubasherPlayerScreen(
          viewModel = viewModel,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }

    try {
      window?.decorView?.post { hideSystemBarsForFullscreenPlayback() }
    } catch (t: Throwable) {
      AppLogger.logError("MainActivity.decorView.post", t)
    }
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus) {
      hideSystemBarsForFullscreenPlayback()
    }
  }

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    try {
      val isCenterKey =
        event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
          event.keyCode == KeyEvent.KEYCODE_ENTER

      if (isCenterKey) {
        if (event.action == KeyEvent.ACTION_DOWN) {
          if (event.repeatCount == 0) {
            dpadCenterLongPressHandled = false
          }
          if ((event.isLongPress || event.repeatCount >= 4) && !dpadCenterLongPressHandled) {
            dpadCenterLongPressHandled = true
            viewModel.toggleDebugLog()
            return true
          }
        } else if (event.action == KeyEvent.ACTION_UP && dpadCenterLongPressHandled) {
          dpadCenterLongPressHandled = false
          return true
        }
      }

      if (event.action == KeyEvent.ACTION_DOWN) {
        val state = viewModel.uiState.value

        if (event.keyCode == KeyEvent.KEYCODE_INFO || event.keyCode == KeyEvent.KEYCODE_MENU) {
          viewModel.toggleDebugLog()
          return true
        }

        if (state.isDebugLogVisible) {
          return super.dispatchKeyEvent(event)
        }

        val overlayVisible = state.isOverlayVisible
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
              viewModel.openInfoCurrentProgram()
              return true
            } else {
              viewModel.resetOverlayAutoHide()
            }
          }
          KeyEvent.KEYCODE_DPAD_RIGHT -> {
            if (!overlayVisible) {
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
    } catch (t: Throwable) {
      AppLogger.logError("MainActivity.dispatchKeyEvent", t)
    }
    return super.dispatchKeyEvent(event)
  }

  private fun hideSystemBarsForFullscreenPlayback() {
    try {
      val decorView = window?.decorView ?: return
      val controller = WindowCompat.getInsetsController(window, decorView)
      controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      controller.hide(WindowInsetsCompat.Type.systemBars())
    } catch (t: Throwable) {
      AppLogger.logError("hideSystemBarsForFullscreenPlayback", t)
    }
  }
}
