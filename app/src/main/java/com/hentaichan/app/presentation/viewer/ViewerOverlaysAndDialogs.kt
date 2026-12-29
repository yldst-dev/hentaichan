package com.hentaichan.app.presentation.viewer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.unit.dp
import com.hentaichan.app.domain.model.ImageScaleMode
import com.hentaichan.app.domain.model.ReaderColorFilter
import com.hentaichan.app.domain.model.ReaderOrientationLock
import com.hentaichan.app.domain.model.ReaderSettings
import com.hentaichan.app.domain.model.ViewerBackground
import com.hentaichan.app.domain.translation.TranslatedBubbleBlock
import com.hentaichan.app.presentation.common.ExpressiveConnectedToggleGroup
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens

internal fun viewerBackgroundColor(background: ViewerBackground): Color = Color(background.colorArgb)

internal fun readerColorFilter(filter: ReaderColorFilter): ColorFilter? = when (filter) {
    ReaderColorFilter.NONE -> null
    ReaderColorFilter.GRAYSCALE -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    ReaderColorFilter.SEPIA -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.96f, 0.05f, 0.0f, 0f, 8f,
                0.03f, 0.90f, 0.0f, 0f, 4f,
                0.0f, 0.02f, 0.78f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
    ReaderColorFilter.INVERT -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ViewerDisplaySheet(
    settings: ReaderSettings,
    isAutoScrolling: Boolean,
    glossaryCount: Int,
    onSelectBackground: (ViewerBackground) -> Unit,
    onSelectColorFilter: (ReaderColorFilter) -> Unit,
    onSetCustomBrightness: (Float) -> Unit,
    onSelectImageScaleMode: (ImageScaleMode) -> Unit,
    onToggleDoublePageLtr: () -> Unit,
    onToggleDoublePageShiftOffset: () -> Unit,
    onSelectOrientationLock: (ReaderOrientationLock) -> Unit,
    onToggleAutoScroll: () -> Unit,
    onSetAutoScrollSpeed: (Int) -> Unit,
    onOpenGlossary: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("화면 · 표시 설정", style = MaterialTheme.typography.titleLarge)

            Text("배경색", style = MaterialTheme.typography.labelLarge)
            ExpressiveConnectedToggleGroup(
                options = ViewerBackground.entries,
                selected = settings.viewerBackground,
                labelProvider = { it.label },
                onSelect = onSelectBackground,
            )

            Text("색상 필터", style = MaterialTheme.typography.labelLarge)
            ExpressiveConnectedToggleGroup(
                options = ReaderColorFilter.entries,
                selected = settings.colorFilter,
                labelProvider = { it.label },
                onSelect = onSelectColorFilter,
            )

            Text("이미지 맞춤", style = MaterialTheme.typography.labelLarge)
            ExpressiveConnectedToggleGroup(
                options = ImageScaleMode.entries,
                selected = settings.imageScaleMode,
                labelProvider = { it.label },
                onSelect = onSelectImageScaleMode,
            )

            Text("화면 회전 고정", style = MaterialTheme.typography.labelLarge)
            ExpressiveConnectedToggleGroup(
                options = ReaderOrientationLock.entries,
                selected = settings.orientationLock,
                labelProvider = { it.label },
                onSelect = onSelectOrientationLock,
            )

            var brightnessSlider by remember(settings.customBrightness) {
                mutableFloatStateOf(if (settings.customBrightness < 0f) 0.5f else settings.customBrightness)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (settings.customBrightness < 0f) "화면 밝기 (시스템)" else "화면 밝기 (${(brightnessSlider * 100).toInt()}%)",
                    style = MaterialTheme.typography.labelLarge,
                )
                if (settings.customBrightness >= 0f) {
                    TextButton(onClick = { onSetCustomBrightness(-1f) }) {
                        Text("시스템으로")
                    }
                }
            }
            Slider(
                value = brightnessSlider,
                onValueChange = {
                    brightnessSlider = it
                    onSetCustomBrightness(it)
                },
                valueRange = 0.05f..1f,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("양면 왼쪽→오른쪽 (LTR)", style = MaterialTheme.typography.bodyMedium)
                    Text("양면 펼침 방향을 왼쪽에서 오른쪽으로 변경합니다.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = settings.doublePageLtr, onCheckedChange = { onToggleDoublePageLtr() })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("양면 표지 오프셋 (+1)", style = MaterialTheme.typography.bodyMedium)
                    Text("첫 페이지부터 두 장씩 묶어 펼칩니다.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = settings.doublePageShiftOffset, onCheckedChange = { onToggleDoublePageShiftOffset() })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("세로 자동 스크롤 (${settings.autoScrollSpeed} px/s)", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = isAutoScrolling, onCheckedChange = { onToggleAutoScroll() })
            }
            Slider(
                value = settings.autoScrollSpeed.toFloat(),
                onValueChange = { onSetAutoScrollSpeed(it.toInt()) },
                valueRange = 40f..360f,
            )

            FilledTonalButton(
                onClick = {
                    onDismiss()
                    onOpenGlossary()
                },
                shape = ExpressiveShapeTokens.Pill,
                elevation = ShadowlessDefaults.buttonElevation(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("작품 번역 용어집 관리 (${glossaryCount}개)")
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
internal fun BubbleEditDialog(
    block: TranslatedBubbleBlock,
    isRetranslating: Boolean,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
    onRetranslate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var editedText by remember(block) { mutableStateOf(block.translatedText) }
    var retranslateHint by remember(block) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isRetranslating) onDismiss() },
        title = { Text("말풍선 #${block.id} 번역 편집") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (block.originalText.isNotBlank()) {
                    Text(
                        text = "원문: ${block.originalText}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    label = { Text("번역문") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = retranslateHint,
                    onValueChange = { retranslateHint = it },
                    label = { Text("재번역 지침 (선택)") },
                    placeholder = { Text("예: 반말로 자연스럽게") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isRetranslating) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.height(18.dp))
                        Text("말풍선 재번역 중...", style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { onRetranslate(retranslateHint) },
                            shape = ExpressiveShapeTokens.Pill,
                            elevation = ShadowlessDefaults.buttonElevation(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("이 말풍선 재번역")
                        }
                        OutlinedButton(
                            onClick = onDelete,
                            shape = ExpressiveShapeTokens.Pill,
                        ) {
                            Text("숨기기")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(editedText) },
                enabled = !isRetranslating,
                shape = ExpressiveShapeTokens.Pill,
                elevation = ShadowlessDefaults.buttonElevation(),
            ) {
                Text("저장")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isRetranslating) {
                Text("취소")
            }
        },
    )
}

@Composable
internal fun GalleryGlossaryDialog(
    initialEntries: Map<String, String>,
    onSave: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val entries = remember(initialEntries) {
        mutableStateMapOf<String, String>().apply { putAll(initialEntries) }
    }
    var sourceInput by remember { mutableStateOf("") }
    var targetInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("작품 번역 용어집") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "인명·고유명사를 지정해 두면 번역 시 모든 페이지에서 같은 표기로 고정됩니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = sourceInput,
                        onValueChange = { sourceInput = it },
                        label = { Text("원문") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = targetInput,
                        onValueChange = { targetInput = it },
                        label = { Text("한국어") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            val k = sourceInput.trim()
                            val v = targetInput.trim()
                            if (k.isNotEmpty() && v.isNotEmpty()) {
                                entries[k] = v
                                sourceInput = ""
                                targetInput = ""
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "추가")
                    }
                }
                if (entries.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(entries.entries.toList(), key = { it.key }) { (k, v) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("$k → $v", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                IconButton(onClick = { entries.remove(k) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "삭제")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(entries.toMap()) },
                shape = ExpressiveShapeTokens.Pill,
                elevation = ShadowlessDefaults.buttonElevation(),
            ) {
                Text("저장")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기")
            }
        },
    )
}

@Composable
internal fun EndOfGalleryDialog(
    title: String,
    onRestart: () -> Unit,
    onCloseViewer: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("마지막 페이지입니다") },
        text = {
            Text(
                text = "'$title' 열람을 마쳤습니다.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onCloseViewer,
                shape = ExpressiveShapeTokens.Pill,
                elevation = ShadowlessDefaults.buttonElevation(),
            ) {
                Text("작품 나가기")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onRestart) { Text("처음으로") }
                TextButton(onClick = onDismiss) { Text("계속 보기") }
            }
        },
    )
}
