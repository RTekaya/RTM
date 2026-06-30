package com.zenithai.rtmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.model.browse.album.AlbumBrowse
import com.maxrave.domain.repository.AlbumRepository
import com.maxrave.domain.utils.Resource
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class AlbumUiState(
    val album: AlbumBrowse? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

class AlbumViewModel(
    private val albumRepository: AlbumRepository,
) : BaseViewModel() {
    private val _uiState = MutableStateFlow(AlbumUiState())
    val uiState: StateFlow<AlbumUiState> get() = _uiState

    fun loadAlbum(browseId: String) {
        analytics.logEvent(AnalyticsEvent.ALBUM_LOAD, mapOf("browse_id" to browseId))
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            albumRepository.getAlbumData(browseId).collect { resource ->
                when (resource) {
                    is Resource.Success -> _uiState.value = _uiState.value.copy(album = resource.data, isLoading = false)
                    is Resource.Error -> {
                        _uiState.value = _uiState.value.copy(isLoading = false, error = resource.message)
                        analytics.logEvent(AnalyticsEvent.ERROR_LOAD_ALBUM, mapOf("message" to resource.message))
                        log("loadAlbum: ${resource.message}")
                    }
                }
            }
        }
    }
}
