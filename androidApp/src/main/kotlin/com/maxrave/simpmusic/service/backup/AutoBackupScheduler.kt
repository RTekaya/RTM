package com.maxrave.simpmusic.service.backup

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.manager.DataStoreManager.Values.AUTO_BACKUP_FREQUENCY_MONTHLY
import com.maxrave.domain.manager.DataStoreManager.Values.AUTO_BACKUP_FREQUENCY_WEEKLY
import com.maxrave.domain.manager.DataStoreManager.Values.TRUE
import com.maxrave.logger.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import java.util.concurrent.TimeUnit

/**
 * Schedules (or cancels) the periodic [AutoBackupWorker] job from the live `autoBackupEnabled`/
 * `autoBackupFrequency` DataStore settings (20-android-app.md §6). Started once from
 * `SimpMusicApplication.onCreate` and kept alive for the process lifetime via the Koin-provided
 * service [CoroutineScope] — re-scheduling whenever the user changes the setting in Settings,
 * not just at app launch.
 */
class AutoBackupScheduler(
    private val context: Context,
    private val dataStoreManager: DataStoreManager,
) {
    fun start(scope: CoroutineScope) {
        combine(
            dataStoreManager.autoBackupEnabled,
            dataStoreManager.autoBackupFrequency,
        ) { enabled, frequency -> enabled to frequency }
            .distinctUntilChanged()
            .onEach { (enabled, frequency) -> apply(enabled == TRUE, frequency) }
            .launchIn(scope)
    }

    private fun apply(
        enabled: Boolean,
        frequency: String,
    ) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            Logger.i(TAG, "apply: auto-backup disabled, cancelled periodic work")
            return
        }

        val (interval, unit) =
            when (frequency) {
                AUTO_BACKUP_FREQUENCY_WEEKLY -> 7L to TimeUnit.DAYS
                AUTO_BACKUP_FREQUENCY_MONTHLY -> 30L to TimeUnit.DAYS
                else -> 1L to TimeUnit.DAYS
            }

        val request =
            PeriodicWorkRequestBuilder<AutoBackupWorker>(interval, unit)
                .setConstraints(
                    Constraints
                        .Builder()
                        .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                        .build(),
                ).setBackoffCriteria(BackoffPolicy.LINEAR, PeriodicWorkRequest.MIN_PERIODIC_FLEX_MILLIS, TimeUnit.MILLISECONDS)
                .build()

        workManager.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
        Logger.i(TAG, "apply: scheduled auto-backup every $interval ${unit.name}")
    }

    companion object {
        private const val TAG = "AutoBackupScheduler"
        private const val WORK_NAME = "simpmusic-auto-backup"
    }
}
