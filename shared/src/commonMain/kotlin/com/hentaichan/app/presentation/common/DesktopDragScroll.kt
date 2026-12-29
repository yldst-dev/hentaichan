package com.hentaichan.app.presentation.common

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import com.hentaichan.app.di.LocalAppContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp

internal object DesktopDragScrollMath {
    const val AXIS_LOCK_RATIO: Float = 1.25f
    const val MIN_FLING_VELOCITY_PX_PER_SEC: Float = 60f
    const val MAX_FLING_VELOCITY_PX_PER_SEC: Float = 14_000f
    const val WHEEL_UNIT_DP: Float = 38f
    const val SMOOTH_DAMPING_RATE: Float = 16f
    const val SETTLE_EPSILON_PX: Float = 0.4f

    fun shouldStartVerticalDrag(totalDx: Float, totalDy: Float, touchSlop: Float): Boolean {
        val absY = abs(totalDy)
        val absX = abs(totalDx)
        return absY > touchSlop && absY > absX * AXIS_LOCK_RATIO
    }

    fun clampFlingVelocity(velocityY: Float): Float {
        if (abs(velocityY) < MIN_FLING_VELOCITY_PX_PER_SEC) return 0f
        return velocityY.coerceIn(-MAX_FLING_VELOCITY_PX_PER_SEC, MAX_FLING_VELOCITY_PX_PER_SEC)
    }

    fun wheelDeltaPx(scrollDeltaY: Float, density: Float): Float {
        return scrollDeltaY * WHEEL_UNIT_DP * density
    }

    fun accumulateWheelTarget(currentPending: Float, incomingPx: Float): Float {
        val reversed = (currentPending > 0f && incomingPx < 0f) || (currentPending < 0f && incomingPx > 0f)
        val base = if (reversed) 0f else currentPending
        return (base + incomingPx).coerceIn(-6_000f, 6_000f)
    }

    fun smoothStepPx(remainingPx: Float, dtSec: Float): Float {
        if (abs(remainingPx) <= SETTLE_EPSILON_PX) return remainingPx
        val clampedDt = dtSec.coerceIn(0.001f, 0.05f)
        val alpha = 1f - exp(-SMOOTH_DAMPING_RATE * clampedDt)
        return remainingPx * alpha
    }
}

fun Modifier.desktopDragScroll(
    state: ScrollableState,
    enabled: Boolean = true,
): Modifier = composed {
    val isDesktop = LocalAppContainer.current.environment.isDesktop
    if (!isDesktop || !enabled) return@composed this

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val currentState by rememberUpdatedState(state)
    var activeFlingJob by remember { mutableStateOf<Job?>(null) }
    var wheelAnimationJob by remember { mutableStateOf<Job?>(null) }
    var pendingWheelPx by remember { mutableFloatStateOf(0f) }

    fun ensureWheelAnimationRunning() {
        if (wheelAnimationJob?.isActive == true) return
        wheelAnimationJob = scope.launch {
            var lastNanos = 0L
            while (abs(pendingWheelPx) > 0.01f) {
                val frameNanos = withFrameNanos { it }
                val dtSec = if (lastNanos == 0L) {
                    1f / 120f
                } else {
                    ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                }
                lastNanos = frameNanos
                val remaining = pendingWheelPx
                val step = DesktopDragScrollMath.smoothStepPx(remaining, dtSec)
                pendingWheelPx -= step
                val consumed = currentState.dispatchRawDelta(step)
                if (abs(step) > 0.5f && abs(consumed) < abs(step) * 0.1f) {
                    pendingWheelPx = 0f
                    break
                }
            }
            pendingWheelPx = 0f
        }
    }

    this
        .pointerInput(currentState, enabled, density) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    if (event.type != PointerEventType.Scroll) continue
                    if (event.keyboardModifiers.isMetaPressed || event.keyboardModifiers.isCtrlPressed) continue

                    var sumDeltaY = 0f
                    for (change in event.changes) {
                        sumDeltaY += change.scrollDelta.y
                    }
                    if (abs(sumDeltaY) < 0.0001f) continue

                    val canScroll = if (sumDeltaY > 0f) {
                        currentState.canScrollForward
                    } else {
                        currentState.canScrollBackward
                    }
                    if (!canScroll && abs(pendingWheelPx) <= DesktopDragScrollMath.SETTLE_EPSILON_PX) {
                        continue
                    }

                    event.changes.forEach { it.consume() }
                    activeFlingJob?.cancel()
                    activeFlingJob = null

                    val incomingPx = DesktopDragScrollMath.wheelDeltaPx(sumDeltaY, density)
                    pendingWheelPx = DesktopDragScrollMath.accumulateWheelTarget(pendingWheelPx, incomingPx)
                    ensureWheelAnimationRunning()
                }
            }
        }
        .pointerInput(currentState, enabled) {
            val touchSlop = viewConfiguration.touchSlop.coerceAtLeast(6f)
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (down.type != PointerType.Mouse) return@awaitEachGesture
                if (!currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture

                activeFlingJob?.cancel()
                activeFlingJob = null
                wheelAnimationJob?.cancel()
                wheelAnimationJob = null
                pendingWheelPx = 0f

                val pointerId = down.id
                var lastPos = down.position
                var totalDx = 0f
                var totalDy = 0f
                var dragging = false
                var cancelledByHorizontal = false
                val velocityTracker = VelocityTracker()
                velocityTracker.addPosition(down.uptimeMillis, down.position)

                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                    if (!change.pressed) {
                        if (dragging) {
                            change.consume()
                            val rawVelocity = velocityTracker.calculateVelocity().y
                            val flingVelocity = DesktopDragScrollMath.clampFlingVelocity(rawVelocity)
                            if (flingVelocity != 0f) {
                                activeFlingJob = scope.launch {
                                    currentState.scroll {
                                        var previous = 0f
                                        AnimationState(
                                            initialValue = 0f,
                                            initialVelocity = -flingVelocity,
                                        ).animateDecay(exponentialDecay(frictionMultiplier = 1.35f)) {
                                            val delta = value - previous
                                            previous = value
                                            val consumed = scrollBy(delta)
                                            if (abs(delta - consumed) > 0.5f) {
                                                cancelAnimation()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        break
                    }
                    if (!event.buttons.isPrimaryPressed) break

                    val delta = change.position - lastPos
                    lastPos = change.position
                    totalDx += delta.x
                    totalDy += delta.y
                    velocityTracker.addPosition(change.uptimeMillis, change.position)

                    if (!dragging) {
                        if (cancelledByHorizontal) continue
                        if (abs(totalDx) > touchSlop && abs(totalDx) >= abs(totalDy) * DesktopDragScrollMath.AXIS_LOCK_RATIO) {
                            cancelledByHorizontal = true
                            continue
                        }
                        if (DesktopDragScrollMath.shouldStartVerticalDrag(totalDx, totalDy, touchSlop)) {
                            dragging = true
                            change.consume()
                            currentState.dispatchRawDelta(-totalDy)
                        }
                    } else {
                        change.consume()
                        if (delta.y != 0f) {
                            currentState.dispatchRawDelta(-delta.y)
                        }
                    }
                }
            }
        }
}
