package org.simpmusic.crashlytics

import android.content.Context

/** FOSS-build no-op: same `org.simpmusic.crashlytics` namespace as `:crashlytics`, no Sentry on the classpath. */
fun configCrashlytics(
    context: Context,
    dsn: String,
) {
}

fun reportCrash(throwable: Throwable) {
}

fun pushPlayerError(error: Throwable) {
}
