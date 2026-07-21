package com.zenithai.rtmusic.expect.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

// Real embedded-browser login (CEF-backed) is Milestone 10 work (19-platform-abstraction.md
// §3: "Desktop needs a real embedded browser (CEF); if absent, login can't capture cookies").
@Composable
actual fun PlatformWebView(
    url: String,
    onCookiesCaptured: (String) -> Unit,
    modifier: Modifier,
    allowedHosts: Set<String>,
    onUrlChanged: (String) -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Text(
            text = "Desktop login WebView lands in Milestone 10",
            modifier = Modifier.align(Alignment.Center),
        )
    }
}
