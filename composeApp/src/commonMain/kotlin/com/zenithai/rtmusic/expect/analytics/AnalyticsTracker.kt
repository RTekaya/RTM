package com.zenithai.rtmusic.expect.analytics

/**
 * Firebase Analytics + Crashlytics seam. Android actual wraps the real Firebase SDKs; the
 * jvmMain actual is a no-op (Firebase isn't wired for Desktop — same "real Android actual, no-op
 * elsewhere" pattern as [com.zenithai.rtmusic.expect.ui.PlatformWebView]'s Desktop stub).
 */
interface AnalyticsTracker {
    fun logEvent(
        name: String,
        params: Map<String, Any?> = emptyMap(),
    )

    fun setUserProperty(
        name: String,
        value: String?,
    )

    fun recordException(throwable: Throwable)

    fun log(message: String)
}

expect fun createAnalyticsTracker(): AnalyticsTracker
