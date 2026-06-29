package com.maxrave.simpmusic.wear

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.nio.ByteBuffer

/**
 * Sends `CMD_*` messages to the phone (22-wear-app.md §2). Deviates from the doc's
 * `AndroidViewModel` in one place: extends the project's usual multiplatform `ViewModel` and
 * reaches [WearApplication.instance] for context instead — `wearApp` has no DI, and pulling in
 * the Android-only `lifecycle-viewmodel-android` artifact just for the `Application` constructor
 * isn't worth it for one watch-only screen.
 */
class WearMediaViewModel : ViewModel() {
    private val messageClient by lazy { Wearable.getMessageClient(WearApplication.instance) }
    private val nodeClient by lazy { Wearable.getNodeClient(WearApplication.instance) }

    val mediaState: StateFlow<WearMediaState> = WearApplication.instance.mediaState

    fun togglePlayPause() = sendCommand(WearConstants.CMD_TOGGLE)

    fun next() = sendCommand(WearConstants.CMD_NEXT)

    fun previous() = sendCommand(WearConstants.CMD_PREV)

    fun seekTo(positionMs: Long) =
        sendCommand(WearConstants.CMD_SEEK, ByteBuffer.allocate(8).putLong(positionMs).array())

    private fun sendCommand(
        path: String,
        data: ByteArray = ByteArray(0),
    ) {
        viewModelScope.launch {
            try {
                val nodes = nodeClient.connectedNodes.await()
                if (nodes.isEmpty()) {
                    Log.w("WearMediaViewModel", "sendCommand($path): no connected nodes")
                    return@launch
                }
                nodes.forEach { node ->
                    messageClient.sendMessage(node.id, path, data).await()
                }
            } catch (e: Exception) {
                Log.w("WearMediaViewModel", "sendCommand($path) failed: ${e.message}")
            }
        }
    }
}
