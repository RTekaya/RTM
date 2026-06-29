package com.maxrave.simpmusic.expect.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The login WebView seam (19-platform-abstraction.md §1, "the trickiest seam") — used by the
 * YouTube and Spotify login screens to capture auth cookies. Android actual uses
 * `androidx.webkit`/`android.webkit.CookieManager`. A real Desktop actual (embedded
 * CEF-backed browser) is Milestone 10 work; until then the jvmMain actual is a stub that
 * reports no cookies, matching 19-platform-abstraction.md's "no-op desktop actual" pattern for
 * seams not yet implemented on that platform.
 *
 * @param onCookiesCaptured called with the raw `Cookie` header value for [url]'s domain every
 *   time the page finishes loading - the caller inspects it for the cookie it's waiting for
 *   (e.g. a YouTube session cookie, or Spotify's `sp_dc`).
 */
@Composable
expect fun PlatformWebView(
    url: String,
    onCookiesCaptured: (String) -> Unit,
    modifier: Modifier = Modifier,
)
