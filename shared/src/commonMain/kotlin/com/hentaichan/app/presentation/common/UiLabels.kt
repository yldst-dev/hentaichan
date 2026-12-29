package com.hentaichan.app.presentation.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import java.util.Locale
import com.hentaichan.app.domain.model.ArchiveSource
import com.hentaichan.app.domain.model.DownloadStatus
import com.hentaichan.app.domain.model.GalleryCategory
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.model.SearchSort
import com.hentaichan.app.domain.search.TagFallbackTranslator

fun GalleryCategory.koreanLabel(): String = when (this) {
    GalleryCategory.DOUJINSHI -> "동인지"
    GalleryCategory.MANGA -> "만화"
    GalleryCategory.ARTIST_CG -> "아티스트 CG"
    GalleryCategory.GAME_CG -> "게임 CG"
    GalleryCategory.WESTERN -> "웨스턴"
    GalleryCategory.IMAGE_SET -> "이미지셋"
    GalleryCategory.NON_H -> "건전"
    GalleryCategory.COSPLAY -> "코스프레"
    GalleryCategory.ASIAN_PORN -> "아시아"
    GalleryCategory.MISC -> "기타"
    GalleryCategory.PRIVATE -> "비공개"
}

fun SearchSort.koreanLabel(): String = when (this) {
    SearchSort.ID_DESC -> "최신순"
    SearchSort.ID_ASC -> "과거순"
    SearchSort.POPULAR -> "인기순"
    SearchSort.RANDOM -> "랜덤"
    SearchSort.FAV_DESC -> "즐겨찾기 최신"
    SearchSort.FAV_ASC -> "즐겨찾기 과거"
}

fun ReadMode.koreanLabel(): String = when (this) {
    ReadMode.RTL -> "우→좌"
    ReadMode.LTR -> "좌→우"
    ReadMode.VERTICAL -> "세로 스크롤"
    ReadMode.DOUBLE_PAGE -> "양면 보기"
}

fun ReadMode.shortKoreanLabel(): String = when (this) {
    ReadMode.RTL -> "우→좌"
    ReadMode.LTR -> "좌→우"
    ReadMode.VERTICAL -> "세로"
    ReadMode.DOUBLE_PAGE -> "양면"
}

fun ArchiveSource.koreanLabel(): String = when (this) {
    ArchiveSource.NONE -> "미지원"
    ArchiveSource.EXHENTAI -> "ExHentai 아카이브"
    ArchiveSource.HITOMI -> "Hitomi 아카이브"
}

fun DownloadStatus.koreanLabel(): String = when (this) {
    DownloadStatus.QUEUED -> "대기 중"
    DownloadStatus.DOWNLOADING -> "다운로드 중"
    DownloadStatus.PAUSED -> "일시정지"
    DownloadStatus.COMPLETED -> "완료"
    DownloadStatus.FAILED -> "실패"
}

fun namespaceKoreanLabel(namespace: String): String = when (namespace.lowercase()) {
    "language" -> "언어"
    "artist" -> "작가"
    "group" -> "그룹"
    "parody" -> "원작"
    "character" -> "캐릭터"
    "female" -> "여성"
    "male" -> "남성"
    "mixed" -> "혼합"
    "other" -> "기타"
    "cosplayer" -> "코스어"
    "location" -> "장소"
    "reclass" -> "재분류"
    else -> namespace
}

fun languageDisplayLabel(enName: String): String {
    val cleaned = enName.trim()
    if (cleaned.isEmpty()) return ""
    return TagFallbackTranslator.translateOrNull("language", cleaned)
        ?: TagFallbackTranslator.cleanTagText(cleaned)
}

@Composable
fun namespaceContainerColor(namespace: String): Color = when (namespace.lowercase()) {
    "female" -> MaterialTheme.colorScheme.errorContainer
    "male" -> MaterialTheme.colorScheme.primaryContainer
    "artist", "group" -> MaterialTheme.colorScheme.secondaryContainer
    "language", "parody", "character" -> MaterialTheme.colorScheme.tertiaryContainer
    else -> MaterialTheme.colorScheme.surfaceContainerHigh
}

@Composable
fun namespaceContentColor(namespace: String): Color = when (namespace.lowercase()) {
    "female" -> MaterialTheme.colorScheme.onErrorContainer
    "male" -> MaterialTheme.colorScheme.onPrimaryContainer
    "artist", "group" -> MaterialTheme.colorScheme.onSecondaryContainer
    "language", "parody", "character" -> MaterialTheme.colorScheme.onTertiaryContainer
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

fun formatByteSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}
