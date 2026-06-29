package com.maxrave.simpmusic.service.notification

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.maxrave.domain.data.entities.ArtistEntity
import com.maxrave.domain.data.entities.FollowedArtistSingleAndAlbum
import com.maxrave.domain.data.entities.NotificationEntity
import com.maxrave.domain.data.model.searchResult.albums.AlbumsResult
import com.maxrave.domain.repository.AlbumRepository
import com.maxrave.domain.repository.ArtistRepository
import com.maxrave.domain.extension.now
import com.maxrave.domain.repository.CommonRepository
import com.maxrave.logger.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Polls followed artists for new albums/singles and posts a notification for each diff
 * (20-android-app.md §7). Ported from upstream's `NotifyWork`, adapted to this reconstruction's
 * actual repository signatures — `getAlbumMore` returns `Flow<Pair<String, List<AlbumsResult>>?>`
 * here (vs. upstream's slightly different shape), and `MoreAlbumsViewModel.ALBUM_PARAM`/
 * `SINGLE_PARAM` don't exist as a shared constant in `:composeApp` here, so their literal
 * InnerTube `params` values are inlined directly.
 */
class NotifyWork(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params),
    KoinComponent {
    private val albumRepository: AlbumRepository by inject()
    private val artistRepository: ArtistRepository by inject()
    private val commonRepository: CommonRepository by inject()

    override suspend fun doWork(): Result =
        withContext(Dispatchers.Default) {
            val artistList: List<ArtistEntity> = artistRepository.getFollowedArtists().first()
            val saved: List<FollowedArtistSingleAndAlbum> = albumRepository.getAllFollowedArtistSingleAndAlbums().first().orEmpty()
            Logger.i(TAG, "doWork: checking ${artistList.size} followed artists")

            val notifications = mutableListOf<NotificationModel>()
            artistList.forEach { artist ->
                val (albumItems, singleItems) =
                    combine(
                        albumRepository.getAlbumMore("MPAD${artist.channelId}", ALBUM_PARAM),
                        albumRepository.getAlbumMore("MPAD${artist.channelId}", SINGLE_PARAM),
                    ) { album, single -> (album?.second).orEmpty() to (single?.second).orEmpty() }.first()

                val savedForArtist = saved.find { it.channelId == artist.channelId }

                val newAlbums = diffByBrowseId(albumItems, savedForArtist?.album)
                val newSingles = diffByBrowseId(singleItems, savedForArtist?.single)

                if (newAlbums.isNotEmpty() || newSingles.isNotEmpty()) {
                    notifications +=
                        NotificationModel(
                            name = artist.name,
                            channelId = artist.channelId,
                            single = newSingles,
                            album = newAlbums,
                        )
                }

                albumRepository.insertFollowedArtistSingleAndAlbum(
                    FollowedArtistSingleAndAlbum(
                        channelId = artist.channelId,
                        name = artist.name,
                        single = singleItems.toBackupMap(),
                        album = albumItems.toBackupMap(),
                    ),
                )
            }

            Logger.i(TAG, "doWork: ${notifications.size} artists with new releases")
            if (notifications.isNotEmpty()) {
                NotificationHandler.createNotificationChannel(applicationContext)
            }
            notifications.forEach { noti ->
                NotificationHandler.createReminderNotification(applicationContext, noti)
                commonRepository.insertNotification(
                    NotificationEntity(
                        channelId = noti.channelId,
                        thumbnail = artistList.find { it.channelId == noti.channelId }?.thumbnails,
                        name = noti.name,
                        single = noti.single.toBackupMap(),
                        album = noti.album.toBackupMap(),
                        time = now(),
                    ),
                )
            }
            Result.success()
        }

    private fun diffByBrowseId(
        current: List<AlbumsResult>,
        savedBackup: List<Map<String, String>>?,
    ): List<AlbumsResult> {
        if (savedBackup == null) return emptyList()
        val savedIds = savedBackup.mapNotNull { it["browseId"] }.toSet()
        return current.filter { it.browseId !in savedIds }
    }

    companion object {
        private const val TAG = "NotifyWork"

        // InnerTube `params` for an artist's "Albums"/"Singles" shelf (browseId "MPAD<channelId>").
        private const val ALBUM_PARAM = "ggMIegYIARoCAQI%3D"
        private const val SINGLE_PARAM = "ggMIegYIAhoCAQI%3D"
    }
}

private fun List<AlbumsResult>.toBackupMap(): List<Map<String, String>> =
    map { item ->
        mapOf(
            "browseId" to item.browseId,
            "title" to item.title,
            "thumbnails" to (item.thumbnails.lastOrNull()?.url ?: ""),
        )
    }

private const val NOTIFY_WORK_NAME = "simpmusic-artist-notifications"

/** Schedules the periodic followed-artist release check. Called once from `SimpMusicApplication`. */
fun scheduleArtistNotifications(context: Context) {
    val request =
        PeriodicWorkRequestBuilder<NotifyWork>(12, java.util.concurrent.TimeUnit.HOURS)
            .setConstraints(
                Constraints
                    .Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            ).build()
    WorkManager
        .getInstance(context)
        .enqueueUniquePeriodicWork(NOTIFY_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
}
