package com.maxrave.simpmusic.ui.navigation.destination

import kotlinx.serialization.Serializable

// Milestone 7 scope: the three bottom-bar destinations + the detail screens needed for
// search -> play -> now-playing. The remaining destinations in 17-navigation.md §1
// (Notification, RecentlySongs, Settings, Credit, Mood, LocalPlaylist, Podcast, MoreAlbums,
// the login screens, Fullscreen) land with the milestones that build those features.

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
