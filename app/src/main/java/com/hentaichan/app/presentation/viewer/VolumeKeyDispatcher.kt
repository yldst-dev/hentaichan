package com.hentaichan.app.presentation.viewer

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class VolumeKeyEvent {
    VOLUME_UP,
    VOLUME_DOWN,
}

@Singleton
class VolumeKeyDispatcher @Inject constructor() {
    @Volatile
    var isViewerActive: Boolean = false

    @Volatile
    var isVolumeNavigationEnabled: Boolean = true

    private val _events = MutableSharedFlow<VolumeKeyEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<VolumeKeyEvent> = _events.asSharedFlow()

    fun shouldIntercept(): Boolean = isViewerActive && isVolumeNavigationEnabled

    fun dispatch(event: VolumeKeyEvent): Boolean {
        if (!shouldIntercept()) return false
        return _events.tryEmit(event)
    }
}
