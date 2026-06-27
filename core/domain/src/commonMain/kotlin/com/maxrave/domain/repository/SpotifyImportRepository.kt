package com.maxrave.domain.repository

import com.maxrave.domain.data.model.spotify.SpotifyImportProgress
import com.maxrave.domain.data.model.spotify.SpotifyPlaylistSummary
import com.maxrave.domain.utils.LocalResource
import kotlinx.coroutines.flow.Flow

interface SpotifyImportRepository {
    fun getMyPlaylists(): Flow<LocalResource<List<SpotifyPlaylistSummary>>>

    fun importPlaylist(playlistUrlOrId: String): Flow<SpotifyImportProgress>

    fun importPublicPlaylist(playlistUrlOrId: String): Flow<SpotifyImportProgress>
}
