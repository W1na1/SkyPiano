package com.skypiano.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.skypiano.data.CoordsStore
import com.skypiano.data.SongRepository

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 顶部是蓝色渐变头部，状态栏图标固定用浅色
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            SkyPianoTheme {
                AppRoot()
            }
        }
    }
}

private enum class Screen { Home, Online, Import, Calibrate }

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val repo = remember { SongRepository(context.applicationContext) }
    val coordStore = remember { CoordsStore(context.applicationContext) }
    var screen by remember { mutableStateOf(Screen.Home) }

    when (screen) {
        Screen.Home -> HomeScreen(
            repo = repo,
            coordStore = coordStore,
            onOnline = { screen = Screen.Online },
            onImport = { screen = Screen.Import },
            onCalibrate = { screen = Screen.Calibrate }
        )
        Screen.Online -> OnlineScreen(
            repo = repo,
            onBack = { screen = Screen.Home }
        )
        Screen.Import -> ImportScreen(
            repo = repo,
            onBack = { screen = Screen.Home }
        )
        Screen.Calibrate -> CalibrateScreen(
            coordStore = coordStore,
            onBack = { screen = Screen.Home }
        )
    }

    BackHandler(enabled = screen != Screen.Home) {
        screen = Screen.Home
    }
}
