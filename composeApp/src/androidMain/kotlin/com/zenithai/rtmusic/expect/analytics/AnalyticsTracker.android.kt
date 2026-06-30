package com.zenithai.rtmusic.expect.analytics

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import org.koin.mp.KoinPlatform.getKoin

private class FirebaseAnalyticsTracker(
    context: Context,
) : AnalyticsTracker {
    private val analytics = FirebaseAnalytics.getInstance(context)
    private val crashlytics = FirebaseCrashlytics.getInstance()

    override fun logEvent(
        name: String,
        params: Map<String, Any?>,
    ) {
        val bundle = Bundle()
        params.forEach { (key, value) ->
            when (value) {
                null -> Unit
                is String -> bundle.putString(key, value)
                is Int -> bundle.putInt(key, value)
                is Long -> bundle.putLong(key, value)
                is Double -> bundle.putDouble(key, value)
                is Float -> bundle.putDouble(key, value.toDouble())
                is Boolean -> bundle.putString(key, value.toString())
                else -> bundle.putString(key, value.toString())
            }
        }
        analytics.logEvent(name, bundle)
        crashlytics.log("event: $name $params")
    }

    override fun setUserProperty(
        name: String,
        value: String?,
    ) {
        analytics.setUserProperty(name, value)
    }

    override fun recordException(throwable: Throwable) {
        crashlytics.recordException(throwable)
    }

    override fun log(message: String) {
        crashlytics.log(message)
    }
}

actual fun createAnalyticsTracker(): AnalyticsTracker = FirebaseAnalyticsTracker(getKoin().get())
