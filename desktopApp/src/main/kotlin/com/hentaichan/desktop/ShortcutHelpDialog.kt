package com.hentaichan.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hentaichan.app.presentation.common.ShadowlessDefaults
import com.hentaichan.app.presentation.theme.ExpressiveShapeTokens

private data class ShortcutGroup(
    val title: String,
    val items: List<Pair<String, String>>,
)

@Composable
fun ShortcutHelpDialog(
    isMacOs: Boolean,
    onDismiss: () -> Unit,
) {
    val mod = if (isMacOs) "⌘" else "Ctrl+"
    val groups = listOf(
        ShortcutGroup(
            title = "전역 탐색 및 조작",
            items = listOf(
                "${mod}1 / 2 / 3" to "탐색 · 라이브러리 · 설정 탭 전환",
                "${mod}," to "설정 화면으로 이동",
                "${mod}F 또는 /" to "검색창 포커스",
                "${mod}K" to "필터 및 정렬 시트 열기",
                "${mod}R 또는 F5" to "현재 목록 새로고침",
                "${mod}Z" to "5초 삭제 되돌리기",
                "좌클릭 드래그" to "목록 및 세로 뷰어 부드러운 스크롤",
                (if (isMacOs) "Esc" else "Esc 또는 Alt+←") to "시트 닫기 · 전체 화면 해제 · 뒤로 가기",
                "F1 또는 ?" to "단축키 안내 열기",
            ),
        ),
        ShortcutGroup(
            title = "뷰어 조작",
            items = listOf(
                "← / → 또는 A / D" to "좌우 페이지 이동 (읽기 방향 반영)",
                "Space / ⇧Space" to "다음 · 이전 페이지 이동",
                "↑ / ↓ 또는 W / S" to "세로 스크롤 · 확대 상태 패닝",
                "Home / End" to "첫 페이지 · 마지막 페이지 이동",
                "1 / 2 / 3 / 4" to "읽기 모드 전환 (우→좌 · 좌→우 · 세로 · 양면)",
                "+ / - / 0" to "확대 · 축소 · 배율 초기화",
                "${mod}휠" to "마우스·트랙패드 확대 / 축소",
                "휠 스크롤" to "페이지 넘김 (확대 시 패닝)",
                "T / O(홀드)" to "AI 번역 토글 / 원본 엿보기",
                "I 또는 Enter" to "상하단 뷰어 컨트롤 표시 토글",
                "B / G / U" to "페이지 북마크 / 표시 설정 / 자동 스크롤",
                (if (isMacOs) "F 또는 ⌃⌘F" else "F 또는 F11") to "전체 화면 전환",
            ),
        ),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        tonalElevation = 0.dp,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("키보드 단축키") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                groups.forEachIndexed { idx, group ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        group.items.forEach { (keys, desc) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                                )
                                Surface(
                                    shape = ExpressiveShapeTokens.Pill,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                ) {
                                    Text(
                                        text = keys,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = ExpressiveShapeTokens.Pill,
                elevation = ShadowlessDefaults.buttonElevation(),
            ) {
                Text("닫기")
            }
        },
    )
}
