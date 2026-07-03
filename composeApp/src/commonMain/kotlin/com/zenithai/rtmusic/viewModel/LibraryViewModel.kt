package com.zenithai.rtmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.entities.LocalPlaylistEntity
import com.maxrave.domain.data.entities.SongEntity
import com.maxrave.domain.repository.AiPlaylistRepository
import com.maxrave.domain.repository.LocalPlaylistRepository
import com.maxrave.domain.repository.SongRepository
import com.maxrave.domain.utils.LocalResource
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

sealed class AiPlaylistUiState {
    data object Idle : AiPlaylistUiState()

    data object Loading : AiPlaylistUiState()

    data class Success(
        val playlistName: String,
        val trackCount: Int,
    ) : AiPlaylistUiState()

    data class Error(
        val message: String,
    ) : AiPlaylistUiState()
}

data class LibraryUiState(
    val likedSongs: List<SongEntity> = emptyList(),
    val localPlaylists: List<LocalPlaylistEntity> = emptyList(),
    val downloadedSongs: List<SongEntity> = emptyList(),
    val aiPlaylistState: AiPlaylistUiState = AiPlaylistUiState.Idle,
)

class LibraryViewModel(
    private val localPlaylistRepository: LocalPlaylistRepository,
    private val songRepository: SongRepository,
    private val aiPlaylistRepository: AiPlaylistRepository,
) : BaseViewModel() {
    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> get() = _uiState

    // getAllLocalPlaylists()/getLikedSongs()/getDownloadedSongs() are one-shot fetches (not
    // reactive Room queries), so Library needs an explicit refresh tick after any mutation -
    // see the real bug this caught: a newly created playlist never appeared until this was added.
    private val refreshTick = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            refreshTick
                .flatMapLatest {
                    combine(
                        songRepository.getLikedSongs(),
                        localPlaylistRepository.getAllLocalPlaylists(),
                        songRepository.getDownloadedSongs(),
                    ) { liked, playlists, downloaded ->
                        Triple(liked, playlists, downloaded.orEmpty())
                    }
                }.collect { (liked, playlists, downloaded) ->
                    _uiState.value =
                        _uiState.value.copy(
                            likedSongs = liked,
                            localPlaylists = playlists,
                            downloadedSongs = downloaded,
                        )
                }
        }
    }

    fun refresh() {
        analytics.logEvent(AnalyticsEvent.LIBRARY_REFRESH)
        refreshTick.value += 1
    }

    fun createPlaylist(title: String) {
        if (title.isBlank()) return
        viewModelScope.launch {
            localPlaylistRepository.insertLocalPlaylist(
                LocalPlaylistEntity(title = title),
                successMessage = "Playlist created",
            ).collect { }
            analytics.logEvent(AnalyticsEvent.LIBRARY_CREATE_PLAYLIST)
            refresh()
        }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch {
            localPlaylistRepository.deleteLocalPlaylist(id, successMessage = "Playlist deleted").collect { }
            analytics.logEvent(AnalyticsEvent.LIBRARY_DELETE_PLAYLIST)
            refresh()
        }
    }

    /**
     * Builds a new local playlist from the last week of listening history via the AI provider
     * configured in Settings (Gemini API key). See [AiPlaylistRepository.generateWeeklyPlaylist].
     */
    fun generateAiPlaylist() {
        viewModelScope.launch {
            analytics.logEvent(AnalyticsEvent.LIBRARY_GENERATE_AI_PLAYLIST)
            aiPlaylistRepository.generateWeeklyPlaylist().collect { resource ->
                when (resource) {
                    is LocalResource.Loading -> {
                        _uiState.value = _uiState.value.copy(aiPlaylistState = AiPlaylistUiState.Loading)
                    }

                    is LocalResource.Success -> {
                        val result = resource.data
                        _uiState.value =
                            _uiState.value.copy(
                                aiPlaylistState =
                                    if (result != null) {
                                        AiPlaylistUiState.Success(result.playlistName, result.trackCount)
                                    } else {
                                        AiPlaylistUiState.Error("Unknown error")
                                    },
                            )
                        refresh()
                    }

                    is LocalResource.Error -> {
                        val message = resource.message ?: "Could not generate AI playlist"
                        analytics.logEvent(AnalyticsEvent.ERROR_LIBRARY_GENERATE_AI_PLAYLIST, mapOf("message" to message))
                        _uiState.value = _uiState.value.copy(aiPlaylistState = AiPlaylistUiState.Error(message))
                    }
                }
            }
        }
    }

    fun dismissAiPlaylistState() {
        _uiState.value = _uiState.value.copy(aiPlaylistState = AiPlaylistUiState.Idle)
    }
}
