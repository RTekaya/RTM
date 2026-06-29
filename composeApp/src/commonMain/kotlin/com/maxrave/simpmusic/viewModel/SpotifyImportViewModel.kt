package com.maxrave.simpmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.model.spotify.SpotifyImportProgress
import com.maxrave.domain.repository.SpotifyImportRepository
import com.maxrave.simpmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SpotifyImportViewModel(
    private val spotifyImportRepository: SpotifyImportRepository,
) : BaseViewModel() {
    private val _progress = MutableStateFlow<SpotifyImportProgress?>(null)
    val progress: StateFlow<SpotifyImportProgress?> get() = _progress

    fun importPublicPlaylist(urlOrId: String) {
        viewModelScope.launch {
            spotifyImportRepository.importPublicPlaylist(urlOrId).collect { _progress.value = it }
        }
    }

    fun importMyPlaylist(urlOrId: String) {
        viewModelScope.launch {
            spotifyImportRepository.importPlaylist(urlOrId).collect { _progress.value = it }
        }
    }

    fun reset() {
        _progress.value = null
    }
}
