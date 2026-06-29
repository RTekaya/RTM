package com.maxrave.spotify.model.response.spotify.playlist

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SpotifyImageObject(
    val url: String? = null,
    val height: Int? = null,
    val width: Int? = null,
)

@Serializable
data class SpotifyOwnerObject(
    @SerialName("display_name") val displayName: String? = null,
    val id: String? = null,
)

@Serializable
data class SpotifyTrackArtist(
    val id: String? = null,
    val name: String? = null,
)

@Serializable
data class SpotifyTrackAlbum(
    val id: String? = null,
    val name: String? = null,
    val images: List<SpotifyImageObject>? = null,
)

@Serializable
data class SpotifyTrackObject(
    val id: String? = null,
    val name: String? = null,
    @SerialName("duration_ms") val durationMs: Long? = null,
    val explicit: Boolean? = null,
    val artists: List<SpotifyTrackArtist>? = null,
    val album: SpotifyTrackAlbum? = null,
    @SerialName("is_playable") val isPlayable: Boolean? = null,
    val type: String? = null,
)

@Serializable
data class SpotifyPlaylistItem(
    val track: SpotifyTrackObject? = null,
    @SerialName("is_local") val isLocal: Boolean? = null,
)

@Serializable
data class SpotifyTracksPage(
    val items: List<SpotifyPlaylistItem>? = null,
    val next: String? = null,
    val total: Int? = null,
    val offset: Int? = null,
    val limit: Int? = null,
)

@Serializable
data class SpotifyPlaylistResponse(
    val id: String? = null,
    val name: String? = null,
    val description: String? = null,
    val images: List<SpotifyImageObject>? = null,
    val owner: SpotifyOwnerObject? = null,
    val tracks: SpotifyTracksPage? = null,
)

@Serializable
data class SpotifySimplifiedPlaylist(
    val id: String? = null,
    val name: String? = null,
    val images: List<SpotifyImageObject>? = null,
    // current Web API field
    val items: SpotifyTracksPage? = null,
    // deprecated field, kept as a fallback
    val tracks: SpotifyTracksPage? = null,
    val owner: SpotifyOwnerObject? = null,
)

@Serializable
data class SpotifyUserPlaylistsResponse(
    val items: List<SpotifySimplifiedPlaylist>? = null,
    val next: String? = null,
    val total: Int? = null,
)
