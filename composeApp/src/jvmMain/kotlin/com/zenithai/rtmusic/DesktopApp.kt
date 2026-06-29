package com.zenithai.rtmusic

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.maxrave.data.di.loader.loadAllModules
import com.zenithai.rtmusic.di.viewModelModule
import org.koin.core.context.loadKoinModules
import org.koin.core.context.startKoin

/**
 * The real Desktop entry point (21-desktop-app.md). Scoped down from the full spec: no
 * `rtmusic://` URI/deep-link handling, system tray, or separate always-on-top
 * `MiniPlayerWindow` yet (Milestone 13 packaging work covers Conveyor/jpackage distribution;
 * the tray/mini-window are deferred UI polish). What's real: Koin boots the exact same
 * `loadAllModules()` + `viewModelModule` graph as Android, and the shared `App()` composable
 * runs in a real window with VLC-backed audio playback (`:media-jvm`'s `VlcPlayerAdapter`,
 * wired via `loadMediaService()` -> `VlcModule.loadVlcModule()`).
 */
fun runDesktopApp() {
    startKoin {}
    loadAllModules()
    loadKoinModules(viewModelModule)

    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "RTMusic",
            state = rememberWindowState(width = 420.dp, height = 800.dp),
        ) {
            App()
        }
    }
}
