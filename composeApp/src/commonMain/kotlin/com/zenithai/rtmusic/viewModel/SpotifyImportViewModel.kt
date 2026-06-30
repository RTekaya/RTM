package com.zenithai.rtmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.model.spotify.SpotifyImportProgress
import com.maxrave.domain.repository.SpotifyImportRepository
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SpotifyImportViewModel(
    private val spotifyImportRepository: SpotifyImportRepository,
) : BaseViewModel() {
    private val _progress = MutableStateFlow<SpotifyImportProgress?>(null)
    val progress: StateFlow<SpotifyImportProgress?> get() = _progress

    fun importPublicPlaylist(urlOrId: String) {
        analytics.logEvent(AnalyticsEvent.SPOTIFY_IMPORT_PUBLIC_PLAYLIST_START)
        viewModelScope.launch {
            spotifyImportRepository.importPublicPlaylist(urlOrId).collect { _progress.value = it }
        }
    }

    fun importMyPlaylist(urlOrId: String) {
        analytics.logEvent(AnalyticsEvent.SPOTIFY_IMPORT_MY_PLAYLIST_START)
        viewModelScope.launch {
            spotifyImportRepository.importPlaylist(urlOrId).collect { _progress.value = it }
        }
    }

    fun reset() {
        analytics.logEvent(AnalyticsEvent.SPOTIFY_IMPORT_RESET)
        _progress.value = null
    }
}
