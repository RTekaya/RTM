package com.maxrave.simpmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.entities.NewFormatEntity
import com.maxrave.domain.data.model.browse.album.Track
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.manager.DataStoreManager.Values.TRUE
import com.maxrave.domain.mediaservice.handler.ControlState
import com.maxrave.domain.mediaservice.handler.NowPlayingTrackState
import com.maxrave.domain.mediaservice.handler.PlayerEvent
import com.maxrave.domain.mediaservice.handler.QueueData
import com.maxrave.domain.mediaservice.handler.SimpleMediaState
import com.maxrave.domain.mediaservice.handler.SleepTimerState
import com.maxrave.domain.repository.StreamRepository
import com.maxrave.simpmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TimeLine(
    val current: Long = 0L,
    val total: Long = 0L,
    val bufferedPercentage: Int = 0,
    val loading: Boolean = false,
)

/**
 * The app-wide playback/state hub. A single Koin instance (registered as `single { }`, never
 * `viewModel { }`) injected into every screen — see [16-viewmodels-and-state.md] §2 for why this
 * must stay a singleton: two instances would desync the mini-player from the now-playing screen.
 *
 * Scoped down from upstream's ~2000 LOC version to what Milestone 7's acceptance criterion
 * needs (search → play → mini-player → now-playing with controls + queue), plus Milestone 11's
 * [deepLink] state for Android intent/deep-link routing. Spotify Canvas, lyrics vote/share/
 * translate, AI suggestions, in-app update checks, and download progress are real upstream
 * `SharedViewModel` responsibilities that are NOT wired here yet — each lands with the milestone
 * that builds the subsystem it depends on (Milestone 8 for Canvas/lyrics/AI, 9 for downloads,
 * 13 for update checks).
 */
class SharedViewModel(
    private val dataStoreManager: DataStoreManager,
    private val streamRepository: StreamRepository,
) : BaseViewModel() {
    val nowPlayingState: StateFlow<NowPlayingTrackState> = mediaPlayerHandler.nowPlayingState
    val controllerState: StateFlow<ControlState> = mediaPlayerHandler.controlState
    val sleepTimerState: StateFlow<SleepTimerState> = mediaPlayerHandler.sleepTimerState
    val format: StateFlow<NewFormatEntity?> = mediaPlayerHandler.format
    val queueData: StateFlow<QueueData?> = mediaPlayerHandler.queueData
    val currentSongIndex: StateFlow<Int> = mediaPlayerHandler.currentSongIndex

    private val _timeline = MutableStateFlow(TimeLine())
    val timeline: StateFlow<TimeLine> get() = _timeline

    private val _deepLink = MutableStateFlow<DeepLink?>(null)
    val deepLink: StateFlow<DeepLink?> get() = _deepLink

    fun setDeepLink(link: DeepLink?) {
        _deepLink.value = link
    }

    fun consumeDeepLink() {
        _deepLink.value = null
    }

    val blurBg: StateFlow<Boolean> =
        dataStoreManager.blurPlayerBackground
            .map { it == TRUE }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val getVideo: StateFlow<Boolean> =
        dataStoreManager.watchVideoInsteadOfPlayingAudio
            .map { it == TRUE }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        mediaPlayerHandler.simpleMediaState
            .onEach { state ->
                _timeline.value =
                    when (state) {
                        is SimpleMediaState.Progress -> _timeline.value.copy(current = state.progress, loading = false)
                        is SimpleMediaState.Buffering -> _timeline.value.copy(current = state.position, loading = true)
                        is SimpleMediaState.Loading -> _timeline.value.copy(total = state.duration, bufferedPercentage = state.bufferedPercentage, loading = true)
                        is SimpleMediaState.Ready -> _timeline.value.copy(total = state.duration, loading = false)
                        SimpleMediaState.Ended -> _timeline.value.copy(loading = false)
                        SimpleMediaState.Initial -> TimeLine()
                    }
            }.launchIn(viewModelScope)
    }

    fun onUIEvent(event: PlayerEvent) {
        viewModelScope.launch {
            mediaPlayerHandler.onPlayerEvent(event)
        }
    }

    fun loadMediaItemFromTrack(
        track: Track,
        type: String,
        index: Int? = null,
    ) {
        viewModelScope.launch {
            mediaPlayerHandler.loadMediaItem(anyTrack = track, type = type, index = index)
        }
    }

    fun getFormat(mediaId: String) {
        // MediaServiceHandlerImpl already drives `format` from the currently-playing item;
        // exposed here only for screens that want to kick off a fetch for a not-yet-playing id.
        viewModelScope.launch {
            streamRepository.getFormatFlow(mediaId)
        }
    }

    fun setSleepTimer(minutes: Int) {
        mediaPlayerHandler.sleepStart(minutes)
    }

    fun stopSleepTimer() {
        mediaPlayerHandler.sleepStop()
    }

    fun toggleLike() {
        mediaPlayerHandler.toggleLike()
    }

    fun playMediaItemInQueue(index: Int) {
        mediaPlayerHandler.playMediaItemInMediaSource(index)
    }

    fun moveQueueItem(
        from: Int,
        to: Int,
    ) {
        viewModelScope.launch {
            mediaPlayerHandler.swap(from, to)
        }
    }

    fun removeQueueItem(position: Int) {
        mediaPlayerHandler.removeMediaItem(position)
    }
}
