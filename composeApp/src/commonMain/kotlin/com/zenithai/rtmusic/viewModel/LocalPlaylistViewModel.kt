package com.zenithai.rtmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.entities.LocalPlaylistEntity
import com.maxrave.domain.data.entities.SongEntity
import com.maxrave.domain.repository.LocalPlaylistRepository
import com.maxrave.domain.utils.LocalResource
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class LocalPlaylistUiState(
    val playlist: LocalPlaylistEntity? = null,
    val tracks: List<SongEntity> = emptyList(),
    val isLoading: Boolean = false,
)

class LocalPlaylistViewModel(
    private val localPlaylistRepository: LocalPlaylistRepository,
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
}
