package com.example.standbysolai

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.standbysolai.settings.StandbySettings
import com.example.standbysolai.ui.SettingsScreen
import com.example.standbysolai.ui.StandbyScreen
import com.example.standbysolai.ui.theme.StandbysolaiTheme

class MainActivity : ComponentActivity() {
    private lateinit var settings: StandbySettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Draw behind the camera cutout too, so nothing is letterboxed on that edge.
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        settings = StandbySettings.get(this)
        applySystemBars()

        setContent {
            StandbysolaiTheme {
                var showSettings by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(settings.orientation) {
                    requestedOrientation = settings.orientation.activityValue
                }
                LaunchedEffect(settings.showStatusBar, settings.showNavigationBar) { applySystemBars() }

                if (showSettings) {
                    SettingsScreen(settings, onClose = { showSettings = false })
                } else {
                    StandbyScreen(
                        settings = settings,
                        onNightModeChanged = ::applyNightBrightness,
                        onLongPress = { showSettings = true },
                        onOpenSettings = { showSettings = true },
                    )
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applySystemBars()
    }

    private fun applySystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (settings.showStatusBar) show(WindowInsetsCompat.Type.statusBars())
            else hide(WindowInsetsCompat.Type.statusBars())
            if (settings.showNavigationBar) show(WindowInsetsCompat.Type.navigationBars())
            else hide(WindowInsetsCompat.Type.navigationBars())
        }
    }

    private fun applyNightBrightness(night: Boolean) {
        window.attributes = window.attributes.apply {
            screenBrightness = if (night && settings.nightLowBrightness) 0.01f
            else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
    }
}
