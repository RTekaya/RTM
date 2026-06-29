package com.maxrave.data.di

import org.koin.dsl.module

// Empty until :media3 (Milestone 6) / :media-jvm (Milestone 10) exist - the real binding is
// single<MediaPlayerHandler>(createdAtStart = true) { createMediaServiceHandler(...) }, which
// would otherwise crash Koin startup (createdAtStart eagerly instantiates it) with nothing real
// to construct yet.
val mediaHandlerModule = module {}
