package com.zenithai.rtmusic.expect.analytics

import com.maxrave.logger.Logger

/** Firebase isn't wired for Desktop — logs locally instead so events are still visible. */
private class NoOpAnalyticsTracker : AnalyticsTracker {
    override fun logEvent(
        name: String,
        params: Map<String, Any?>,
    ) {
        Logger.d("Analytics", "event: $name $params")
    }

    override fun setUserProperty(
        name: String,
        value: String?,
    ) {
        Logger.d("Analytics", "userProperty: $name=$value")
    }

    override fun recordException(throwable: Throwable) {
        Logger.e("Analytics", "exception: ${throwable.message}")
    }

    override fun log(message: String) {
        Logger.d("Analytics", message)
    }
}

actual fun createAnalyticsTracker(): AnalyticsTracker = NoOpAnalyticsTracker()
