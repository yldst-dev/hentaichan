package com.hentaichan.app.presentation.viewer

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

enum class VolumeKeyEvent {
    VOLUME_UP,
    VOLUME_DOWN,
}

class VolumeKeyDispatcher() {
    private val viewerActiveCount = AtomicInteger(0)

    var isViewerActive: Boolean
        get() = viewerActiveCount.get() > 0
        set(value) {
            viewerActiveCount.set(if (value) 1 else 0)
        }

    fun enterViewer() {
        viewerActiveCount.incrementAndGet()
    }

    fun exitViewer() {
        viewerActiveCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
    }

    @Volatile
    var isVolumeNavigationEnabled: Boolean = true

    @Volatile
    var invertVolumeKeys: Boolean = false

    private val _events = MutableSharedFlow<VolumeKeyEvent>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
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
