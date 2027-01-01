package com.hentaichan.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import java.awt.Component
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import java.awt.Window
import java.awt.event.MouseEvent
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.math.roundToInt

internal object WindowDragGestureMath {
    const val DOUBLE_CLICK_MAX_MS: Long = 350L
    const val DOUBLE_CLICK_MAX_DISTANCE_PX: Float = 12f
    const val DRAG_SLOP_PX: Float = 2f

    fun isDoubleClick(
        prevTimeMs: Long,
        nowMs: Long,
        prevX: Float,
        prevY: Float,
        nowX: Float,
        nowY: Float,
    ): Boolean {
        if (prevTimeMs <= 0L) return false
        val dt = nowMs - prevTimeMs
        val dist = abs(nowX - prevX) + abs(nowY - prevY)
        return dt in 1L..DOUBLE_CLICK_MAX_MS && dist < DOUBLE_CLICK_MAX_DISTANCE_PX
    }

    fun exceededDragThreshold(
        startX: Float,
        startY: Float,
        currentX: Float,
        currentY: Float,
    ): Boolean {
        return abs(currentX - startX) + abs(currentY - startY) >= DRAG_SLOP_PX
    }

    fun toCocoaWindowPoint(
        xInWindow: Int,
        yInWindow: Int,
        windowWidth: Int,
        windowHeight: Int,
    ): Pair<Double, Double> {
        val safeW = windowWidth.coerceAtLeast(1)
        val safeH = windowHeight.coerceAtLeast(1)
        val clampedX = xInWindow.coerceIn(0, safeW)
        val clampedY = yInWindow.coerceIn(0, safeH)
        return clampedX.toDouble() to (safeH - clampedY).toDouble()
    }

    fun packScreenLParam(screenX: Int, screenY: Int): Long {
        return ((screenY and 0xFFFF).toLong() shl 16) or (screenX and 0xFFFF).toLong()
    }
}

internal class WindowsMonitorChangeTracker {
    private var lastKey: String? = null

    fun shouldSync(deviceId: String?, bounds: Rectangle?): Boolean {
        val key = "${deviceId.orEmpty()}:${bounds?.x}:${bounds?.y}:${bounds?.width}:${bounds?.height}"
        if (key == lastKey) return false
        lastKey = key
        return true
    }
}

internal object MacOsWindowDragBridge {
    private const val NS_EVENT_TYPE_LEFT_MOUSE_DOWN = 1L

    private data class PendingMacDrag(
        val cocoaX: Double,
        val cocoaY: Double,
        val releaseTarget: Component?,
        val releaseX: Int,
        val releaseY: Int,
    )

    private class NativeState {
        val pointerClass: Class<*> = Class.forName("com.sun.jna.Pointer")
        private val nativeLibraryClass: Class<*> = Class.forName("com.sun.jna.NativeLibrary")
        private val functionClass: Class<*> = Class.forName("com.sun.jna.Function")
        private val callbackProxyClass: Class<*> = Class.forName("com.sun.jna.CallbackProxy")

        private val pointerCtor = pointerClass.getConstructor(Long::class.javaPrimitiveType)
        private val pointerNativeValue = pointerClass.getMethod("nativeValue", pointerClass)
        private val fnInvoke = functionClass.getMethod("invoke", Class::class.java, Array<Any>::class.java)
        private val fnInvokeVoid = functionClass.getMethod("invokeVoid", Array<Any>::class.java)

        private val getInstance = nativeLibraryClass.getMethod("getInstance", String::class.java)
        private val getFunction = nativeLibraryClass.getMethod("getFunction", String::class.java)
        private val getGlobalVar = nativeLibraryClass.getMethod("getGlobalVariableAddress", String::class.java)

        private val objcLib = getInstance.invoke(null, "objc")
        private val sysLib = getInstance.invoke(null, "System")
        private val fnGetClass = getFunction.invoke(objcLib, "objc_getClass")
        private val fnSelRegisterName = getFunction.invoke(objcLib, "sel_registerName")
        private val fnMsgSend = getFunction.invoke(objcLib, "objc_msgSend")
        private val fnDispatchAsyncF = getFunction.invoke(sysLib, "dispatch_async_f")
        private val mainQueue = getGlobalVar.invoke(sysLib, "_dispatch_main_q")

        private val clsNSEvent = objcClass("NSEvent")
        private val clsNSApplication = objcClass("NSApplication")
        private val clsNSProcessInfo = objcClass("NSProcessInfo")

