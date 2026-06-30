package com.zenithai.rtmusic.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

// RTMusic — Spotify-like dark palette with RTMusic pink primary
private val BlackBg          = Color(0xFF121212)  // Spotify's exact dark background
private val Surface          = Color(0xFF1C1C1E)
private val SurfaceContainer = Color(0xFF282828)  // Spotify card surface
private val SurfaceHigh      = Color(0xFF2A2A2A)

private val Primary          = Color(0xFFE8356D)
private val OnPrimary        = Color(0xFFFFFFFF)
private val PrimaryContainer = Color(0xFF5C0027)
private val OnPrimaryContainer = Color(0xFFFFD9E3)

private val Secondary        = Color(0xFFFF8FA4)
private val OnSecondary      = Color(0xFF4E0021)
private val SecondaryContainer = Color(0xFF7A0031)
private val OnSecondaryContainer = Color(0xFFFFD9E3)

private val Tertiary         = Color(0xFFA07DF2)
private val OnTertiary       = Color(0xFF1B0060)
private val TertiaryContainer = Color(0xFF320083)
private val OnTertiaryContainer = Color(0xFFECDCFF)

private val ErrorColor       = Color(0xFFFF5370)
private val OnError          = Color(0xFF690014)
private val ErrorContainer   = Color(0xFF93001E)
private val OnErrorContainer = Color(0xFFFFDAD9)

private val OnBg             = Color(0xFFFFFFFF)
private val OnSurface        = Color(0xFFFFFFFF)
private val OnSurfaceVariant = Color(0xFFB3B3B3)  // Spotify secondary text
private val Outline          = Color(0xFF535353)
private val OutlineVariant   = Color(0xFF3A3A3A)

val AppColorScheme = darkColorScheme(
    primary              = Primary,
    onPrimary            = OnPrimary,
    primaryContainer     = PrimaryContainer,
    onPrimaryContainer   = OnPrimaryContainer,
    secondary            = Secondary,
    onSecondary          = OnSecondary,
    secondaryContainer   = SecondaryContainer,
    onSecondaryContainer = OnSecondaryContainer,
    tertiary             = Tertiary,
    onTertiary           = OnTertiary,
    tertiaryContainer    = TertiaryContainer,
    onTertiaryContainer  = OnTertiaryContainer,
    error                = ErrorColor,
    onError              = OnError,
    errorContainer       = ErrorContainer,
    onErrorContainer     = OnErrorContainer,
    background           = BlackBg,
    onBackground         = OnBg,
    surface              = BlackBg,
    onSurface            = OnSurface,
    surfaceVariant       = SurfaceContainer,
    onSurfaceVariant     = OnSurfaceVariant,
    outline              = Outline,
    outlineVariant       = OutlineVariant,
    scrim                = Color(0xFF000000),
    inverseSurface       = OnBg,
    inverseOnSurface     = Color(0xFF121212),
    inversePrimary       = Color(0xFF9B0043),
    surfaceContainerLowest  = Color(0xFF0A0A0A),
    surfaceContainerLow     = Surface,
    surfaceContainer        = SurfaceContainer,
    surfaceContainerHigh    = SurfaceHigh,
    surfaceContainerHighest = Color(0xFF3D3D3D),
)
