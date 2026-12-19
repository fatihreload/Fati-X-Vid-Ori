package com.fatih.fatixvid

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Layar-layar utama aplikasi: dashboard -> pengaturan proyek -> editor. */
private sealed interface AppScreen {
    object Home : AppScreen
    class Setup(val ratio: Ratio) : AppScreen
    class Editor(val session: EditorSession) : AppScreen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appCtx = applicationContext
        setContent {
            FatiXVidTheme {
                val scope = rememberCoroutineScope()
                var screen by remember { mutableStateOf<AppScreen>(AppScreen.Home) }
                var projects by remember { mutableStateOf<List<ProjectStore.Meta>>(emptyList()) }
                var opening by remember { mutableStateOf(false) }

                fun refresh() {
                    scope.launch { projects = withContext(Dispatchers.IO) { ProjectStore.list(appCtx) } }
                }

                // Muat ulang daftar proyek setiap kembali ke dashboard
                LaunchedEffect(screen) {
                    if (screen is AppScreen.Home) refresh()
                }

                fun newSession(name: String, settings: ProjectSettings) = EditorSession(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    createdAt = System.currentTimeMillis(),
                    settings = settings,
                )

                when (val s = screen) {
                    is AppScreen.Home -> DashboardScreen(
                        onNewProject = { screen = AppScreen.Setup(Ratio.R9_16) },
                        // Edit Video cepat: langsung ke editor, rasio mengikuti video pertama
                        onQuickVideo = {
                            screen = AppScreen.Editor(
                                newSession(ProjectStore.defaultName(), ProjectSettings(ratio = Ratio.ORIGINAL))
                            )
                        },
                        onPreset = { screen = AppScreen.Setup(it) },
                        projects = projects,
                        onOpen = { meta ->
                            if (!opening) {
                                opening = true
                                scope.launch {
                                    val loaded = withContext(Dispatchers.IO) { ProjectStore.load(appCtx, meta.id) }
                                    opening = false
                                    if (loaded == null) {
                                        Toast.makeText(appCtx, "Proyek tidak dapat dibuka", Toast.LENGTH_LONG).show()
                                    } else {
                                        val p = loaded.project
                                        screen = AppScreen.Editor(
                                            EditorSession(
                                                id = meta.id,
                                                name = meta.name,
                                                createdAt = meta.createdAt,
                                                settings = ProjectSettings(p.ratio, p.fps, p.resolution, p.bgColor),
                                                project = p,
                                                notice = if (loaded.missing > 0)
                                                    "${loaded.missing} media tidak ditemukan atau aksesnya hilang, jadi dilepas dari proyek."
                                                else null,
                                            )
                                        )
                                    }
                                }
                            }
                        },
                        onRename = { meta, name ->
                            scope.launch {
                                withContext(Dispatchers.IO) { runCatching { ProjectStore.rename(appCtx, meta.id, name) } }
                                refresh()
                            }
                        },
                        onDelete = { meta ->
                            scope.launch {
                                withContext(Dispatchers.IO) { ProjectStore.delete(appCtx, meta.id) }
                                refresh()
                            }
                        },
                    )

                    is AppScreen.Setup -> ProjectSetupScreen(
                        initialRatio = s.ratio,
                        onBack = { screen = AppScreen.Home },
                        onStart = { name, settings -> screen = AppScreen.Editor(newSession(name, settings)) },
                    )

                    is AppScreen.Editor -> EditorScreen(
                        session = s.session,
                        onClose = { screen = AppScreen.Home },
                    )
                }
            }
        }
    }
}
