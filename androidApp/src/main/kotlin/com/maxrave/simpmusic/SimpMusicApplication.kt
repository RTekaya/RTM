package com.maxrave.simpmusic

import android.app.Application
import com.maxrave.data.di.loader.loadAllModules
import com.maxrave.simpmusic.di.viewModelModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.loadKoinModules
import org.koin.core.context.startKoin

// Minimal Milestone 7 bootstrap to satisfy the "Android app launches" acceptance criterion.
// WorkManager/backup/crashlytics wiring, full manifest, and the rest of
// 20-android-app.md's SimpMusicApplication responsibilities land in Milestone 11.
class SimpMusicApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@SimpMusicApplication)
        }
        loadAllModules()
        loadKoinModules(viewModelModule)
    }
}
