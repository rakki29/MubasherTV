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
import com.example.model.DpadUpDownAction
import com.example.model.OkButtonAction
import com.example.ui.MubasherPlayerScreen
import com.example.ui.MubasherViewModel
import com.example.ui.OsdDialog
import com.example.ui.OsdFocusTarget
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

        // 1. Back dismisses Exit Confirmation Dialog if currently open
        BackHandler(enabled = uiState.isExitConfirmVisible) {
          viewModel.dismissExitConfirmation()
        }

        // 2. Back closes Debug Console
        BackHandler(enabled = !uiState.isExitConfirmVisible && uiState.isDebugLogVisible) {
          viewModel.hideDebugLog()
        }

        // 3. Back closes Audio / Subtitles / Quality / Info dialogs
        BackHandler(
          enabled =
            !uiState.isExitConfirmVisible &&
              !uiState.isDebugLogVisible &&
              uiState.activeDialog != OsdDialog.NONE
        ) {
          viewModel.closeDialog()
        }

        // 4. Back closes Settings Screen
        BackHandler(
          enabled =
            !uiState.isExitConfirmVisible &&
              !uiState.isDebugLogVisible &&
              uiState.activeDialog == OsdDialog.NONE &&
              uiState.isSettingsVisible
        ) {
          viewModel.closeSettingsScreen()
        }

        // 5. Back closes EPG Screen
        BackHandler(
          enabled =
            !uiState.isExitConfirmVisible &&
              !uiState.isDebugLogVisible &&
              uiState.activeDialog == OsdDialog.NONE &&
              !uiState.isSettingsVisible &&
              uiState.isEpgScreenVisible
        ) {
          viewModel.closeEpgScreen()
        }

        // 6. Back closes Secondary Playlist/Category Drawer back to Channel List
        BackHandler(
          enabled =
            !uiState.isExitConfirmVisible &&
              !uiState.isDebugLogVisible &&
              uiState.activeDialog == OsdDialog.NONE &&
              !uiState.isSettingsVisible &&
              !uiState.isEpgScreenVisible &&
              uiState.isPlaylistDrawerVisible
        ) {
          viewModel.focusChannelSidebarFromDrawer()
        }

        // 7. Back closes Channel Sidebar
        BackHandler(
          enabled =
            !uiState.isExitConfirmVisible &&
              !uiState.isDebugLogVisible &&
              uiState.activeDialog == OsdDialog.NONE &&
              !uiState.isSettingsVisible &&
              !uiState.isEpgScreenVisible &&
              !uiState.isPlaylistDrawerVisible &&
              uiState.isSidebarVisible
        ) {
          viewModel.hideSidebarAndDrawer()
        }

        // 8. Back hides Bottom InfoBar
        BackHandler(
          enabled =
            !uiState.isExitConfirmVisible &&
              !uiState.isDebugLogVisible &&
              uiState.activeDialog == OsdDialog.NONE &&
              !uiState.isSettingsVisible &&
              !uiState.isEpgScreenVisible &&
              !uiState.isSidebarVisible &&
              uiState.isBottomBarVisible
        ) {
          viewModel.hideBottomBar()
        }

        // 9. When screen is completely empty, Back prompts for Exit confirmation
        BackHandler(
          enabled =
            !uiState.isExitConfirmVisible &&
              !uiState.isDebugLogVisible &&
              uiState.activeDialog == OsdDialog.NONE &&
              !uiState.isSettingsVisible &&
              !uiState.isEpgScreenVisible &&
              !uiState.isSidebarVisible &&
              !uiState.isBottomBarVisible
        ) {
          viewModel.showExitConfirmation()
        }

        MubasherPlayerScreen(
          viewModel = viewModel,
          onExitApp = { finish() },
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

        // Let modal overlays, dialogs, EPG, Settings, Exit Confirmation, and Debug Console handle D-Pad/Back natively
        if (state.isExitConfirmVisible ||
          state.isDebugLogVisible ||
          state.activeDialog != OsdDialog.NONE ||
          state.isSettingsVisible ||
          state.isEpgScreenVisible
        ) {
          return super.dispatchKeyEvent(event)
        }

        val isBottomActionsFocused =
          state.isBottomBarVisible && state.focusRequestTarget == OsdFocusTarget.BOTTOM_BAR_PLAY_PAUSE

        // While Sidebar or Playlist Drawer is open, Compose focus system handles D-Pad smoothly
        if (state.isSidebarVisible) {
          viewModel.resetOsdTimers()
          return super.dispatchKeyEvent(event)
        }

        // While Bottom InfoBar quick actions are actively focused, DPAD_UP dismisses focus
        // while Left/Right/OK navigate and click the quick action buttons.
        if (isBottomActionsFocused) {
          viewModel.resetOsdTimers()
          if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            viewModel.hideBottomBar()
            return true
          }
          return super.dispatchKeyEvent(event)
        }

        // Screen is completely empty ONLY when no overlay (including BottomInfoBar) is on screen
        val isScreenCompletelyEmpty =
          !state.isBottomBarVisible &&
            !state.isSidebarVisible &&
            !state.isPlaylistDrawerVisible &&
            !state.isEpgScreenVisible &&
            !state.isSettingsVisible &&
            !state.isDebugLogVisible &&
            !state.isExitConfirmVisible &&
            state.activeDialog == OsdDialog.NONE

        val remotePrefs = state.remotePreferences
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
            viewModel.togglePlayPause()
            return true
          }
          KeyEvent.KEYCODE_DPAD_LEFT -> {
            viewModel.openChannelSidebar()
            return true
          }
          KeyEvent.KEYCODE_DPAD_RIGHT -> {
            // Strictly open EPG ONLY when the screen is completely empty!
            if (isScreenCompletelyEmpty) {
              viewModel.openEpgScreen()
            } else if (state.isBottomBarVisible) {
              viewModel.openBottomBar(focusActions = true)
            }
            return true
          }
          KeyEvent.KEYCODE_DPAD_CENTER,
          KeyEvent.KEYCODE_ENTER -> {
            when (remotePrefs.okAction) {
              OkButtonAction.SHOW_INFO_BAR -> viewModel.openBottomBar(focusActions = true)
              OkButtonAction.OPEN_CHANNEL_LIST -> viewModel.openChannelSidebar()
            }
            return true
          }
          KeyEvent.KEYCODE_DPAD_UP -> {
            when (remotePrefs.upDownAction) {
              DpadUpDownAction.PREV_NEXT -> viewModel.previousChannel()
              DpadUpDownAction.NEXT_PREV -> viewModel.nextChannel()
              DpadUpDownAction.OPEN_CHANNEL_LIST -> viewModel.openChannelSidebar()
            }
            return true
          }
          KeyEvent.KEYCODE_DPAD_DOWN -> {
            when (remotePrefs.upDownAction) {
              DpadUpDownAction.PREV_NEXT -> viewModel.nextChannel()
              DpadUpDownAction.NEXT_PREV -> viewModel.previousChannel()
              DpadUpDownAction.OPEN_CHANNEL_LIST -> viewModel.openChannelSidebar()
            }
            return true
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
