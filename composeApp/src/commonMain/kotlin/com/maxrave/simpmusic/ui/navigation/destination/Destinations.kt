package com.maxrave.simpmusic.ui.navigation.destination

import kotlinx.serialization.Serializable

// Milestone 9 adds Library/LocalPlaylist/Settings + the login screens. Still deferred to later
// milestones: Notification, RecentlySongs, Credit, Mood, Podcast, MoreAlbums, LibraryDynamicPlaylist,
// Analytics, and Fullscreen (video) - see 17-navigation.md §1.

@Serializable
data object HomeDestination

@Serializable
data object SearchDestination

@Serializable
data object LibraryDestination

@Serializable
data class AlbumDestination(
    val browseId: String,
)

@Serializable
data class ArtistDestination(
    val channelId: String,
)

@Serializable
data class PlaylistDestination(
    val id: String,
)

@Serializable
data class LocalPlaylistDestination(
    val id: Long,
)

@Serializable
data object SettingsDestination

@Serializable
data object LoginDestination

@Serializable
data object SpotifyLoginDestination

@Serializable
data object DiscordLoginDestination

@Serializable
data object SpotifyImportDestination
