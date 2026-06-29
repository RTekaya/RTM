package com.maxrave.data.repository

import com.maxrave.data.db.datasource.LocalDataSource
import com.maxrave.data.parser.search.parseSearchSong
import com.maxrave.domain.data.entities.LocalPlaylistEntity
import com.maxrave.domain.data.entities.PairSongLocalPlaylist
import com.maxrave.domain.data.model.spotify.SpotifyImportError
import com.maxrave.domain.data.model.spotify.SpotifyImportProgress
import com.maxrave.domain.data.model.spotify.SpotifyPlaylistSummary
import com.maxrave.domain.extension.now
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.repository.SpotifyImportRepository
import com.maxrave.domain.utils.LocalResource
import com.maxrave.domain.utils.toSongEntity
import com.maxrave.domain.utils.toTrack
import com.maxrave.kotlinytmusicscraper.YouTube
import com.maxrave.logger.Logger
import com.maxrave.spotify.Spotify
import com.maxrave.spotify.SpotifyApiException
import com.maxrave.spotify.model.response.spotify.playlist.SpotifyEmbedResponse
import com.maxrave.spotify.model.response.spotify.playlist.SpotifyPlaylistItem
import com.maxrave.spotify.model.response.spotify.playlist.SpotifySimplifiedPlaylist
import com.maxrave.spotify.model.response.spotify.playlist.SpotifyTrackObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

private const val TAG = "SpotifyImportRepository"

private const val MAX_TRACKS_TO_IMPORT = 1000
private const val SPOTIFY_PAGE_SIZE = 100
private const val SPOTIFY_PLAYLISTS_PAGE_SIZE = 50
private const val MAX_PLAYLISTS = 200
private const val DURATION_TOLERANCE_SECONDS = 5
private const val TOKEN_EXPIRY_SKEW_MS = 60_000L

private data class MatchedTrack(
    val videoId: String,
    val songEntity: com.maxrave.domain.data.entities.SongEntity,
)

