package com.maxrave.simpmusic.wear

import android.util.Log
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService

/** Receives now-playing state pushed from the phone's `WearBridgeManager` (22-wear-app.md §2). */
class WearListenerService : WearableListenerService() {
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        dataEvents
            .filter { it.type == DataEvent.TYPE_CHANGED }
            .filter { it.dataItem.uri.path == WearConstants.PATH_MEDIA_STATE }
            .forEach { event ->
                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                val state =
                    WearMediaState(
                        title = dataMap.getString(WearConstants.KEY_TITLE).orEmpty(),
                        artist = dataMap.getString(WearConstants.KEY_ARTIST).orEmpty(),
                        artworkUrl = dataMap.getString(WearConstants.KEY_ARTWORK).orEmpty(),
                        isPlaying = dataMap.getBoolean(WearConstants.KEY_IS_PLAYING),
                        position = dataMap.getLong(WearConstants.KEY_POSITION),
                        duration = dataMap.getLong(WearConstants.KEY_DURATION),
                        shuffle = dataMap.getBoolean(WearConstants.KEY_SHUFFLE),
                        repeat = dataMap.getString(WearConstants.KEY_REPEAT).orEmpty().ifEmpty { "off" },
                        timestamp = dataMap.getLong(WearConstants.KEY_TS),
                    )
                Log.d("WearListenerService", "onDataChanged: $state")
                WearApplication.instance.updateMediaState(state)
            }
    }
}
