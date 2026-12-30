package com.hentaichan.desktop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.platform.AppShortcutEvent
import java.awt.Cursor
import java.awt.Frame
import java.awt.MouseInfo
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.Window
import javax.swing.SwingUtilities
import kotlin.math.abs

internal val WINDOWS_TITLE_BAR_HEIGHT = 36.dp
private val CAPTION_BUTTON_WIDTH = 46.dp
private val CAPTION_GROUP_WIDTH = CAPTION_BUTTON_WIDTH * 3
private val CLOSE_HOVER_RED = Color(0xFFC42B1C)

internal enum class WindowsResizeEdge(val cursorType: Int) {
    N(Cursor.N_RESIZE_CURSOR),
    S(Cursor.S_RESIZE_CURSOR),
    E(Cursor.E_RESIZE_CURSOR),
    W(Cursor.W_RESIZE_CURSOR),
    NE(Cursor.NE_RESIZE_CURSOR),
    NW(Cursor.NW_RESIZE_CURSOR),
    SE(Cursor.SE_RESIZE_CURSOR),
    SW(Cursor.SW_RESIZE_CURSOR),
}

internal data class IntRectBounds(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

internal object WindowsResizeBoundsCalculator {
    fun compute(
        start: IntRectBounds,
        dx: Int,
        dy: Int,
        edge: WindowsResizeEdge,
        minWidth: Int,
        minHeight: Int,
    ): IntRectBounds {
        val safeMinW = minWidth.coerceAtLeast(1)
        val safeMinH = minHeight.coerceAtLeast(1)
        val startRight = start.x + start.width
        val startBottom = start.y + start.height

        var left = start.x
        var top = start.y
        var right = startRight
        var bottom = startBottom

        if (edge == WindowsResizeEdge.W || edge == WindowsResizeEdge.NW || edge == WindowsResizeEdge.SW) {
            left = (start.x + dx).coerceAtMost(startRight - safeMinW)
        }
        if (edge == WindowsResizeEdge.E || edge == WindowsResizeEdge.NE || edge == WindowsResizeEdge.SE) {
            right = (startRight + dx).coerceAtLeast(start.x + safeMinW)
        }
        if (edge == WindowsResizeEdge.N || edge == WindowsResizeEdge.NW || edge == WindowsResizeEdge.NE) {
            top = (start.y + dy).coerceAtMost(startBottom - safeMinH)
        }
        if (edge == WindowsResizeEdge.S || edge == WindowsResizeEdge.SW || edge == WindowsResizeEdge.SE) {
            bottom = (startBottom + dy).coerceAtLeast(start.y + safeMinH)
        }

        return IntRectBounds(
            x = left,
            y = top,
            width = (right - left).coerceAtLeast(safeMinW),
            height = (bottom - top).coerceAtLeast(safeMinH),
        )
    }
}

internal object WindowsDwmBridge {
    private const val DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1 = 19
    private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
    private const val DWMWA_WINDOW_CORNER_PREFERENCE = 33
    private const val DWMWA_BORDER_COLOR = 34
    private const val DWMWCP_DONOTROUND = 1
    private const val DWMWCP_ROUND = 2

    fun applyWindowStyle(
        window: Window,
        darkMode: Boolean,
        roundedCorners: Boolean,
        borderColorRgb: Int,
    ) {
        if (!window.isDisplayable) return
        runCatching {
            val nativeClass = Class.forName("com.sun.jna.Native")
            val intByRefClass = Class.forName("com.sun.jna.ptr.IntByReference")
            val nativeLibraryClass = Class.forName("com.sun.jna.NativeLibrary")
            val functionClass = Class.forName("com.sun.jna.Function")

            val hwndPointer = runCatching {
                nativeClass.getMethod("getWindowPointer", Window::class.java).invoke(null, window)
            }.getOrNull() ?: nativeClass.getMethod("getComponentPointer", java.awt.Component::class.java)
                .invoke(null, window) ?: return
            val getInstance = nativeLibraryClass.getMethod("getInstance", String::class.java)
            val dwmapi = getInstance.invoke(null, "dwmapi") ?: return
            val getFunction = nativeLibraryClass.getMethod("getFunction", String::class.java)
            val setAttr = getFunction.invoke(dwmapi, "DwmSetWindowAttribute") ?: return
            val invokeInt = functionClass.getMethod("invokeInt", Array<Any>::class.java)
            val intByRefCtor = intByRefClass.getConstructor(Int::class.javaPrimitiveType)
            val getPointer = intByRefClass.getMethod("getPointer")

            fun setIntAttribute(attribute: Int, value: Int) {
                val ref = intByRefCtor.newInstance(value)
                val valPtr = getPointer.invoke(ref)
                val args: Array<Any> = arrayOf(hwndPointer, attribute, valPtr, 4)
                invokeInt.invoke(setAttr, args)
            }

            val darkFlag = if (darkMode) 1 else 0
            setIntAttribute(DWMWA_USE_IMMERSIVE_DARK_MODE, darkFlag)
            setIntAttribute(DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1, darkFlag)
            setIntAttribute(DWMWA_WINDOW_CORNER_PREFERENCE, if (roundedCorners) DWMWCP_ROUND else DWMWCP_DONOTROUND)
            setIntAttribute(DWMWA_BORDER_COLOR, rgbToColorRef(borderColorRgb))
        }
    }

    internal fun rgbToColorRef(rgb: Int): Int {
        val r = (rgb shr 16) and 0xFF
        val g = (rgb shr 8) and 0xFF
        val b = rgb and 0xFF
        return (b shl 16) or (g shl 8) or r
    }
}

internal fun syncWindowsMaximizedBounds(window: Frame) {
    runCatching {
        val gc = window.graphicsConfiguration ?: return
        val bounds = gc.bounds
        val insets = Toolkit.getDefaultToolkit().getScreenInsets(gc)
        val width = (bounds.width - insets.left - insets.right).coerceAtLeast(320)
        val height = (bounds.height - insets.top - insets.bottom).coerceAtLeast(240)
        window.maximizedBounds = Rectangle(
            bounds.x + insets.left,
            bounds.y + insets.top,
            width,
            height,
        )
    }
}

@Composable
internal fun FrameWindowScope.WindowsUnifiedTitleBar(
    windowIcon: Painter?,
    isMaximized: Boolean,
    isDarkTheme: Boolean,
    forceLightContent: Boolean,
    isLocked: Boolean,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
    onShortcut: (AppShortcutEvent) -> Unit,
    onToggleDarkLightTheme: () -> Unit,
    onCheckUpdates: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }

    val iconTint = if (forceLightContent) Color(0xFFECECF2) else MaterialTheme.colorScheme.onSurface
    val mutedTint = if (forceLightContent) Color(0xFFB8B8C4) else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(WINDOWS_TITLE_BAR_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.padding(start = 10.dp)) {
            Row(
                modifier = Modifier
                    .height(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !isLocked) { menuExpanded = true }
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (windowIcon != null) {
                    Image(
                        painter = windowIcon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = "HentaiChan",
                    style = MaterialTheme.typography.labelMedium,
                    color = mutedTint,
                    maxLines = 1,
                )
                if (!isLocked) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "메뉴 열기",
                        tint = mutedTint,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            DropdownMenu(
                expanded = menuExpanded && !isLocked,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text("탐색 (Ctrl+1)") },
                    onClick = {
                        menuExpanded = false
                        onShortcut(AppShortcutEvent.SelectTab(0))
                    },
                )
                DropdownMenuItem(
                    text = { Text("라이브러리 (Ctrl+2)") },
                    onClick = {
                        menuExpanded = false
                        onShortcut(AppShortcutEvent.SelectTab(1))
                    },
                )
                DropdownMenuItem(
                    text = { Text("설정 (Ctrl+,)") },
                    onClick = {
                        menuExpanded = false
                        onShortcut(AppShortcutEvent.SelectTab(2))
                    },
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("검색 (Ctrl+F)") },
                    onClick = {
                        menuExpanded = false
                        onShortcut(AppShortcutEvent.FocusSearch)
                    },
                )
                DropdownMenuItem(
                    text = { Text("필터 및 정렬 (Ctrl+K)") },
                    onClick = {
                        menuExpanded = false
                        onShortcut(AppShortcutEvent.OpenFilterSheet)
                    },
                )
                DropdownMenuItem(
                    text = { Text("새로고침 (Ctrl+R)") },
                    onClick = {
                        menuExpanded = false
                        onShortcut(AppShortcutEvent.Refresh)
                    },
                )
                DropdownMenuItem(
                    text = { Text(if (isDarkTheme) "라이트 모드로 전환" else "다크 모드로 전환") },
                    onClick = {
                        menuExpanded = false
                        onToggleDarkLightTheme()
                    },
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("전체 화면 전환 (F11)") },
                    onClick = {
                        menuExpanded = false
                        onShortcut(AppShortcutEvent.ToggleFullscreen)
                    },
                )
                DropdownMenuItem(
                    text = { Text("읽기 모드: 세로 스크롤") },
                    onClick = {
                        menuExpanded = false
                        onShortcut(AppShortcutEvent.ViewerSelectReadMode(ReadMode.VERTICAL))
                    },
                )
                DropdownMenuItem(
                    text = { Text("키보드 단축키 (F1)") },
                    onClick = {
                        menuExpanded = false
                        onShortcut(AppShortcutEvent.OpenShortcutHelp)
                    },
                )
                DropdownMenuItem(
                    text = { Text("업데이트 확인") },
                    onClick = {
                        menuExpanded = false
                        onCheckUpdates()
                    },
                )
            }
        }

        val doubleClickModifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .pointerInput(isMaximized) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press && event.buttons.isPrimaryPressed) {
                            val pos = event.changes.firstOrNull()?.position ?: continue
                            val now = System.currentTimeMillis()
                            val dt = now - lastTapTimeMs
                            val dist = abs(pos.x - lastTapPos.x) + abs(pos.y - lastTapPos.y)
                            if (dt in 1L..350L && dist < 12f) {
                                lastTapTimeMs = 0L
                                onToggleMaximize()
                            } else {
                                lastTapTimeMs = now
                                lastTapPos = pos
                            }
                        }
                    }
                }
            }

        if (isMaximized) {
            Box(modifier = doubleClickModifier)
        } else {
            WindowDraggableArea(modifier = doubleClickModifier) {
                Spacer(Modifier.fillMaxSize())
            }
        }

        Row(
            modifier = Modifier.fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WindowsCaptionButton(
                hoverBackground = iconTint.copy(alpha = 0.08f),
                onClick = onMinimize,
            ) {
                Canvas(modifier = Modifier.size(10.dp)) {
                    val y = size.height * 0.52f
                    drawLine(
                        color = iconTint,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.15.dp.toPx(),
                        cap = StrokeCap.Square,
                    )
                }
            }

            WindowsCaptionButton(
                hoverBackground = iconTint.copy(alpha = 0.08f),
                onClick = onToggleMaximize,
            ) {
                Canvas(modifier = Modifier.size(10.dp)) {
                    val stroke = Stroke(width = 1.1.dp.toPx())
                    if (isMaximized) {
                        val boxSize = size.width * 0.78f
                        val offset = size.width - boxSize
                        drawRect(
                            color = iconTint,
                            topLeft = Offset(0f, offset),
                            size = Size(boxSize, boxSize),
                            style = stroke,
                        )
                        drawLine(
                            color = iconTint,
                            start = Offset(offset, offset),
                            end = Offset(offset, 0f),
                            strokeWidth = stroke.width,
                        )
                        drawLine(
                            color = iconTint,
                            start = Offset(offset, 0f),
                            end = Offset(size.width, 0f),
                            strokeWidth = stroke.width,
                        )
                        drawLine(
                            color = iconTint,
                            start = Offset(size.width, 0f),
                            end = Offset(size.width, boxSize),
                            strokeWidth = stroke.width,
                        )
                        drawLine(
                            color = iconTint,
                            start = Offset(size.width, boxSize),
                            end = Offset(boxSize, boxSize),
                            strokeWidth = stroke.width,
                        )
                    } else {
                        drawRect(
                            color = iconTint,
                            topLeft = Offset(0.5f, 0.5f),
                            size = Size(size.width - 1f, size.height - 1f),
                            style = stroke,
                        )
                    }
                }
            }

            WindowsCaptionButton(
                hoverBackground = CLOSE_HOVER_RED,
                onClick = onClose,
            ) { hovered ->
                val closeColor = if (hovered) Color.White else iconTint
                Canvas(modifier = Modifier.size(10.dp)) {
                    val sw = 1.15.dp.toPx()
                    drawLine(
                        color = closeColor,
                        start = Offset(0.5f, 0.5f),
                        end = Offset(size.width - 0.5f, size.height - 0.5f),
                        strokeWidth = sw,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = closeColor,
                        start = Offset(size.width - 0.5f, 0.5f),
                        end = Offset(0.5f, size.height - 0.5f),
                        strokeWidth = sw,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

@Composable
private fun WindowsCaptionButton(
    hoverBackground: Color,
    onClick: () -> Unit,
    content: @Composable (hovered: Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val backgroundColor by animateColorAsState(
        targetValue = if (isHovered) hoverBackground else Color.Transparent,
        animationSpec = tween(durationMillis = 110),
        label = "captionButtonBg",
    )

    Box(
        modifier = Modifier
            .width(CAPTION_BUTTON_WIDTH)
            .fillMaxHeight()
            .background(backgroundColor)
            .hoverable(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content(isHovered)
    }
}

@Composable
internal fun BoxScope.WindowsFloatingBorderAndResizeHandles(
    window: Frame,
    minWidthPx: Int,
    minHeightPx: Int,
) {
    val edgeThickness = 5.dp
    val cornerSize = 10.dp

    Box(
        modifier = Modifier
            .matchParentSize()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            ),
    )

    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .fillMaxWidth()
            .padding(start = cornerSize, end = CAPTION_GROUP_WIDTH + 4.dp)
            .height(edgeThickness)
            .windowsResizeHandle(window, WindowsResizeEdge.N, minWidthPx, minHeightPx),
    )
    Box(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .padding(horizontal = cornerSize)
            .height(edgeThickness)
            .windowsResizeHandle(window, WindowsResizeEdge.S, minWidthPx, minHeightPx),
    )
    Box(
        modifier = Modifier
            .align(Alignment.CenterStart)
            .fillMaxHeight()
            .padding(vertical = cornerSize)
            .width(edgeThickness)
            .windowsResizeHandle(window, WindowsResizeEdge.W, minWidthPx, minHeightPx),
    )
    Box(
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(top = WINDOWS_TITLE_BAR_HEIGHT, bottom = cornerSize)
            .width(edgeThickness)
            .windowsResizeHandle(window, WindowsResizeEdge.E, minWidthPx, minHeightPx),
    )
    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .size(cornerSize)
            .windowsResizeHandle(window, WindowsResizeEdge.NW, minWidthPx, minHeightPx),
    )
    Box(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .size(cornerSize)
            .windowsResizeHandle(window, WindowsResizeEdge.SW, minWidthPx, minHeightPx),
    )
    Box(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .size(cornerSize)
            .windowsResizeHandle(window, WindowsResizeEdge.SE, minWidthPx, minHeightPx),
    )
}

private fun Modifier.windowsResizeHandle(
    window: Frame,
    edge: WindowsResizeEdge,
    minWidthPx: Int,
    minHeightPx: Int,
): Modifier = this
    .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(edge.cursorType)))
    .pointerInput(window, edge, minWidthPx, minHeightPx) {
        awaitPointerEventScope {
            while (true) {
                val press = awaitPointerEvent(pass = PointerEventPass.Initial)
                if (press.type != PointerEventType.Press || !press.buttons.isPrimaryPressed) continue
                val startPointer = MouseInfo.getPointerInfo()?.location ?: continue
                val startBounds = IntRectBounds(window.x, window.y, window.width, window.height)
                press.changes.forEach { it.consume() }

                while (true) {
                    val move = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val stillPressed = move.changes.any { it.pressed }
                    if (!stillPressed) break
                    val currentPointer = MouseInfo.getPointerInfo()?.location ?: continue
                    val dx = currentPointer.x - startPointer.x
                    val dy = currentPointer.y - startPointer.y
                    val next = WindowsResizeBoundsCalculator.compute(
                        start = startBounds,
                        dx = dx,
                        dy = dy,
                        edge = edge,
                        minWidth = minWidthPx,
                        minHeight = minHeightPx,
                    )
                    SwingUtilities.invokeLater {
                        window.setBounds(next.x, next.y, next.width, next.height)
                    }
                    move.changes.forEach { it.consume() }
                }
            }
        }
    }
