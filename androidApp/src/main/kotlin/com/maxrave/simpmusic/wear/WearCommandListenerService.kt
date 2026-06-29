package com.maxrave.simpmusic.wear

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.maxrave.domain.mediaservice.handler.PlayerEvent
import com.maxrave.logger.Logger
import com.maxrave.simpmusic.viewModel.SharedViewModel
import org.koin.android.ext.android.inject
import java.nio.ByteBuffer

/**
 * Receives `CMD_*` messages from the watch and applies them to playback via the same
 * [SharedViewModel] singleton the rest of the app uses (20-android-app.md §8).
 */
class WearCommandListenerService : WearableListenerService() {
    private val sharedViewModel: SharedViewModel by inject()

    override fun onMessageReceived(messageEvent: MessageEvent) {
        Logger.d("WearCommandListenerService", "onMessageReceived: ${messageEvent.path}")
        when (messageEvent.path) {
            WearConstants.CMD_TOGGLE, WearConstants.CMD_PLAY, WearConstants.CMD_PAUSE ->
                sharedViewModel.onUIEvent(PlayerEvent.PlayPause)

            WearConstants.CMD_NEXT -> sharedViewModel.onUIEvent(PlayerEvent.Next)
            WearConstants.CMD_PREV -> sharedViewModel.onUIEvent(PlayerEvent.Previous)

            WearConstants.CMD_SEEK -> {
                val positionMs = messageEvent.data.takeIf { it.size >= 8 }?.let { ByteBuffer.wrap(it).long }
                val duration = sharedViewModel.timeline.value.total
                if (positionMs != null && duration > 0) {
                    val percentage = (positionMs.toFloat() / duration.toFloat()) * 100f
                    sharedViewModel.onUIEvent(PlayerEvent.UpdateProgress(percentage))
                }
            }
        }
    }
}
