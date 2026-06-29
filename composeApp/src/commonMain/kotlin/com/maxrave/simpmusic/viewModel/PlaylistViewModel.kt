package com.maxrave.simpmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.model.browse.playlist.PlaylistBrowse
import com.maxrave.domain.repository.PlaylistRepository
import com.maxrave.domain.utils.Resource
import com.maxrave.simpmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class PlaylistUiState(
    val playlist: PlaylistBrowse? = null,
    val continuation: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

class PlaylistViewModel(
    private val playlistRepository: PlaylistRepository,
) : BaseViewModel() {
    private val _uiState = MutableStateFlow(PlaylistUiState())
    val uiState: StateFlow<PlaylistUiState> get() = _uiState

    fun loadPlaylist(playlistId: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            playlistRepository.getPlaylistData(playlistId, viewString = "View").collect { resource ->
                when (resource) {
                    is Resource.Success -> {
                        val (playlist, continuation) = resource.data ?: (null to null)
                        _uiState.value = _uiState.value.copy(playlist = playlist, continuation = continuation, isLoading = false)
                    }

                    is Resource.Error -> {
                        _uiState.value = _uiState.value.copy(isLoading = false, error = resource.message)
                        log("loadPlaylist: ${resource.message}")
                    }
                }
            }
        }
    }
}
