package com.hentaichan.app.domain.model

enum class BookmarkType {
    GALLERY,
    ARTIST,
    TAG,
}

data class BookmarkFolder(
    val id: Long,
    val name: String,
    val createdAtMillis: Long,
)

data class BookmarkItem(
    val id: Long,
    val folderId: Long,
    val type: BookmarkType,
    val targetKey: String,
    val galleryId: Long?,
    val title: String,
    val thumbUrl: String,
    val category: GalleryCategory,
    val fileCount: Int,
    val createdAtMillis: Long,
)

data class ReadingHistoryItem(
    val galleryId: Long,
    val title: String,
    val thumbUrl: String,
    val category: GalleryCategory,
    val fileCount: Int,
    val lastReadPage: Int,
    val updatedAtMillis: Long,
)

enum class BlacklistType {
    TAG,
    UPLOADER,
}

data class BlacklistEntry(
    val id: Long,
    val type: BlacklistType,
    val value: String,
    val createdAtMillis: Long,
)

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
}

data class OfflineGallerySummary(
    val galleryId: Long,
    val title: String,
    val titleJapanese: String,
    val category: GalleryCategory,
    val uploader: String?,
    val fileCount: Int,
    val downloadedPages: Int,
    val status: DownloadStatus,
    val coverPath: String,
    val updatedAtMillis: Long,
)

data class TagSuggestion(
    val canonical: String,
    val namespace: String,
    val enName: String,
    val koName: String = "",
    val zhName: String = "",
) {
    val displayLabel: String
        get() {
            val cleanedKo = koName.replace('_', ' ').trim()
            return if (cleanedKo.isNotEmpty()) cleanedKo else enName.replace('_', ' ').trim().ifEmpty { canonical }
        }
}
