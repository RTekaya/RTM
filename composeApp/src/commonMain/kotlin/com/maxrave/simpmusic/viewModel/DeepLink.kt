package com.maxrave.simpmusic.viewModel

/**
 * Parsed deep-link target, resolved from a platform `Intent`/URL by the platform entry point
 * (`MainActivity` on Android) and handed to [SharedViewModel] so navigation stays in commonMain
 * (20-android-app.md §2/§3). Video-id links (youtube.com/watch, youtu.be) are deferred — they
 * need a "resolve track by videoId" lookup that isn't exposed on SharedViewModel yet.
 */
sealed class DeepLink {
    data class Album(
        val browseId: String,
    ) : DeepLink()

    data class Artist(
        val channelId: String,
    ) : DeepLink()

    data class Playlist(
        val playlistId: String,
    ) : DeepLink()
}
