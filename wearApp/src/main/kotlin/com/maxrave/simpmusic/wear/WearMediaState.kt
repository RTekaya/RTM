package com.maxrave.simpmusic.wear

/** Watch-side mirror of the phone's now-playing state, decoded from a `PATH_MEDIA_STATE` DataItem. */
data class WearMediaState(
    val title: String = "",
    val artist: String = "",
    val artworkUrl: String = "",
    val isPlaying: Boolean = false,
    val position: Long = 0L,
    val duration: Long = 0L,
    val shuffle: Boolean = false,
    val repeat: String = "off",
    val timestamp: Long = 0L,
) {
    val progress: Float
        get() = if (duration > 0) (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
}
