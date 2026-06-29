package org.simpmusic.crashlytics

import android.content.Context
import io.sentry.Sentry
import io.sentry.android.core.SentryAndroid

/** Full-build implementation: real Sentry. FOSS builds use `:crashlytics-empty`'s no-op instead. */
fun configCrashlytics(
    context: Context,
    dsn: String,
) {
    SentryAndroid.init(context) { options ->
        options.dsn = dsn
    }
}

fun reportCrash(throwable: Throwable) {
    Sentry.captureException(throwable)
}

fun pushPlayerError(error: Throwable) {
    Sentry.captureException(error)
}
