package com.maxrave.domain.data.model.spotify

data class SpotifyPlaylistSummary(
    val id: String,
    val name: String,
    val thumbnailUrl: String?,
    val trackCount: Int,
    val owner: String?,
)
