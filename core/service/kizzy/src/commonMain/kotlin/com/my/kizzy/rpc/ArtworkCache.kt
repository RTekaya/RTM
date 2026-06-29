package com.my.kizzy.rpc

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// java.util.concurrent.ConcurrentHashMap is JVM-only; a Mutex-guarded map is the KMP-safe
// equivalent for commonMain (see CLAUDE.md "Recurring upstream bugs").
internal object ArtworkCache {
    private val mutex = Mutex()
    private val cache = mutableMapOf<String, String>()

    suspend fun getOrFetch(key: String, fetch: suspend () -> String?): String? {
        mutex.withLock { cache[key] }?.let { return it }
        val fetched = fetch() ?: return null
        mutex.withLock { cache[key] = fetched }
        return fetched
    }
}
