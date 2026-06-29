package com.maxrave.data.extension

/** "%02d:%02d".format(minutes, seconds) is JVM-only; this is the KMP-safe equivalent. */
fun formatDuration(minutes: Int, seconds: Int): String =
    minutes.toString().padStart(2, '0') + ":" + seconds.toString().padStart(2, '0')

suspend fun <T> getFullDataFromDB(
    func: suspend (limit: Int, offset: Int) -> List<T>,
): List<T> {
    val a = mutableListOf<T>()
    var shouldContinue = true to 0
    while (shouldContinue.first) {
        val fetched = func(
            100,
            shouldContinue.second,
        )
        a.addAll(
            fetched,
        )
        shouldContinue = if (fetched.size < 100) {
            false to 0
        } else {
            true to shouldContinue.second + 100
        }
    }
    return a
}