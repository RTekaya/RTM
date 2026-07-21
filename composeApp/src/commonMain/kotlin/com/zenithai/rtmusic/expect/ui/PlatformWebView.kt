package com.zenithai.rtmusic.expect.ui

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
 * Hardened post-M9 (see CLAUDE.md "Post-roadmap work"): [allowedHosts] restricts navigation to a
 * known-safe host set (blocks phishing-style redirects away from the real login domain), and
 * [onUrlChanged] lets the caller render a real, live host indicator so the user isn't asked to
 * trust an address bar-less embedded browser blindly.
 *
 * @param onCookiesCaptured called with the raw `Cookie` header value for [url]'s domain every
 *   time the page finishes loading - the caller inspects it for the cookie it's waiting for
 *   (e.g. a YouTube session cookie, or Spotify's `sp_dc`).
 * @param allowedHosts if non-empty, navigation is restricted to these hosts (and their
 *   subdomains); any other destination is blocked instead of loaded.
 * @param onUrlChanged called with the currently-loaded URL whenever navigation completes.
 */
@Composable
expect fun PlatformWebView(
    url: String,
    onCookiesCaptured: (String) -> Unit,
    modifier: Modifier = Modifier,
    allowedHosts: Set<String> = emptySet(),
    onUrlChanged: (String) -> Unit = {},
)
