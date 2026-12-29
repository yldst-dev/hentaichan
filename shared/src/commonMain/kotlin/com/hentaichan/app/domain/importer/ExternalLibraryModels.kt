package com.hentaichan.app.domain.importer

import com.hentaichan.app.domain.model.BookmarkType
import com.hentaichan.app.domain.model.GalleryCategory

data class ImportedBookmarkRecord(
    val folderName: String,
    val type: BookmarkType,
    val targetKey: String,
    val galleryId: Long?,
    val title: String,
    val thumbUrl: String = "",
    val categoryId: Int = GalleryCategory.DOUJINSHI.id,
    val fileCount: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

data class ExternalBookmarkParseResult(
    val sourceFormat: String,
    val bookmarks: List<ImportedBookmarkRecord>,
    val skippedCount: Int = 0,
)

data class ExternalImportSummary(
    val sourceFormat: String,
    val importedCount: Int,
    val skippedCount: Int = 0,
    val totalPages: Int = 0,
)

data class ExternalImportProgress(
    val stage: String,
    val completed: Int,
    val total: Int,
)
