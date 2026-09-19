package com.zenithai.rtmusic.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

// RTMusic — Modern Midnight Onyx palette with Neon Crimson & Electric Cyan accents
private val OnyxBackground     = Color(0xFF090B10)  // Ultra deep midnight onyx background
private val Surface            = Color(0xFF11151F)  // Sleek surface dark
private val SurfaceContainer   = Color(0xFF171D2A)  // Card & container surface
private val SurfaceHigh        = Color(0xFF202738)  // Elevated container surface
private val SurfaceHighest     = Color(0xFF2A344A)  // High contrast surface border

private val Primary            = Color(0xFFFF2A6D)  // Neon Crimson Pink
private val OnPrimary          = Color(0xFFFFFFFF)
private val PrimaryContainer   = Color(0xFF42051B)
private val OnPrimaryContainer = Color(0xFFFFD9E2)

private val Secondary          = Color(0xFF05D5E6)  // Electric Cyan
private val OnSecondary        = Color(0xFF00363C)
private val SecondaryContainer = Color(0xFF004F58)
private val OnSecondaryContainer = Color(0xFF99F5FF)

private val Tertiary           = Color(0xFFA044FF)  // Deep Neon Violet
private val OnTertiary         = Color(0xFF38006E)
private val TertiaryContainer  = Color(0xFF53009B)
private val OnTertiaryContainer = Color(0xFFF1DCFF)

private val ErrorColor         = Color(0xFFFF4D6D)
private val OnError            = Color(0xFF69001A)
private val ErrorContainer     = Color(0xFF930027)
private val OnErrorContainer   = Color(0xFFFFDAD9)

private val OnBg               = Color(0xFFF5F7FA)
private val OnSurface          = Color(0xFFF5F7FA)
private val OnSurfaceVariant   = Color(0xFF9EAABF)  // Muted metallic text
private val Outline            = Color(0xFF3B465E)  // Subtle divider outline
private val OutlineVariant     = Color(0xFF263044)  // Glassmorphism subtle border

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
    background           = OnyxBackground,
    onBackground         = OnBg,
    surface              = OnyxBackground,
    onSurface            = OnSurface,
    surfaceVariant       = SurfaceContainer,
    onSurfaceVariant     = OnSurfaceVariant,
    outline              = Outline,
    outlineVariant       = OutlineVariant,
    scrim                = Color(0xFF000000),
    inverseSurface       = OnBg,
    inverseOnSurface     = OnyxBackground,
    inversePrimary       = Color(0xFFC7004C),
    surfaceContainerLowest  = Color(0xFF05070B),
    surfaceContainerLow     = Surface,
    surfaceContainer        = SurfaceContainer,
    surfaceContainerHigh    = SurfaceHigh,
    surfaceContainerHighest = SurfaceHighest,
)
