package com.maxrave.domain.data.model.spotify

sealed class SpotifyImportProgress {
    data object Initializing : SpotifyImportProgress()

    data class FetchingTracks(
        val playlistName: String,
        val fetched: Int,
        val total: Int,
    ) : SpotifyImportProgress()

    data class Matching(
        val playlistName: String,
        val processed: Int,
        val total: Int,
        val matched: Int,
    ) : SpotifyImportProgress()

    data class Completed(
        val localPlaylistId: Long,
        val playlistName: String,
        val total: Int,
        val matched: Int,
    ) : SpotifyImportProgress()

    data class Failed(
        val error: SpotifyImportError,
        val message: String? = null,
    ) : SpotifyImportProgress()
}

enum class SpotifyImportError {
    NOT_LOGGED_IN,
    INVALID_URL,
    PLAYLIST_NOT_FOUND,
    NETWORK,
    RATE_LIMITED,
    NO_TRACKS_MATCHED,
    UNKNOWN,
}
