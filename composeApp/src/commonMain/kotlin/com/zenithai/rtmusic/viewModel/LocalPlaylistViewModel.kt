package com.zenithai.rtmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.entities.LocalPlaylistEntity
import com.maxrave.domain.data.entities.SongEntity
import com.maxrave.domain.data.model.searchResult.songs.SongsResult
import com.maxrave.domain.repository.LocalPlaylistRepository
import com.maxrave.domain.repository.SearchRepository
import com.maxrave.domain.utils.LocalResource
import com.maxrave.domain.utils.Resource
import com.maxrave.domain.utils.toSongEntity
import com.maxrave.domain.utils.toTrack
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class LocalPlaylistUiState(
    val playlist: LocalPlaylistEntity? = null,
    val tracks: List<SongEntity> = emptyList(),
    val isLoading: Boolean = false,
    val isEditMode: Boolean = false,
    val showAddDialog: Boolean = false,
    val addQuery: String = "",
    val addResults: List<SongsResult> = emptyList(),
    val isAddSearchLoading: Boolean = false,
)

class LocalPlaylistViewModel(
    private val localPlaylistRepository: LocalPlaylistRepository,
    private val searchRepository: SearchRepository,
) : BaseViewModel() {
    private val _uiState = MutableStateFlow(LocalPlaylistUiState())
    val uiState: StateFlow<LocalPlaylistUiState> get() = _uiState

    fun load(id: Long) {
        analytics.logEvent(AnalyticsEvent.LOCAL_PLAYLIST_LOAD, mapOf("playlist_id" to id))
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            localPlaylistRepository.getLocalPlaylist(id).collect { resource ->
                if (resource is LocalResource.Success) {
                    _uiState.value = _uiState.value.copy(playlist = resource.data, isLoading = false)
                }
            }
        }
        viewModelScope.launch {
            val tracks = localPlaylistRepository.getFullPlaylistTracks(id)
            _uiState.value = _uiState.value.copy(tracks = tracks)
        }
    }

    fun toggleEditMode() {
        _uiState.value = _uiState.value.copy(isEditMode = !_uiState.value.isEditMode)
    }

    fun removeSong(song: SongEntity) {
        val playlistId = _uiState.value.playlist?.id ?: return
        viewModelScope.launch {
            localPlaylistRepository.removeTrackFromLocalPlaylist(
                id = playlistId,
                song = song,
                successMessage = "Song removed",
                updatedYtMessage = "Synced with YouTube",
                errorMessage = "Failed to remove song",
            ).collect {}
            // Re-index remaining positions so there are no gaps
            val remaining = _uiState.value.tracks.filter { it.videoId != song.videoId }
            remaining.forEachIndexed { index, s ->
                localPlaylistRepository.changePositionOfSongInPlaylist(playlistId, s.videoId, index).collect {}
            }
            _uiState.value = _uiState.value.copy(tracks = remaining)
        }
    }

    fun moveSong(fromIndex: Int, toIndex: Int) {
        val tracks = _uiState.value.tracks.toMutableList()
        val playlistId = _uiState.value.playlist?.id ?: return
        if (fromIndex == toIndex || fromIndex !in tracks.indices || toIndex !in tracks.indices) return

        val moved = tracks.removeAt(fromIndex)
        tracks.add(toIndex, moved)
        _uiState.value = _uiState.value.copy(tracks = tracks)

        viewModelScope.launch {
            tracks.forEachIndexed { index, song ->
                localPlaylistRepository.changePositionOfSongInPlaylist(playlistId, song.videoId, index).collect {}
            }
        }
    }

    fun showAddDialog() {
        _uiState.value = _uiState.value.copy(showAddDialog = true, addQuery = "", addResults = emptyList())
    }

    fun hideAddDialog() {
        _uiState.value = _uiState.value.copy(showAddDialog = false, addQuery = "", addResults = emptyList())
    }

    fun searchForAdd(query: String) {
        _uiState.value = _uiState.value.copy(addQuery = query)
        if (query.isBlank()) {
            _uiState.value = _uiState.value.copy(addResults = emptyList())
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isAddSearchLoading = true)
            searchRepository.getSearchDataSong(query).collect { resource ->
                when (resource) {
                    is Resource.Success -> {
                        _uiState.value = _uiState.value.copy(
                            addResults = resource.data ?: emptyList(),
                            isAddSearchLoading = false,
                        )
                    }
                    is Resource.Error -> {
                        _uiState.value = _uiState.value.copy(isAddSearchLoading = false)
                    }
                }
            }
        }
    }

    fun addSong(result: SongsResult) {
        val playlistId = _uiState.value.playlist?.id ?: return
        val song = result.toTrack().toSongEntity()
        viewModelScope.launch {
            localPlaylistRepository.addTrackToLocalPlaylist(
                id = playlistId,
                song = song,
                successMessage = "Song added",
                updatedYtMessage = "Synced with YouTube",
                errorMessage = "Failed to add song",
            ).collect {}
            val fresh = localPlaylistRepository.getFullPlaylistTracks(playlistId)
            _uiState.value = _uiState.value.copy(tracks = fresh, showAddDialog = false)
            analytics.logEvent(AnalyticsEvent.LOCAL_PLAYLIST_LOAD, mapOf("playlist_id" to playlistId))
        }
    }
}
