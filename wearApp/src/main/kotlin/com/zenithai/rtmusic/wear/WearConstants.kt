package com.zenithai.rtmusic.wear

/**
 * Shared phone↔watch message protocol (22-wear-app.md §1). Must stay byte-identical with the
 * phone copy at `androidApp/.../wear/WearConstants.kt` (20-android-app.md §8) — the Wearable
 * Data/Message API matches on these literal path strings, so a typo on either side silently
 * no-ops the bridge instead of failing loudly.
 */
object WearConstants {
    const val PATH_MEDIA_STATE = "/rtmusic/media/state"

    const val CMD_TOGGLE = "/rtmusic/cmd/toggle"
    const val CMD_PLAY = "/rtmusic/cmd/play"
    const val CMD_PAUSE = "/rtmusic/cmd/pause"
    const val CMD_NEXT = "/rtmusic/cmd/next"
    const val CMD_PREV = "/rtmusic/cmd/prev"
    const val CMD_SEEK = "/rtmusic/cmd/seek"

    const val KEY_TITLE = "title"
    const val KEY_ARTIST = "artist"
    const val KEY_ARTWORK = "artwork"
    const val KEY_IS_PLAYING = "isPlaying"
    const val KEY_POSITION = "position"
    const val KEY_DURATION = "duration"
    const val KEY_SHUFFLE = "shuffle"
    const val KEY_REPEAT = "repeat"
    const val KEY_TS = "ts"
}
