package com.maxrave.simpmusic.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

// Dark-first palette. Per-screen dynamic color (kmpalette artwork extraction) layers on top
// of this base scheme and is deferred to Milestone 9 along with the rest of the visual polish.
val AppColorScheme =
    darkColorScheme(
        primary = Color(0xFFFF5252),
        onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFFFF8A80),
        background = Color(0xFF121212),
        onBackground = Color(0xFFEDEDED),
        surface = Color(0xFF1C1C1C),
        onSurface = Color(0xFFEDEDED),
        surfaceVariant = Color(0xFF2A2A2A),
        onSurfaceVariant = Color(0xFFC7C7C7),
        error = Color(0xFFCF6679),
    )
