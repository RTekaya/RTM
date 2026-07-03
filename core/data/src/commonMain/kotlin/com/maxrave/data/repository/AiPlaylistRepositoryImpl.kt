package com.maxrave.data.repository

import com.maxrave.data.db.datasource.LocalDataSource
import com.maxrave.data.parser.search.parseSearchSong
import com.maxrave.domain.data.entities.LocalPlaylistEntity
import com.maxrave.domain.data.entities.PairSongLocalPlaylist
import com.maxrave.domain.data.entities.SongEntity
import com.maxrave.domain.extension.now
import com.maxrave.domain.repository.AiPlaylistRepository
import com.maxrave.domain.repository.AiPlaylistResult
import com.maxrave.domain.repository.AnalyticsRepository
import com.maxrave.domain.repository.SongRepository
import com.maxrave.domain.utils.LocalResource
import com.maxrave.domain.utils.toSongEntity
import com.maxrave.domain.utils.toTrack
import com.maxrave.kotlinytmusicscraper.YouTube
import com.maxrave.logger.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.simpmusic.aiservice.AiClient

private const val TAG = "AiPlaylistRepository"

internal class AiPlaylistRepositoryImpl(
    private val analyticsRepository: AnalyticsRepository,
    private val songRepository: SongRepository,
    private val youTube: YouTube,
    private val localDataSource: LocalDataSource,
    private val aiClient: AiClient,
) : AiPlaylistRepository {
    override fun generateWeeklyPlaylist(daysBack: Int): Flow<LocalResource<AiPlaylistResult>> =
        flow {
            emit(LocalResource.Loading())

            val topTracks = analyticsRepository.queryTopPlayedSongsLastXDays(daysBack).first()
            if (topTracks.isEmpty()) {
                emit(LocalResource.Error("No listening history in the last $daysBack days"))
                return@flow
            }

            val historySongs = songRepository.getSongsByListVideoId(topTracks.map { it.videoId }).first()
            if (historySongs.isEmpty()) {
                emit(LocalResource.Error("Could not resolve listening history songs"))
                return@flow
            }
            val songByKey = historySongs.associateBy { normalizeKey(it.title, it.artistName?.joinToString(", ") ?: "") }
            val historyPairs = historySongs.map { it.title to (it.artistName?.joinToString(", ") ?: "") }

            val suggestion =
                aiClient
                    .generateListeningPlaylist(historyPairs)
                    .getOrElse { error ->
                        emit(LocalResource.Error(error.message ?: "AI request failed"))
                        return@flow
                    }

            val resolved = mutableListOf<SongEntity>()
            suggestion.tracks.forEach { track ->
                val song =
                    if (track.fromHistory) {
                        songByKey[normalizeKey(track.title, track.artist)]
                    } else {
                        matchOnYouTube(track.title, track.artist)
                    }
                if (song != null && resolved.none { it.videoId == song.videoId }) {
                    resolved.add(song)
                }
            }
            if (resolved.isEmpty()) {
                emit(LocalResource.Error("Could not resolve any AI-suggested tracks"))
                return@flow
            }

            val localPlaylistId =
                localDataSource.insertLocalPlaylist(
                    LocalPlaylistEntity(
                        title = suggestion.playlistName,
                        thumbnail = resolved.firstOrNull()?.thumbnails,
                        tracks = resolved.map { it.videoId },
                    ),
                )
            resolved.forEachIndexed { index, song ->
                if (localDataSource.getSong(song.videoId) == null) {
                    localDataSource.insertSong(song)
                }
                localDataSource.insertPairSongLocalPlaylist(
                    PairSongLocalPlaylist(
                        playlistId = localPlaylistId,
                        songId = song.videoId,
                        position = index,
                        inPlaylist = now(),
                    ),
                )
            }

            emit(
                LocalResource.Success(
                    AiPlaylistResult(
                        localPlaylistId = localPlaylistId,
                        playlistName = suggestion.playlistName,
                        trackCount = resolved.size,
                    ),
                ),
            )
        }.flowOn(Dispatchers.Default)

    private suspend fun matchOnYouTube(
        title: String,
        artist: String,
    ): SongEntity? {
        val query = "$title $artist".trim()
        if (query.isEmpty()) return null
        val songs =
            youTube
                .search(query, YouTube.SearchFilter.FILTER_SONG)
                .mapCatching { parseSearchSong(it) }
                .onFailure { Logger.e(TAG, "matchOnYouTube: ${it.message}") }
                .getOrNull()
                ?: return null
        return songs.firstOrNull()?.toTrack()?.toSongEntity()
    }
}

private fun normalizeKey(
    title: String,
    artist: String,
) = "${title.trim().lowercase()}|${artist.trim().lowercase()}"
