package com.zenithai.rtmusic.expect

import androidx.compose.runtime.Composable

/** Intercepts the system back gesture/button on platforms that support it. No-op on Desktop. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
