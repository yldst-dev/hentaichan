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

    @Volatile
    var invertVolumeKeys: Boolean = false

    private val _events = MutableSharedFlow<VolumeKeyEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<VolumeKeyEvent> = _events.asSharedFlow()

    fun shouldIntercept(): Boolean = isViewerActive && isVolumeNavigationEnabled

    fun dispatch(event: VolumeKeyEvent): Boolean {
        if (!shouldIntercept()) return false
        val effective = if (invertVolumeKeys) {
            when (event) {
                VolumeKeyEvent.VOLUME_UP -> VolumeKeyEvent.VOLUME_DOWN
                VolumeKeyEvent.VOLUME_DOWN -> VolumeKeyEvent.VOLUME_UP
            }
        } else {
            event
        }
        return _events.tryEmit(effective)
    }

    fun dispatchHardwareStep(isNext: Boolean): Boolean {
        if (!isViewerActive) return false
        return _events.tryEmit(if (isNext) VolumeKeyEvent.VOLUME_DOWN else VolumeKeyEvent.VOLUME_UP)
    }
}