@OptIn(ExperimentalTime::class)
internal class SpotifyImportRepositoryImpl(
    private val spotify: Spotify,
    private val dataStoreManager: DataStoreManager,
    private val youTube: YouTube,
    private val localDataSource: LocalDataSource,
) : SpotifyImportRepository {
    private data class Tokens(
        val personal: String,
        val client: String,
    )

    private suspend fun resolvePersonalToken(): String? {
        val expiry = dataStoreManager.spotifyPersonalTokenExpires.first()
        val cached = dataStoreManager.spotifyPersonalToken.first()
        if (cached.isNotEmpty() && expiry > Clock.System.now().toEpochMilliseconds() + TOKEN_EXPIRY_SKEW_MS) {
            return cached
        }
        val spdc = dataStoreManager.spdc.first()
        if (spdc.isEmpty()) return null
        return spotify
            .getPersonalTokenWithTotp(spdc)
            .onSuccess {
                dataStoreManager.setSpotifyPersonalToken(it.accessToken)
                dataStoreManager.setSpotifyPersonalTokenExpires(it.accessTokenExpirationTimestampMs)
            }.getOrNull()
            ?.accessToken
    }

    private suspend fun resolveClientToken(): String? {
        val expiry = dataStoreManager.spotifyClientTokenExpires.first()
        val cached = dataStoreManager.spotifyClientToken.first()
        if (cached.isNotEmpty() && expiry > Clock.System.now().toEpochMilliseconds() + TOKEN_EXPIRY_SKEW_MS) {
            return cached
        }
        return spotify
            .getClientToken()
            .onSuccess {
                dataStoreManager.setSpotifyClientToken(it.grantedToken.token)
                dataStoreManager.setSpotifyClientTokenExpires(
                    Clock.System.now().toEpochMilliseconds() + it.grantedToken.expiresAfterSeconds * 1000L,
                )
            }.getOrNull()
            ?.grantedToken
            ?.token
    }

    private suspend fun resolveTokens(): Tokens? {
        val personal = resolvePersonalToken() ?: return null
        val client = resolveClientToken() ?: return null
        return Tokens(personal, client)
    }

    private fun fetchErrorMessage(throwable: Throwable): String =
        when (throwable) {
            is SpotifyApiException ->
                if (throwable.statusCode == 401 || throwable.statusCode == 403) {
                    SpotifyImportError.NOT_LOGGED_IN.name
                } else {
                    throwable.message ?: SpotifyImportError.UNKNOWN.name
                }
            else -> SpotifyImportError.NETWORK.name
        }

    override fun getMyPlaylists(): Flow<LocalResource<List<SpotifyPlaylistSummary>>> =
        flow {
            emit(LocalResource.Loading<List<SpotifyPlaylistSummary>>())
            val tokens = resolveTokens()
            if (tokens == null) {
                emit(LocalResource.Error<List<SpotifyPlaylistSummary>>(SpotifyImportError.NOT_LOGGED_IN.name))
                return@flow
            }
            val summaries = mutableListOf<SpotifyPlaylistSummary>()
            var offset = 0
            while (offset < MAX_PLAYLISTS) {
                val page =
                    spotify
                        .getMyPlaylists(tokens.personal, tokens.client, offset, SPOTIFY_PLAYLISTS_PAGE_SIZE)
                        .onFailure {
                            emit(LocalResource.Error<List<SpotifyPlaylistSummary>>(fetchErrorMessage(it)))
                        }.getOrNull() ?: return@flow
                val items = page.items.orEmpty()
                if (items.isEmpty()) break
                summaries += items.mapNotNull { it.toSummaryOrNull() }
                offset += items.size
                if (page.next == null) break
            }
            emit(LocalResource.Success(summaries.toList()))
        }.flowOn(Dispatchers.Default)

    private fun SpotifySimplifiedPlaylist.toSummaryOrNull(): SpotifyPlaylistSummary? {
        val playlistId = id ?: return null
        return SpotifyPlaylistSummary(
            id = playlistId,
            name = name ?: "",
            thumbnailUrl = images?.firstOrNull()?.url,
            trackCount = items?.total ?: tracks?.total ?: 0,
            owner = owner?.displayName,
        )
    }

    override fun importPlaylist(playlistUrlOrId: String): Flow<SpotifyImportProgress> =
        flow {
            emit(SpotifyImportProgress.Initializing)
            val id = parsePlaylistId(playlistUrlOrId)
            if (id == null) {
                emit(SpotifyImportProgress.Failed(SpotifyImportError.INVALID_URL))
                return@flow
            }
            val tokens = resolveTokens()
            if (tokens == null) {
                emit(SpotifyImportProgress.Failed(SpotifyImportError.NOT_LOGGED_IN))
                return@flow
            }
            val playlist =
                spotify
                    .getPlaylist(id, tokens.personal, tokens.client)
                    .onFailure { emit(SpotifyImportProgress.Failed(SpotifyImportError.NETWORK, it.message)) }
                    .getOrNull() ?: return@flow
            if (playlist.id == null) {
                emit(SpotifyImportProgress.Failed(SpotifyImportError.PLAYLIST_NOT_FOUND))
                return@flow
            }
            val playlistName = playlist.name ?: "Imported Playlist"
            val thumbnail = playlist.images?.firstOrNull()?.url

            val spotifyTracks = mutableListOf<SpotifyTrackObject>()
            val firstPage = playlist.tracks
            val totalCount = firstPage?.total ?: 0
            firstPage?.items?.forEach { item -> item.toPlayableOrNull()?.let { spotifyTracks += it } }
            emit(SpotifyImportProgress.FetchingTracks(playlistName, spotifyTracks.size, totalCount))

            var next = firstPage?.next
            var offset = firstPage?.items?.size ?: 0
            while (next != null && spotifyTracks.size < MAX_TRACKS_TO_IMPORT) {
                val page =
                    spotify
                        .getPlaylistTracks(id, tokens.personal, tokens.client, offset, SPOTIFY_PAGE_SIZE)
                        .onFailure { emit(SpotifyImportProgress.Failed(SpotifyImportError.NETWORK, it.message)) }
                        .getOrNull() ?: return@flow
                page.items?.forEach { item -> item.toPlayableOrNull()?.let { spotifyTracks += it } }
                offset += page.items?.size ?: 0
                next = page.next
                emit(SpotifyImportProgress.FetchingTracks(playlistName, spotifyTracks.size, totalCount))
            }

            val truncated = spotifyTracks.take(MAX_TRACKS_TO_IMPORT)
            val seenVideoIds = mutableSetOf<String>()
            val matched = mutableListOf<MatchedTrack>()
            truncated.forEachIndexed { index, track ->
                val artist = track.artists?.firstOrNull()?.name ?: ""
                val durationSeconds = track.durationMs?.let { (it / 1000).toInt() } ?: 0
                matchOnYouTube(track.name ?: "", artist, durationSeconds)?.let { result ->
                    if (seenVideoIds.add(result.videoId)) matched += result
                }
                emit(SpotifyImportProgress.Matching(playlistName, index + 1, truncated.size, matched.size))
            }

            if (matched.isEmpty()) {
                emit(SpotifyImportProgress.Failed(SpotifyImportError.NO_TRACKS_MATCHED))
                return@flow
            }
            val localPlaylistId = createLocalPlaylist(playlistName, thumbnail, matched)
            emit(SpotifyImportProgress.Completed(localPlaylistId, playlistName, truncated.size, matched.size))
        }.flowOn(Dispatchers.Default)

    private fun SpotifyPlaylistItem.toPlayableOrNull(): SpotifyTrackObject? {
        val t = track ?: return null
        if (isLocal == true) return null
        if (t.id == null || t.name.isNullOrBlank()) return null
        return t
    }

    override fun importPublicPlaylist(playlistUrlOrId: String): Flow<SpotifyImportProgress> =
        flow {
            emit(SpotifyImportProgress.Initializing)
            val id = parsePlaylistId(playlistUrlOrId)
            if (id == null) {
                emit(SpotifyImportProgress.Failed(SpotifyImportError.INVALID_URL))
                return@flow
            }
            val entity =
                spotify
                    .getPublicPlaylist(id)
                    .onFailure { emit(SpotifyImportProgress.Failed(SpotifyImportError.PLAYLIST_NOT_FOUND, it.message)) }
                    .getOrNull() ?: return@flow

            val name = entity.name ?: entity.title ?: "Imported Playlist"
            val thumbnail = entity.coverArt?.sources?.firstOrNull()?.url
            val tracks = entity.trackList.orEmpty().filter { !it.title.isNullOrBlank() }.take(MAX_TRACKS_TO_IMPORT)
            emit(SpotifyImportProgress.FetchingTracks(name, tracks.size, tracks.size))

            val seenVideoIds = mutableSetOf<String>()
            val matched = mutableListOf<MatchedTrack>()
            tracks.forEachIndexed { index, track ->
                val artist = track.subtitleArtist()
                val durationSeconds = track.duration?.let { (it / 1000).toInt() } ?: 0
                matchOnYouTube(track.title ?: "", artist, durationSeconds)?.let { result ->
                    if (seenVideoIds.add(result.videoId)) matched += result
                }
                emit(SpotifyImportProgress.Matching(name, index + 1, tracks.size, matched.size))
            }

            if (matched.isEmpty()) {
                emit(SpotifyImportProgress.Failed(SpotifyImportError.NO_TRACKS_MATCHED))
                return@flow
            }
            val localPlaylistId = createLocalPlaylist(name, thumbnail, matched)
            emit(SpotifyImportProgress.Completed(localPlaylistId, name, tracks.size, matched.size))
        }.flowOn(Dispatchers.Default)

    // Comma-separated artist subtitles may use a non-breaking space after the comma.
    private fun SpotifyEmbedResponse.EmbedTrack.subtitleArtist(): String =
        subtitle
            ?.replace(' ', ' ')
            ?.substringBefore(',')
            ?.trim()
            ?: ""

    private suspend fun matchOnYouTube(
        title: String,
        artist: String,
        durationSeconds: Int,
    ): MatchedTrack? {
        val query = "$title $artist".trim()
        if (query.isEmpty()) return null
        val songs =
            youTube
                .search(query, YouTube.SearchFilter.FILTER_SONG)
                .mapCatching { parseSearchSong(it) }
                .onFailure { Logger.e(TAG, "matchOnYouTube: ${it.message}") }
                .getOrNull()
                ?: return null
        if (songs.isEmpty()) return null
        val best =
            if (durationSeconds > 0) {
                songs.find { kotlin.math.abs((it.durationSeconds ?: 0) - durationSeconds) <= DURATION_TOLERANCE_SECONDS }
                    ?: songs.first()
            } else {
                songs.first()
            }
        return MatchedTrack(best.videoId, best.toTrack().toSongEntity())
    }

    private suspend fun createLocalPlaylist(
        name: String,
        thumbnail: String?,
        matched: List<MatchedTrack>,
    ): Long {
        val localPlaylistId =
            localDataSource.insertLocalPlaylist(
                LocalPlaylistEntity(
                    title = name,
                    thumbnail = thumbnail,
                    tracks = matched.map { it.videoId },
                ),
            )
        matched.forEachIndexed { index, track ->
            if (localDataSource.getSong(track.videoId) == null) {
                localDataSource.insertSong(track.songEntity)
            }
            localDataSource.insertPairSongLocalPlaylist(
                PairSongLocalPlaylist(
                    playlistId = localPlaylistId,
                    songId = track.videoId,
                    position = index,
                    inPlaylist = now(),
                ),
            )
        }
        return localPlaylistId
    }

    companion object {
        private val SPOTIFY_URI_REGEX = Regex("""spotify:playlist:([A-Za-z0-9]+)""")
        private val SPOTIFY_URL_REGEX = Regex("""open\.spotify\.com/(?:[a-z-]+/)?playlist/([A-Za-z0-9]+)""")
        private val RAW_ID_REGEX = Regex("""^[A-Za-z0-9]{16,}$""")

        internal fun parsePlaylistId(input: String): String? {
            val trimmed = input.trim()
            SPOTIFY_URI_REGEX.find(trimmed)?.let { return it.groupValues[1] }
            SPOTIFY_URL_REGEX.find(trimmed)?.let { return it.groupValues[1] }
            if (!trimmed.contains("/") && !trimmed.contains(":") && RAW_ID_REGEX.matches(trimmed)) {
                return trimmed
            }
            return null
        }
    }
}
