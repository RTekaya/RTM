package com.maxrave.data.di.loader

import com.maxrave.data.di.databaseModule
import com.maxrave.data.di.mediaHandlerModule
import com.maxrave.data.di.repositoryModule
import org.koin.core.context.loadKoinModules

fun loadAllModules() {
    loadKoinModules(
        listOf(
            databaseModule,
            repositoryModule,
        ),
    )
    // loadMediaService() must run first: it binds MediaPlayerInterface (and on Android,
    // CacheRepository), which mediaHandlerModule's createdAtStart MediaPlayerHandler needs
    // immediately on construction.
    loadMediaService()
    loadKoinModules(mediaHandlerModule)
}

expect fun loadMediaService()