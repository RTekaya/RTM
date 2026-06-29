package com.maxrave.simpmusic.wear

import android.content.Context
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.maxrave.domain.mediaservice.handler.RepeatState
import com.maxrave.logger.Logger
import com.maxrave.simpmusic.viewModel.SharedViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Phone-side half of the Wear bridge (20-android-app.md §8): pushes now-playing state to the
 * watch via the Wearable **Data API** whenever playback changes. `WearCommandListenerService`
 * is the other half (receives `CMD_*` from the watch).
 *
 * Scoped down from the full spec: [WearConstants.KEY_ARTWORK] carries the artwork *URL* string
 * rather than a decoded `Asset` bitmap — embedding a full Asset bitmap pipeline doesn't pay off
 * until `:wearApp` (Milestone 12) actually exists to decode it on the watch side.
 */
class WearBridgeManager(
    private val context: Context,
    private val sharedViewModel: SharedViewModel,
) {
    private val dataClient by lazy { Wearable.getDataClient(context) }

    fun start(scope: CoroutineScope) {
        scope.launch {
            combine(
                sharedViewModel.nowPlayingState,
                sharedViewModel.controllerState,
                sharedViewModel.timeline,
            ) { nowPlaying, controlState, timeline -> Triple(nowPlaying, controlState, timeline) }
                .collectLatest { (nowPlaying, controlState, timeline) ->
                    pushState(
                        title = nowPlaying.mediaItem.metadata.title.orEmpty(),
                        artist = nowPlaying.mediaItem.metadata.artist.orEmpty(),
                        artworkUrl = nowPlaying.mediaItem.metadata.artworkUri.orEmpty(),
                        isPlaying = controlState.isPlaying,
                        position = timeline.current,
                        duration = timeline.total,
                        shuffle = controlState.isShuffle,
                        repeat =
                            when (controlState.repeatState) {
                                RepeatState.None -> "off"
                                RepeatState.One -> "one"
                                RepeatState.All -> "all"
                            },
                    )
                }
        }
    }

    private fun pushState(
        title: String,
        artist: String,
        artworkUrl: String,
        isPlaying: Boolean,
        position: Long,
        duration: Long,
        shuffle: Boolean,
        repeat: String,
    ) {
        val request =
            PutDataMapRequest.create(WearConstants.PATH_MEDIA_STATE).apply {
                dataMap.putString(WearConstants.KEY_TITLE, title)
                dataMap.putString(WearConstants.KEY_ARTIST, artist)
                dataMap.putString(WearConstants.KEY_ARTWORK, artworkUrl)
                dataMap.putBoolean(WearConstants.KEY_IS_PLAYING, isPlaying)
                dataMap.putLong(WearConstants.KEY_POSITION, position)
                dataMap.putLong(WearConstants.KEY_DURATION, duration)
                dataMap.putBoolean(WearConstants.KEY_SHUFFLE, shuffle)
                dataMap.putString(WearConstants.KEY_REPEAT, repeat)
                dataMap.putLong(WearConstants.KEY_TS, System.currentTimeMillis())
            }.asPutDataRequest()
                .setUrgent()

        dataClient.putDataItem(request).addOnFailureListener { e ->
            Logger.w("WearBridgeManager", "pushState failed: ${e.message}")
        }
    }
}