        private val selSharedApplication = selector("sharedApplication")
        private val selCurrentEvent = selector("currentEvent")
        private val selPressedMouseButtons = selector("pressedMouseButtons")
        private val selWindowNumber = selector("windowNumber")
        private val selType = selector("type")
        private val selProcessInfo = selector("processInfo")
        private val selSystemUptime = selector("systemUptime")
        private val selMouseEventWithType = selector(
            "mouseEventWithType:location:modifierFlags:timestamp:windowNumber:context:eventNumber:clickCount:pressure:",
        )
        private val selPerformWindowDragWithEvent = selector("performWindowDragWithEvent:")
        private val selPerformZoom = selector("performZoom:")

        val pendingDrag = AtomicReference<PendingMacDrag?>(null)

        private val dragCallback: Any = createDispatchCallback("MacOsWindowDragCallback") { nsWin ->
            handleDrag(nsWin)
        }

        private val zoomCallback: Any = createDispatchCallback("MacOsWindowZoomCallback") { nsWin ->
            runCatching {
                if (isNonNullPointer(nsWin)) {
                    invokeVoid(nsWin, selPerformZoom, null)
                }
            }
        }

        fun dispatchDrag(handle: Long, drag: PendingMacDrag) {
            pendingDrag.set(drag)
            val nsWinPtr = pointerCtor.newInstance(handle)
            val args: Array<Any?> = arrayOf(mainQueue, nsWinPtr, dragCallback)
            fnInvokeVoid.invoke(fnDispatchAsyncF, args)
        }

        fun dispatchZoom(handle: Long) {
            val nsWinPtr = pointerCtor.newInstance(handle)
            val args: Array<Any?> = arrayOf(mainQueue, nsWinPtr, zoomCallback)
            fnInvokeVoid.invoke(fnDispatchAsyncF, args)
        }

        private fun handleDrag(nsWin: Any?) {
            val drag = pendingDrag.getAndSet(null) ?: return
            if (!isNonNullPointer(nsWin)) return
            runCatching {
                val pressed = invokeLong(clsNSEvent, selPressedMouseButtons)
                if ((pressed and 1L) == 0L) return@runCatching

                val winNum = invokeLong(nsWin, selWindowNumber)
                val nsApp = invokePointer(clsNSApplication, selSharedApplication)
                val curEvt = if (isNonNullPointer(nsApp)) invokePointer(nsApp, selCurrentEvent) else null
                val reuseCurrent = isNonNullPointer(curEvt) &&
                    invokeLong(curEvt, selType) == NS_EVENT_TYPE_LEFT_MOUSE_DOWN &&
                    invokeLong(curEvt, selWindowNumber) == winNum

                val dragEvent = if (reuseCurrent) {
                    curEvt
                } else {
                    val processInfo = invokePointer(clsNSProcessInfo, selProcessInfo)
                    val uptime = if (isNonNullPointer(processInfo)) {
                        invokeDouble(processInfo, selSystemUptime)
                    } else {
                        0.0
                    }
                    val createArgs: Array<Any?> = arrayOf(
                        clsNSEvent,
                        selMouseEventWithType,
                        NS_EVENT_TYPE_LEFT_MOUSE_DOWN,
                        drag.cocoaX,
                        drag.cocoaY,
                        0L,
                        uptime,
                        winNum,
                        null,
                        0L,
                        1L,
                        1.0f,
                    )
                    fnInvoke.invoke(fnMsgSend, pointerClass, createArgs)
                }

                if (isNonNullPointer(dragEvent)) {
                    invokeVoid(nsWin, selPerformWindowDragWithEvent, dragEvent)
                }
            }
            dispatchSyntheticMouseRelease(drag.releaseTarget, drag.releaseX, drag.releaseY)
        }

        private fun objcClass(name: String): Any? {
            val args: Array<Any?> = arrayOf(name)
            return fnInvoke.invoke(fnGetClass, pointerClass, args)
        }

        private fun selector(name: String): Any? {
            val args: Array<Any?> = arrayOf(name)
            return fnInvoke.invoke(fnSelRegisterName, pointerClass, args)
        }

        private fun invokePointer(receiver: Any?, selector: Any?): Any? {
            val args: Array<Any?> = arrayOf(receiver, selector)
            return fnInvoke.invoke(fnMsgSend, pointerClass, args)
        }

        private fun invokeLong(receiver: Any?, selector: Any?): Long {
            val args: Array<Any?> = arrayOf(receiver, selector)
            return (fnInvoke.invoke(fnMsgSend, java.lang.Long::class.java, args) as Number).toLong()
        }

        private fun invokeDouble(receiver: Any?, selector: Any?): Double {
            val args: Array<Any?> = arrayOf(receiver, selector)
            return (fnInvoke.invoke(fnMsgSend, java.lang.Double::class.java, args) as Number).toDouble()
        }

        private fun invokeVoid(receiver: Any?, selector: Any?, arg: Any?) {
            val args: Array<Any?> = arrayOf(receiver, selector, arg)
            fnInvokeVoid.invoke(fnMsgSend, args)
        }

