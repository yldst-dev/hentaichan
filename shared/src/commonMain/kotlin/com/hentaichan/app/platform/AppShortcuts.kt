package com.hentaichan.app.platform

import androidx.compose.runtime.staticCompositionLocalOf
import com.hentaichan.app.domain.model.ReadMode
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

sealed interface AppShortcutEvent {
    data class SelectTab(val tabIndex: Int) : AppShortcutEvent
    data object FocusSearch : AppShortcutEvent
    data object OpenFilterSheet : AppShortcutEvent
    data object Refresh : AppShortcutEvent
    data object UndoDeletion : AppShortcutEvent
    data object DeleteSelection : AppShortcutEvent
    data object TogglePrivacyMode : AppShortcutEvent
    data object TriggerPrivacyShield : AppShortcutEvent
    data object ToggleFullscreen : AppShortcutEvent
    data object OpenShortcutHelp : AppShortcutEvent
    data object NavigateBack : AppShortcutEvent

    data class ViewerStep(val forward: Boolean) : AppShortcutEvent
    data class ViewerHorizontalStep(val toRight: Boolean) : AppShortcutEvent
    data class ViewerJumpEdge(val toEnd: Boolean) : AppShortcutEvent
    data class ViewerVerticalScroll(val deltaPx: Float) : AppShortcutEvent
    data class ViewerZoomDelta(val factor: Float) : AppShortcutEvent
    data object ViewerZoomReset : AppShortcutEvent
    data class ViewerSelectReadMode(val mode: ReadMode) : AppShortcutEvent
    data object ViewerToggleControls : AppShortcutEvent
    data object ViewerToggleTranslation : AppShortcutEvent
    data class ViewerSetPeekOriginal(val peeking: Boolean) : AppShortcutEvent
    data object ViewerToggleBookmark : AppShortcutEvent
    data object ViewerToggleAutoScroll : AppShortcutEvent
    data object ViewerToggleDisplaySheet : AppShortcutEvent
}

class ShortcutDispatcher {
    private val _events = MutableSharedFlow<AppShortcutEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<AppShortcutEvent> = _events.asSharedFlow()

    private val viewerActiveCount = AtomicInteger(0)
    private val _viewerActiveState = MutableStateFlow(false)
    val viewerActiveState: StateFlow<Boolean> = _viewerActiveState.asStateFlow()

    var isViewerActive: Boolean
        get() = _viewerActiveState.value
        set(value) {
            viewerActiveCount.set(if (value) 1 else 0)
            _viewerActiveState.value = value
        }

    fun enterViewer() {
        if (viewerActiveCount.incrementAndGet() > 0) {
            _viewerActiveState.value = true
        }
    }

    fun exitViewer() {
        val remaining = viewerActiveCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
        _viewerActiveState.value = remaining > 0
    }

    private val focusedTextFieldCount = AtomicInteger(0)

    val isTextInputFocused: Boolean
        get() = focusedTextFieldCount.get() > 0

    fun setTextInputFocused(focused: Boolean) {
        if (focused) {
            focusedTextFieldCount.incrementAndGet()
        } else {
            focusedTextFieldCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
        }
    }

    fun dispatch(event: AppShortcutEvent): Boolean = _events.tryEmit(event)
}

val LocalShortcutDispatcher = staticCompositionLocalOf { ShortcutDispatcher() }
