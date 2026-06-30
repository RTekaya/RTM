package com.zenithai.rtmusic.viewModel.base

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxrave.domain.mediaservice.handler.MediaPlayerHandler
import com.maxrave.domain.mediaservice.handler.QueueData
import com.maxrave.logger.Logger
import com.zenithai.rtmusic.analytics.AnalyticsEvent
import com.zenithai.rtmusic.expect.analytics.AnalyticsTracker
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

private const val DEFAULT_LOADING_MESSAGE = "Loading..."

/**
 * Shared infra for every feature ViewModel: the player handler, the now-playing id, toasts,
 * the loading dialog, and the universal "play this thing" entry points.
 *
 * KMP adaptation of upstream's `AndroidViewModel`-based BaseViewModel: [makeToast] emits to
 * [ToastEventBus] instead of calling the Android `Toast` API directly, and [getString] is a
 * passthrough until the full `composeResources` string table is ported in Milestone 9.
 */
abstract class BaseViewModel :
    ViewModel(),
    KoinComponent {
    protected val mediaPlayerHandler: MediaPlayerHandler by inject()
    private val toastEventBus: ToastEventBus by inject()
    protected val analytics: AnalyticsTracker by inject()

    protected val tag: String = this::class.simpleName ?: "BaseViewModel"

    private val _nowPlayingVideoId = MutableStateFlow("")
    val nowPlayingVideoId: StateFlow<String> get() = _nowPlayingVideoId

    private val _showLoadingDialog = MutableStateFlow(false to DEFAULT_LOADING_MESSAGE)
    val showLoadingDialog: StateFlow<Pair<Boolean, String>> get() = _showLoadingDialog

    init {
        observeNowPlayingVideoId()
    }

    protected fun log(
        message: String,
        level: LogLevel = LogLevel.WARN,
    ) {
        when (level) {
            LogLevel.DEBUG -> Logger.d(tag, message)
            LogLevel.INFO -> Logger.i(tag, message)
            LogLevel.WARN -> Logger.w(tag, message)
            LogLevel.ERROR -> Logger.e(tag, message)
        }
    }

    override fun onCleared() {
        super.onCleared()
        viewModelScope.cancel()
        log("ViewModel cleared")
    }

    protected fun makeToast(message: String?) {
        toastEventBus.show(message ?: "")
    }

    protected fun getString(text: String): String = text

    fun showLoadingDialog(message: String? = null) {
        _showLoadingDialog.value = true to (message ?: DEFAULT_LOADING_MESSAGE)
    }

    fun hideLoadingDialog() {
        _showLoadingDialog.value = false to _showLoadingDialog.value.second
    }

    private fun observeNowPlayingVideoId() {
        viewModelScope.launch {
            combine(mediaPlayerHandler.nowPlayingState, mediaPlayerHandler.controlState) { nowPlaying, control ->
                if (control.isPlaying) nowPlaying.songEntity?.videoId ?: "" else ""
            }.collect { videoId -> _nowPlayingVideoId.value = videoId }
        }
    }

    fun setQueueData(queueData: QueueData.Data) {
        analytics.logEvent(AnalyticsEvent.QUEUE_SET_DATA, mapOf("playlist_type" to queueData.playlistType?.name))
        mediaPlayerHandler.reset()
        mediaPlayerHandler.setQueueData(queueData)
    }

    fun <T> loadMediaItem(
        anyTrack: T,
        type: String,
        index: Int? = null,
    ) {
        analytics.logEvent(AnalyticsEvent.PLAYBACK_LOAD_FROM_TRACK, mapOf("type" to type))
        viewModelScope.launch {
            mediaPlayerHandler.loadMediaItem(anyTrack = anyTrack, type = type, index = index)
        }
    }

    fun shufflePlaylist(firstPlayIndex: Int = 0) {
        analytics.logEvent(AnalyticsEvent.PLAYBACK_SHUFFLE_PLAYLIST)
        mediaPlayerHandler.shufflePlaylist(firstPlayIndex)
    }
}

enum class LogLevel { DEBUG, INFO, WARN, ERROR }