        private fun isNonNullPointer(ptr: Any?): Boolean {
            if (ptr == null) return false
            return (pointerNativeValue.invoke(null, ptr) as Number).toLong() != 0L
        }

        private fun createDispatchCallback(label: String, action: (Any?) -> Unit): Any {
            return Proxy.newProxyInstance(
                callbackProxyClass.classLoader,
                arrayOf(callbackProxyClass),
            ) { proxy, method, args ->
                when (method.name) {
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === args?.getOrNull(0)
                    "toString" -> label
                    "getParameterTypes" -> arrayOf(pointerClass)
                    "getReturnType" -> Void.TYPE
                    "callback" -> {
                        val callbackArgs = args?.getOrNull(0) as? Array<*>
                        action(callbackArgs?.getOrNull(0))
                        null
                    }
                    else -> null
                }
            }
        }
    }

    private val nativeState: NativeState? by lazy {
        runCatching { NativeState() }.getOrNull()
    }

    fun startWindowDrag(
        window: Window,
        cocoaX: Double,
        cocoaY: Double,
        releaseTarget: Component?,
        releaseX: Int,
        releaseY: Int,
    ): Boolean {
        if (!window.isDisplayable) return false
        val handle = (window as? ComposeWindow)?.windowHandle ?: 0L
        if (handle == 0L) return false
        val state = nativeState ?: return false
        return runCatching {
            state.dispatchDrag(
                handle = handle,
                drag = PendingMacDrag(
                    cocoaX = cocoaX,
                    cocoaY = cocoaY,
                    releaseTarget = releaseTarget,
                    releaseX = releaseX,
                    releaseY = releaseY,
                ),
            )
            true
        }.getOrDefault(false)
    }

    fun performZoom(window: Window): Boolean {
        if (!window.isDisplayable) return false
        val handle = (window as? ComposeWindow)?.windowHandle ?: 0L
        if (handle == 0L) return false
        val state = nativeState ?: return false
        return runCatching {
            state.dispatchZoom(handle)
            true
        }.getOrDefault(false)
    }
}

internal object WindowsWindowDragBridge {
    private const val WM_SYSCOMMAND = 0x0112
    private const val SC_MOVE_CAPTION = 0xF012L

    private class NativeState {
        private val nativeClass: Class<*> = Class.forName("com.sun.jna.Native")
        private val nativeLibraryClass: Class<*> = Class.forName("com.sun.jna.NativeLibrary")
        private val functionClass: Class<*> = Class.forName("com.sun.jna.Function")

        private val getWindowPointer = runCatching {
            nativeClass.getMethod("getWindowPointer", Window::class.java)
        }.getOrNull()
        private val getComponentPointer = nativeClass.getMethod("getComponentPointer", Component::class.java)

        private val user32 = nativeLibraryClass.getMethod("getInstance", String::class.java)
            .invoke(null, "user32")
        private val getFunction = nativeLibraryClass.getMethod("getFunction", String::class.java)
        private val fnReleaseCapture = getFunction.invoke(user32, "ReleaseCapture")
        private val fnPostMessageW = getFunction.invoke(user32, "PostMessageW")
        private val fnInvokeVoid = functionClass.getMethod("invokeVoid", Array<Any>::class.java)
        private val fnInvokeInt = functionClass.getMethod("invokeInt", Array<Any>::class.java)

        private val wParamCtor = runCatching {
            Class.forName("com.sun.jna.platform.win32.WinDef\$WPARAM")
                .getConstructor(Long::class.javaPrimitiveType)
        }.getOrNull()
        private val lParamCtor = runCatching {
            Class.forName("com.sun.jna.platform.win32.WinDef\$LPARAM")
                .getConstructor(Long::class.javaPrimitiveType)
        }.getOrNull()

        fun startDrag(window: Window): Boolean {
            val hwndPointer = runCatching {
                getWindowPointer?.invoke(null, window)
            }.getOrNull() ?: getComponentPointer.invoke(null, window) ?: return false

            fnInvokeVoid.invoke(fnReleaseCapture, emptyArray<Any>())
            val wParam: Any = wParamCtor?.newInstance(SC_MOVE_CAPTION) ?: SC_MOVE_CAPTION
            val lParam: Any = lParamCtor?.newInstance(0L) ?: 0L
            val args: Array<Any> = arrayOf(hwndPointer, WM_SYSCOMMAND, wParam, lParam)
            val result = fnInvokeInt.invoke(fnPostMessageW, args) as Int
            return result != 0
        }
    }

    private val nativeState: NativeState? by lazy {
        runCatching { NativeState() }.getOrNull()
    }

