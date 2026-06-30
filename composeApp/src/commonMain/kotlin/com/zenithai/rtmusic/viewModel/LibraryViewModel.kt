package com.zenithai.rtmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.entities.LocalPlaylistEntity
import com.maxrave.domain.data.entities.SongEntity
import com.maxrave.domain.repository.LocalPlaylistRepository
import com.maxrave.domain.repository.SongRepository
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

data class LibraryUiState(
    val likedSongs: List<SongEntity> = emptyList(),
    val localPlaylists: List<LocalPlaylistEntity> = emptyList(),
    val downloadedSongs: List<SongEntity> = emptyList(),
)

class LibraryViewModel(
    private val localPlaylistRepository: LocalPlaylistRepository,
    private val songRepository: SongRepository,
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
                        LibraryUiState(liked, playlists, downloaded.orEmpty())
                    }
                }.collect { _uiState.value = it }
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
}
