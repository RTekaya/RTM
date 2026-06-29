package com.maxrave.simpmusic.viewModel.base

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Cross-platform replacement for upstream's direct `Toast.makeText(...)` call in
 * `BaseViewModel.makeToast` (Android-only API). [App] collects [events] and renders a
 * Material Snackbar on every platform.
 */
class ToastEventBus {
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> get() = _events.asSharedFlow()

    fun show(message: String) {
        if (message.isNotBlank()) {
            _events.tryEmit(message)
        }
    }
}
