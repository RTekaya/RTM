package com.maxrave.simpmusic

import android.app.Application
import android.util.Log
import androidx.work.Configuration
import androidx.work.WorkManager
import com.maxrave.common.Config.SERVICE_SCOPE
import com.maxrave.data.di.loader.loadAllModules
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.simpmusic.di.viewModelModule
import com.maxrave.simpmusic.service.backup.AutoBackupScheduler
import com.maxrave.simpmusic.service.notification.scheduleArtistNotifications
import com.maxrave.simpmusic.ui.widget.observeWidgetUpdates
import com.maxrave.simpmusic.viewModel.SharedViewModel
import com.maxrave.simpmusic.wear.WearBridgeManager
import kotlinx.coroutines.CoroutineScope
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.context.loadKoinModules
import org.koin.core.context.startKoin
import org.koin.core.logger.Level
import org.koin.core.qualifier.named

/**
 * 20-android-app.md §1. `configCrashlytics(...)` is deferred to Milestone 13 — `:crashlytics`/
 * `:crashlytics-empty` (the FOSS-vs-Full build-variant selection it needs) don't exist yet.
 */
class SimpMusicApplication :
    Application(),
    KoinComponent {
    private val dataStoreManager: DataStoreManager by inject()
    private val sharedViewModel: SharedViewModel by inject()
    private val serviceScope: CoroutineScope by inject(named(SERVICE_SCOPE))

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidLogger(level = Level.DEBUG)
            androidContext(this@SimpMusicApplication)
        }
        loadAllModules()
        loadKoinModules(viewModelModule)

        WorkManager.initialize(
            this,
            Configuration
                .Builder()
                .setMinimumLoggingLevel(Log.INFO)
                .build(),
        )

        AutoBackupScheduler(this, dataStoreManager).start(serviceScope)
        scheduleArtistNotifications(this)
        observeWidgetUpdates(this, sharedViewModel, serviceScope)
        WearBridgeManager(this, sharedViewModel).start(serviceScope)
    }
}
