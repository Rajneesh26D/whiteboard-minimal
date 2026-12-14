package com.whiteboard.minimal

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import com.whiteboard.minimal.data.CanvasTheme
import com.whiteboard.minimal.ui.WhiteboardScreen
import com.whiteboard.minimal.ui.theme.WhiteboardTheme
import com.whiteboard.minimal.viewmodel.WhiteboardViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: WhiteboardViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep the display awake while the board is on screen; the flag is
        // scoped to the window, so the screen can sleep again in the background.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            val state by viewModel.uiState.collectAsState()
            WhiteboardTheme(theme = state.theme) {
                WhiteboardScreen(viewModel)
            }
            SideEffect {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                val lightIcons = state.theme == CanvasTheme.WHITE
                controller.isAppearanceLightStatusBars = lightIcons
                controller.isAppearanceLightNavigationBars = lightIcons
            }
        }
    }

    override fun onPause() {
        // Persist immediately as soon as the app leaves the foreground.
        viewModel.saveNow()
        super.onPause()
    }
}
