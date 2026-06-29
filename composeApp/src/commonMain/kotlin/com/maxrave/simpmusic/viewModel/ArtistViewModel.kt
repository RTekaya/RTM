package com.maxrave.simpmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.model.browse.artist.ArtistBrowse
import com.maxrave.domain.repository.ArtistRepository
import com.maxrave.domain.utils.Resource
import com.maxrave.simpmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class ArtistUiState(
    val artist: ArtistBrowse? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

class ArtistViewModel(
    private val artistRepository: ArtistRepository,
) : BaseViewModel() {
    private val _uiState = MutableStateFlow(ArtistUiState())
    val uiState: StateFlow<ArtistUiState> get() = _uiState

    fun loadArtist(channelId: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            artistRepository.getArtistData(channelId).collect { resource ->
                when (resource) {
                    is Resource.Success -> _uiState.value = _uiState.value.copy(artist = resource.data, isLoading = false)
                    is Resource.Error -> {
                        _uiState.value = _uiState.value.copy(isLoading = false, error = resource.message)
                        log("loadArtist: ${resource.message}")
                    }
                }
            }
        }
    }

    fun toggleFollow(channelId: String) {
        viewModelScope.launch {
            val followed = _uiState.value.artist?.subscribed ?: false
            artistRepository.updateFollowedStatus(channelId, if (followed) 0 else 1)
            _uiState.value = _uiState.value.copy(artist = _uiState.value.artist?.copy(subscribed = !followed))
        }
    }
}
