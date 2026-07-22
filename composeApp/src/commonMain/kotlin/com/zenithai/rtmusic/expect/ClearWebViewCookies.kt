package com.zenithai.rtmusic.expect

/**
 * Clears the platform login WebView's cookie jar (Android). Called on log out so a stale Google
 * session doesn't silently persist in [com.zenithai.rtmusic.expect.ui.PlatformWebView] after the
 * app-side session (`DataStoreManager.cookie`/`loggedIn`) has been cleared. No-op on Desktop,
 * which has no WebView cookie jar to begin with (manual cookie paste, see `PlatformWebView.jvm.kt`).
 */
expect fun clearWebViewCookies()
