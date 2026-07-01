package com.zenithai.rtmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.entities.DownloadState
import com.maxrave.domain.data.entities.NewFormatEntity
import com.maxrave.domain.data.model.browse.album.Track
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.manager.DataStoreManager.Values.TRUE
import com.maxrave.domain.mediaservice.handler.ControlState
import com.maxrave.domain.mediaservice.handler.DownloadHandler
import com.maxrave.domain.mediaservice.handler.NowPlayingTrackState
import com.maxrave.domain.mediaservice.handler.PlayerEvent
import com.maxrave.domain.mediaservice.handler.PlaylistType
import com.maxrave.domain.mediaservice.handler.QueueData
import com.maxrave.domain.mediaservice.handler.SimpleMediaState
import com.maxrave.domain.mediaservice.handler.SleepTimerState
import com.maxrave.domain.repository.SongRepository
import com.maxrave.domain.repository.StreamRepository
import com.maxrave.domain.utils.toSongEntity
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.component.inject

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
        when (link) {
            is DeepLink.Album -> analytics.logEvent(AnalyticsEvent.DEEP_LINK_ALBUM, mapOf("browse_id" to link.browseId))
            is DeepLink.Artist -> analytics.logEvent(AnalyticsEvent.DEEP_LINK_ARTIST, mapOf("channel_id" to link.channelId))
            is DeepLink.Playlist -> analytics.logEvent(AnalyticsEvent.DEEP_LINK_PLAYLIST, mapOf("playlist_id" to link.playlistId))
            null -> Unit
        }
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

    // ===== Downloads =====

    private val downloadHandler: DownloadHandler by inject()
    private val songRepository: SongRepository by inject()

    /** Per-videoId live download state (see [DownloadState]); reflects both in-progress and persisted downloads. */
    val downloadTask: StateFlow<Map<String, Int>> get() = downloadHandler.downloadTask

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

        // Use case 3: auto-download every streamed song. When the now-playing track changes to a new
        // videoId that isn't already downloaded/downloading, kick off a download so it's kept offline.
        mediaPlayerHandler.nowPlayingState
            .map { it.track }
            .filterNotNull()
            .distinctUntilChangedBy { it.videoId }
            .onEach { track ->
                val state = downloadHandler.downloadTask.value[track.videoId] ?: DownloadState.STATE_NOT_DOWNLOADED
                if (state == DownloadState.STATE_NOT_DOWNLOADED) {
                    downloadTrack(track)
                }
            }.launchIn(viewModelScope)
    }

    /** Download a single track (use case 2). Safe to call repeatedly — the download manager de-dupes by id. */
    fun downloadTrack(track: Track) {
        if (track.videoId.isBlank()) return
        analytics.logEvent(AnalyticsEvent.PLAYBACK_LOAD_FROM_TRACK, mapOf("action" to "download"))
        viewModelScope.launch {
            // Ensure the song row exists (insert is IGNORE-on-conflict, so it won't clobber existing state),
            // then mark it preparing for instant UI feedback before the DownloadService takes over.
            songRepository.insertSong(track.toSongEntity()).firstOrNull()
            songRepository.updateDownloadState(track.videoId, DownloadState.STATE_PREPARING)
            downloadHandler.downloadTrack(
                videoId = track.videoId,
                title = track.title,
                thumbnail = track.thumbnails?.lastOrNull()?.url ?: "",
            )
        }
    }

    /** Download an entire list of tracks (use case 1). */
    fun downloadTracks(tracks: List<Track>) {
        tracks.forEach { downloadTrack(it) }
    }

    /** Remove a downloaded track (use case 4). */
    fun removeDownload(videoId: String) {
        if (videoId.isBlank()) return
        analytics.logEvent(AnalyticsEvent.PLAYBACK_LOAD_FROM_TRACK, mapOf("action" to "remove_download"))
        downloadHandler.removeDownload(videoId)
        viewModelScope.launch {
            songRepository.updateDownloadState(videoId, DownloadState.STATE_NOT_DOWNLOADED)
        }
    }

    fun onUIEvent(event: PlayerEvent) {
        val eventName =
            when (event) {
                PlayerEvent.PlayPause -> AnalyticsEvent.PLAYBACK_PLAY_PAUSE
                PlayerEvent.Next -> AnalyticsEvent.PLAYBACK_NEXT
                PlayerEvent.Previous -> AnalyticsEvent.PLAYBACK_PREVIOUS
                PlayerEvent.SkipToPrevious -> AnalyticsEvent.PLAYBACK_SKIP_TO_PREVIOUS
                PlayerEvent.Forward -> AnalyticsEvent.PLAYBACK_FORWARD
                PlayerEvent.Backward -> AnalyticsEvent.PLAYBACK_BACKWARD
                PlayerEvent.Stop -> AnalyticsEvent.PLAYBACK_STOP
                PlayerEvent.Shuffle -> AnalyticsEvent.PLAYBACK_SHUFFLE
                PlayerEvent.Repeat -> AnalyticsEvent.PLAYBACK_REPEAT
                PlayerEvent.ToggleLike -> AnalyticsEvent.PLAYBACK_TOGGLE_LIKE
                is PlayerEvent.UpdateProgress -> AnalyticsEvent.PLAYBACK_SEEK
                is PlayerEvent.UpdateVolume -> AnalyticsEvent.PLAYBACK_UPDATE_VOLUME
            }
        analytics.logEvent(eventName)
        viewModelScope.launch {
            mediaPlayerHandler.onPlayerEvent(event)
        }
    }

    fun loadMediaItemFromTrack(
        track: Track,
        type: String,
        index: Int? = null,
    ) {
        analytics.logEvent(AnalyticsEvent.PLAYBACK_LOAD_FROM_TRACK, mapOf("type" to type))
        viewModelScope.launch {
            mediaPlayerHandler.loadMediaItem(anyTrack = track, type = type, index = index)
        }
    }

    /**
     * Play a known list of tracks (a local playlist, remote playlist, or album) starting at
     * [index]. This MUST seed the queue's `listTracks` via [setQueueData] BEFORE loading the
     * media item — otherwise the handler's `loadPlaylistOrAlbum`/`load` path rebuilds the queue
     * from whatever `listTracks` happened to be left over from the previous playback (e.g. the
     * radio of a previously played song), so the playlist would play a stale/unrelated queue.
     * See the "Youssef" playlist bug.
     */
    fun playTrackList(
        tracks: List<Track>,
        index: Int,
        type: String,
        playlistName: String? = null,
        playlistId: String? = null,
        playlistType: PlaylistType = PlaylistType.PLAYLIST,
    ) {
        if (tracks.isEmpty()) return
        val startIndex = index.coerceIn(0, tracks.lastIndex)
        analytics.logEvent(AnalyticsEvent.PLAYBACK_LOAD_FROM_TRACK, mapOf("type" to type))
        setQueueData(
            QueueData.Data(
                listTracks = tracks,
                firstPlayedTrack = tracks[startIndex],
                playlistId = playlistId,
                playlistName = playlistName,
                playlistType = playlistType,
            ),
        )
        viewModelScope.launch {
            mediaPlayerHandler.loadMediaItem(anyTrack = tracks[startIndex], type = type, index = startIndex)
        }
    }

    fun getFormat(mediaId: String) {
        // MediaServiceHandlerImpl already drives `format` from the currently-playing item;
        // exposed here only for screens that want to kick off a fetch for a not-yet-playing id.
        analytics.logEvent(AnalyticsEvent.PLAYBACK_GET_FORMAT)
        viewModelScope.launch {
            streamRepository.getFormatFlow(mediaId)
        }
    }

    fun setSleepTimer(minutes: Int) {
        analytics.logEvent(AnalyticsEvent.PLAYBACK_SLEEP_TIMER_SET, mapOf("minutes" to minutes))
        mediaPlayerHandler.sleepStart(minutes)
    }

    fun stopSleepTimer() {
        analytics.logEvent(AnalyticsEvent.PLAYBACK_SLEEP_TIMER_STOP)
        mediaPlayerHandler.sleepStop()
    }

    fun toggleLike() {
        analytics.logEvent(AnalyticsEvent.PLAYBACK_TOGGLE_LIKE)
        mediaPlayerHandler.toggleLike()
    }

    fun playMediaItemInQueue(index: Int) {
        analytics.logEvent(AnalyticsEvent.QUEUE_PLAY_ITEM, mapOf("index" to index))
        mediaPlayerHandler.playMediaItemInMediaSource(index)
    }

    fun moveQueueItem(
        from: Int,
        to: Int,
    ) {
        analytics.logEvent(AnalyticsEvent.QUEUE_REORDER)
        viewModelScope.launch {
            mediaPlayerHandler.swap(from, to)
        }
    }

    fun removeQueueItem(position: Int) {
        analytics.logEvent(AnalyticsEvent.QUEUE_REMOVE_ITEM)
        mediaPlayerHandler.removeMediaItem(position)
    }
}
