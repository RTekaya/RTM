package com.zenithai.rtmusic

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.maxrave.logger.Logger
import com.maxrave.media3.di.setServiceActivitySession
import com.maxrave.media3.di.startService
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.di.viewModelModule
import com.zenithai.rtmusic.expect.analytics.AnalyticsTracker
import com.zenithai.rtmusic.viewModel.DeepLink
import com.zenithai.rtmusic.viewModel.SharedViewModel
import org.koin.android.ext.android.inject
import org.koin.core.context.loadKoinModules
import org.koin.core.context.unloadKoinModules

/**
 * 20-android-app.md §2. VMs are activity-scoped (reload on create/destroy), the rest of the
 * Koin graph is process-wide. Deviates from the doc in one place: uses
 * `ActivityResultContracts.RequestPermission` instead of the upstream `EasyPermissions`
 * library for the notification-permission prompt — same runtime behavior, one fewer dependency.
 */
class MainActivity : ComponentActivity() {
    private val sharedViewModel: SharedViewModel by inject()
    private val analytics: AnalyticsTracker by inject()

    private var isBound = false
    private val serviceConnection =
        object : ServiceConnection {
            override fun onServiceConnected(
                name: ComponentName?,
                service: IBinder?,
            ) {
                isBound = true
                setServiceActivitySession(this@MainActivity, MainActivity::class.java, service)
                Logger.d("MainActivity", "onServiceConnected")
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                isBound = false
                Logger.d("MainActivity", "onServiceDisconnected")
            }
        }

    private val notificationPermissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            Logger.d("MainActivity", "notification permission granted=$granted")
            if (granted) {
                analytics.logEvent(AnalyticsEvent.NOTIFICATION_PERMISSION_GRANTED)
            } else {
                analytics.logEvent(AnalyticsEvent.NOTIFICATION_PERMISSION_DENIED)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        unloadKoinModules(viewModelModule)
        loadKoinModules(viewModelModule)

        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        resolveIntent(intent)

        setContent {
            App()
        }
    }

    override fun onStart() {
        super.onStart()
        startService(this, serviceConnection)
    }

    override fun onStop() {
        super.onStop()
        if (isBound) {
            unbindService(serviceConnection)
            isBound = false
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        resolveIntent(intent)
    }

    override fun onDestroy() {
        unloadKoinModules(viewModelModule)
        super.onDestroy()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /**
     * Resolves YouTube/YouTube Music deep links and the `rtmusic://notification` tap target
     * into a [DeepLink] for [SharedViewModel] to navigate from (commonMain side, `App.kt`).
     * Raw video-id links (`watch?v=`/`youtu.be/<id>`) are deferred — see [DeepLink]'s kdoc.
     */
    private fun resolveIntent(intent: Intent) {
        val data = intent.data ?: return
        if (data.toString() == "rtmusic://notification") return

        when (val path = data.pathSegments.firstOrNull()) {
            "playlist" ->
                data.getQueryParameter("list")?.let { playlistId ->
                    val link =
                        when {
                            playlistId.startsWith("OLAK5uy_") -> DeepLink.Album(playlistId)
                            playlistId.startsWith("VL") -> DeepLink.Playlist(playlistId)
                            else -> DeepLink.Playlist("VL$playlistId")
                        }
                    sharedViewModel.setDeepLink(link)
                }

            "channel", "c" ->
                data.lastPathSegment
                    ?.takeIf { it.startsWith("UC") }
                    ?.let { sharedViewModel.setDeepLink(DeepLink.Artist(it)) }

            else -> Logger.d("MainActivity", "resolveIntent: unhandled path $path")
        }
    }
}
