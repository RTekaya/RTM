package com.zenithai.rtmusic.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

// RTMusic brand palette — deep-black base, hot-pink primary, purple tertiary
private val BlackBg         = Color(0xFF0D0D0F)
private val Surface         = Color(0xFF14141A)
private val SurfaceContainer = Color(0xFF1D1D26)
private val SurfaceHigh     = Color(0xFF26262F)

private val Primary         = Color(0xFFE8356D)
private val OnPrimary       = Color(0xFFFFFFFF)
private val PrimaryContainer = Color(0xFF5C0027)
private val OnPrimaryContainer = Color(0xFFFFD9E3)

private val Secondary       = Color(0xFFFF8FA4)
private val OnSecondary     = Color(0xFF4E0021)
private val SecondaryContainer = Color(0xFF7A0031)
private val OnSecondaryContainer = Color(0xFFFFD9E3)

private val Tertiary        = Color(0xFFA07DF2)
private val OnTertiary      = Color(0xFF1B0060)
private val TertiaryContainer = Color(0xFF320083)
private val OnTertiaryContainer = Color(0xFFECDCFF)

private val ErrorColor      = Color(0xFFFF5370)
private val OnError         = Color(0xFF690014)
private val ErrorContainer  = Color(0xFF93001E)
private val OnErrorContainer = Color(0xFFFFDAD9)

private val OnBg            = Color(0xFFE6E1E8)
private val OnSurface       = Color(0xFFE6E1E8)
private val OnSurfaceVariant = Color(0xFFCBC5CE)
private val Outline         = Color(0xFF968F9A)
private val OutlineVariant  = Color(0xFF4B464F)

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
    surface              = Surface,
    onSurface            = OnSurface,
    surfaceVariant       = SurfaceContainer,
    onSurfaceVariant     = OnSurfaceVariant,
    outline              = Outline,
    outlineVariant       = OutlineVariant,
    scrim                = Color(0xFF000000),
    inverseSurface       = OnBg,
    inverseOnSurface     = Color(0xFF322F35),
    inversePrimary       = Color(0xFF9B0043),
    surfaceContainerLowest  = Color(0xFF0A0A0E),
    surfaceContainerLow     = Surface,
    surfaceContainer        = SurfaceContainer,
    surfaceContainerHigh    = SurfaceHigh,
    surfaceContainerHighest = Color(0xFF303039),
)
