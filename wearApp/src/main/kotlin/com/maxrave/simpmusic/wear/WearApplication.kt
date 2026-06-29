package com.maxrave.simpmusic.wear

import android.app.Application
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Holds the watch-side mirror of the phone's now-playing state (22-wear-app.md §2). */
class WearApplication : Application() {
    private val _mediaState = MutableStateFlow(WearMediaState())
    val mediaState: StateFlow<WearMediaState> get() = _mediaState.asStateFlow()

    fun updateMediaState(state: WearMediaState) {
        _mediaState.value = state
    }

    companion object {
        lateinit var instance: WearApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }
}
