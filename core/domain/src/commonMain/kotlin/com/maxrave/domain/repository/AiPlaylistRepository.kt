package com.maxrave.domain.repository

import com.maxrave.domain.utils.LocalResource
import kotlinx.coroutines.flow.Flow

data class AiPlaylistResult(
    val localPlaylistId: Long,
    val playlistName: String,
    val trackCount: Int,
)

interface AiPlaylistRepository {
    /**
     * Builds a new local playlist from the user's own listening history over the last
     * [daysBack] days, mixed with new AI-suggested tracks, via the configured AI provider
     * (see [com.maxrave.domain.manager.DataStoreManager.aiApiKey]/`aiProvider`).
     */
    fun generateWeeklyPlaylist(daysBack: Int = 7): Flow<LocalResource<AiPlaylistResult>>
}
