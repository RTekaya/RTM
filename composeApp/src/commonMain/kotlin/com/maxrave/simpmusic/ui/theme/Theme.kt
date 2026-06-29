package com.maxrave.simpmusic.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

// Material 3 Expressive (MaterialExpressiveTheme) + Poppins typography (Typo.kt) + kmpalette
// per-screen dynamic color are deferred to Milestone 9; plain MaterialTheme + the dark
// AppColorScheme is enough to render every Milestone 7 screen correctly today.
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        content = content,
    )
}
