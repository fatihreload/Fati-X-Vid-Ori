package com.fatih.fatixvid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Layar-layar utama aplikasi: dashboard -> pengaturan proyek -> editor. */
private sealed interface AppScreen {
    object Home : AppScreen
    class Setup(val ratio: Ratio) : AppScreen
    class Editor(val settings: ProjectSettings) : AppScreen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FatiXVidTheme {
                var screen by remember { mutableStateOf<AppScreen>(AppScreen.Home) }
                when (val s = screen) {
                    is AppScreen.Home -> DashboardScreen(
                        onNewProject = { screen = AppScreen.Setup(Ratio.R9_16) },
                        // Edit Video cepat: langsung ke editor, rasio mengikuti video pertama
                        onQuickVideo = { screen = AppScreen.Editor(ProjectSettings(ratio = Ratio.ORIGINAL)) },
                        onPreset = { screen = AppScreen.Setup(it) },
                    )

                    is AppScreen.Setup -> ProjectSetupScreen(
                        initialRatio = s.ratio,
                        onBack = { screen = AppScreen.Home },
                        onStart = { screen = AppScreen.Editor(it) },
                    )

                    is AppScreen.Editor -> EditorScreen(
                        settings = s.settings,
                        onClose = { screen = AppScreen.Home },
                    )
                }
            }
        }
    }
}
