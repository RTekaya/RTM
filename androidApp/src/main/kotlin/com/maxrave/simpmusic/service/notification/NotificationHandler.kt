package com.maxrave.simpmusic.service.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import com.maxrave.domain.data.model.searchResult.albums.AlbumsResult
import com.maxrave.logger.Logger
import com.maxrave.simpmusic.MainActivity
import com.maxrave.simpmusic.R
import java.net.URL

data class NotificationModel(
    val name: String,
    val channelId: String,
    val single: List<AlbumsResult>,
    val album: List<AlbumsResult>,
)

/**
 * Posts the "followed artist released something new" notification (20-android-app.md §7).
 * Adapted from upstream: no shared `:common` Android resources exist in this reconstruction
 * (it's a pure-KMP module with no `res/`), so the small icon is a fresh vector drawable
 * (`R.drawable.ic_notification`) instead of upstream's `com.maxrave.common.R.drawable.mono`,
 * and the large-icon artwork fetch uses a plain blocking `URL`/`BitmapFactory` decode instead
 * of pulling a new Coil dependency into `:androidApp` just for one bitmap.
 */
object NotificationHandler {
    private const val CHANNEL_ID = "followed_artist_releases_channel"
    private const val TAG = "NotificationHandler"

    fun createReminderNotification(
        context: Context,
        noti: NotificationModel,
    ) {
        val action =
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                data = "simpmusic://notification".toUri()
            }
        val pendingIntent =
            PendingIntent.getActivity(
                context,
                0,
                action,
                PendingIntent.FLAG_IMMUTABLE,
            )

        val artworkUrl =
            noti.single
                .firstOrNull()
                ?.thumbnails
                ?.lastOrNull()
                ?.url
                ?: noti.album
                    .firstOrNull()
                    ?.thumbnails
                    ?.lastOrNull()
                    ?.url
        val largeIcon = artworkUrl?.let { fetchBitmap(it) }

        val contentText =
            if (noti.single.isNotEmpty()) {
                context.getString(R.string.new_singles_notification, noti.single.joinToString { it.title })
            } else {
                context.getString(R.string.new_albums_notification, noti.album.joinToString { it.title })
            }

        val builder =
            NotificationCompat
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(noti.name)
                .setContentText(contentText)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        if (largeIcon != null) {
            builder.setLargeIcon(largeIcon)
        }

        if (ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        NotificationManagerCompat.from(context).notify(noti.hashCode(), builder.build())
    }

    /** Required on Android O+. */
    fun createNotificationChannel(context: Context) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (notificationManager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.followed_artist_channel_name),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.followed_artist_channel_description)
                }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun fetchBitmap(url: String): Bitmap? =
        try {
            URL(url).openStream().use { BitmapFactory.decodeStream(it) }
        } catch (e: Exception) {
            Logger.w(TAG, "fetchBitmap: failed to load $url: ${e.message}")
            null
        }
}
