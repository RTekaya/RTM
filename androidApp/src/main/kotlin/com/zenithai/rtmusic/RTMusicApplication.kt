package com.zenithai.rtmusic

import android.app.Application
import android.util.Log
import androidx.work.Configuration
import androidx.work.WorkManager
import com.maxrave.common.Config.SERVICE_SCOPE
import com.maxrave.data.di.loader.loadAllModules
import com.maxrave.domain.manager.DataStoreManager
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.di.viewModelModule
import com.zenithai.rtmusic.expect.analytics.AnalyticsTracker
import com.zenithai.rtmusic.service.backup.AutoBackupScheduler
import com.zenithai.rtmusic.service.notification.scheduleArtistNotifications
import com.zenithai.rtmusic.ui.widget.observeWidgetUpdates
import com.zenithai.rtmusic.viewModel.SharedViewModel
import com.zenithai.rtmusic.wear.WearBridgeManager
import kotlinx.coroutines.CoroutineScope
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.context.loadKoinModules
import org.koin.core.context.startKoin
import org.koin.core.logger.Level
import org.koin.core.qualifier.named
import org.simpmusic.crashlytics.configCrashlytics

/**
 * 20-android-app.md §1. `configCrashlytics` resolves to a real `SentryAndroid.init` in Full
 * builds (`:crashlytics`) or a no-op in FOSS builds (`:crashlytics-empty`) — selected by
 * `isFullBuild` in `androidApp/build.gradle.kts`; only one is ever on the classpath.
 */
class RTMusicApplication :
    Application(),
    KoinComponent {
    private val dataStoreManager: DataStoreManager by inject()
    private val sharedViewModel: SharedViewModel by inject()
    private val analyticsTracker: AnalyticsTracker by inject()
    private val serviceScope: CoroutineScope by inject(named(SERVICE_SCOPE))

    override fun onCreate() {
        super.onCreate()
        configCrashlytics(this, com.zenithai.rtmusic.BuildKonfig.sentryDsn)
        startKoin {
            androidLogger(level = Level.DEBUG)
            androidContext(this@RTMusicApplication)
        }
        loadAllModules()
        loadKoinModules(viewModelModule)
        analyticsTracker.logEvent(AnalyticsEvent.KOIN_GRAPH_LOADED)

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
