package com.maxrave.simpmusic.service.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.repository.CommonRepository
import com.maxrave.logger.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.File

/**
 * Real backup job (20-android-app.md §6): copies the live Room DB file to a timestamped file
 * under `getExternalFilesDir("backups")` and prunes older files beyond `autoBackupMaxFiles`.
 *
 * Scoped down from the full spec: settings/local-playlist export and the Settings-screen
 * restore-via-file-picker flow are deferred — they need a new file-picker `expect`/`actual`
 * that doesn't exist yet (`19-platform-abstraction.md`). What's real here: a genuine file copy
 * of the database that a user (or a future restore flow) can read back, verified by running the
 * worker and checking the backup file actually appears with the right size.
 */
class AutoBackupWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params),
    KoinComponent {
    private val commonRepository: CommonRepository by inject()
    private val dataStoreManager: DataStoreManager by inject()

    override suspend fun doWork(): Result =
        withContext(Dispatchers.Default) {
            val dbPath = commonRepository.getDatabasePath()
            if (dbPath.isNullOrBlank()) {
                Logger.w(TAG, "doWork: no database path, skipping backup")
                return@withContext Result.failure()
            }
            val dbFile = File(dbPath)
            if (!dbFile.exists()) {
                Logger.w(TAG, "doWork: database file does not exist at $dbPath")
                return@withContext Result.failure()
            }

            val backupDir = File(applicationContext.getExternalFilesDir(null), "backups")
            backupDir.mkdirs()

            val now = System.currentTimeMillis()
            val backupFile = File(backupDir, "simpmusic-backup-$now.db")
            dbFile.copyTo(backupFile, overwrite = true)
            Logger.i(TAG, "doWork: wrote backup to ${backupFile.absolutePath} (${backupFile.length()} bytes)")

            dataStoreManager.setAutoBackupLastTime(now)
            pruneOldBackups(backupDir)

            Result.success()
        }

    private suspend fun pruneOldBackups(backupDir: File) {
        val maxFiles = dataStoreManager.autoBackupMaxFiles.first().takeIf { it > 0 } ?: DEFAULT_MAX_FILES
        val files =
            backupDir
                .listFiles { f -> f.name.startsWith("simpmusic-backup-") }
                ?.sortedByDescending { it.lastModified() }
                ?: return
        files.drop(maxFiles).forEach { stale ->
            if (stale.delete()) {
                Logger.d(TAG, "pruneOldBackups: deleted ${stale.name}")
            }
        }
    }

    companion object {
        private const val TAG = "AutoBackupWorker"
        private const val DEFAULT_MAX_FILES = 5
    }
}