    fun startWindowDrag(
        window: Window,
        releaseTarget: Component?,
        releaseX: Int,
        releaseY: Int,
    ): Boolean {
        if (!window.isDisplayable) return false
        val state = nativeState ?: return false
        val started = runCatching { state.startDrag(window) }.getOrDefault(false)
        if (started) {
            dispatchSyntheticMouseRelease(releaseTarget, releaseX, releaseY)
        }
        return started
    }
}

private fun dispatchSyntheticMouseRelease(
    target: Component?,
    x: Int,
    y: Int,
) {
    target ?: return
    SwingUtilities.invokeLater {
        if (target.isDisplayable) {
            target.dispatchEvent(
                MouseEvent(
                    target,
                    MouseEvent.MOUSE_RELEASED,
                    System.currentTimeMillis(),
                    0,
                    x,
                    y,
                    1,
                    false,
                    MouseEvent.BUTTON1,
                ),
            )
        }
    }
}

@Composable
internal fun NativeWindowDragArea(
    window: Window,
    isMacOs: Boolean,
    isWindows: Boolean,
    dragEnabled: Boolean = true,
    onDoubleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val currentDragEnabled by rememberUpdatedState(dragEnabled)
    val currentOnDoubleClick by rememberUpdatedState(onDoubleClick)

    Box(
        modifier = modifier.pointerInput(window, isMacOs, isWindows) {
            var lastTapTimeMs = 0L
            var lastTapPos = Offset.Zero

            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    if (event.type != PointerEventType.Press || !event.buttons.isPrimaryPressed) continue
                    val pressChange = event.changes.firstOrNull { it.pressed } ?: continue
                    val pressPos = pressChange.position
                    val nativePress = event.nativeEvent as? MouseEvent
                    val releaseTarget = nativePress?.component
                    val releaseX = nativePress?.x ?: 0
                    val releaseY = nativePress?.y ?: 0
                    val windowPoint = if (nativePress != null && nativePress.component != null) {
                        SwingUtilities.convertPoint(nativePress.component, nativePress.x, nativePress.y, window)
                    } else {
                        Point((pressPos.x / density).roundToInt(), (pressPos.y / density).roundToInt())
                    }

                    val nowMs = System.currentTimeMillis()
                    if (WindowDragGestureMath.isDoubleClick(
                            prevTimeMs = lastTapTimeMs,
                            nowMs = nowMs,
                            prevX = lastTapPos.x,
                            prevY = lastTapPos.y,
                            nowX = pressPos.x,
                            nowY = pressPos.y,
                        )
                    ) {
                        lastTapTimeMs = 0L
                        pressChange.consume()
                        currentOnDoubleClick?.invoke()
                        continue
                    }

                    lastTapTimeMs = nowMs
                    lastTapPos = pressPos
                    if (!currentDragEnabled) continue

                    val dragStartMouse = runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull()
                    val dragStartWindowLoc = window.location
                    var fallbackActive = false

                    while (true) {
                        val moveEvent = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val change = moveEvent.changes.firstOrNull { it.id == pressChange.id } ?: break
                        if (!change.pressed || !moveEvent.buttons.isPrimaryPressed) break

                        if (!fallbackActive) {
                            if (!WindowDragGestureMath.exceededDragThreshold(
                                    startX = pressPos.x,
                                    startY = pressPos.y,
                                    currentX = change.position.x,
                                    currentY = change.position.y,
                                )
                            ) {
                                continue
                            }

                            val startedNative = when {
                                isMacOs -> {
                                    val (cocoaX, cocoaY) = WindowDragGestureMath.toCocoaWindowPoint(
                                        xInWindow = windowPoint.x,
                                        yInWindow = windowPoint.y,
                                        windowWidth = window.width,
                                        windowHeight = window.height,
                                    )
                                    MacOsWindowDragBridge.startWindowDrag(
                                        window = window,
                                        cocoaX = cocoaX,
                                        cocoaY = cocoaY,
                                        releaseTarget = releaseTarget,
                                        releaseX = releaseX,
                                        releaseY = releaseY,
                                    )
                                }
                                isWindows -> WindowsWindowDragBridge.startWindowDrag(
                                    window = window,
                                    releaseTarget = releaseTarget,
                                    releaseX = releaseX,
                                    releaseY = releaseY,
                                )
                                else -> false
                            }
                            if (startedNative) {
                                change.consume()
                                lastTapTimeMs = 0L
                                break
                            }
                            fallbackActive = true
                            lastTapTimeMs = 0L
                        }

                        if (dragStartMouse != null) {
                            val currentMouse = runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull()
                            if (currentMouse != null) {
                                change.consume()
                                window.setLocation(
                                    dragStartWindowLoc.x + (currentMouse.x - dragStartMouse.x),
                                    dragStartWindowLoc.y + (currentMouse.y - dragStartMouse.y),
                                )
                            }
                        }
                    }
                }
            }
        },
        content = content,
    )
}
