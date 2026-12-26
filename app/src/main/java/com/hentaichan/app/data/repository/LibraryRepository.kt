package com.hentaichan.app.data.repository

import androidx.room.withTransaction
import com.hentaichan.app.data.local.AppDatabase
import com.hentaichan.app.data.local.dao.BlacklistDao
import com.hentaichan.app.data.local.dao.BookmarkDao
import com.hentaichan.app.data.local.dao.HistoryDao
import com.hentaichan.app.data.local.dao.OfflineGalleryDao
import com.hentaichan.app.data.local.entity.BlacklistEntity
import com.hentaichan.app.data.local.entity.BookmarkEntity
import com.hentaichan.app.data.local.entity.BookmarkFolderEntity
import com.hentaichan.app.data.local.entity.ReadingHistoryEntity
import com.hentaichan.app.data.local.entity.SearchHistoryEntity
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.domain.backup.BackupBlacklistDto
import com.hentaichan.app.domain.backup.BackupBookmarkDto
import com.hentaichan.app.domain.backup.BackupFolderDto
import com.hentaichan.app.domain.backup.BackupHistoryDto
import com.hentaichan.app.domain.backup.BackupPayload
import com.hentaichan.app.domain.backup.BackupSerializer
import com.hentaichan.app.domain.model.BlacklistEntry
import com.hentaichan.app.domain.model.BlacklistType
import com.hentaichan.app.domain.model.BookmarkFolder
import com.hentaichan.app.domain.model.BookmarkItem
import com.hentaichan.app.domain.model.BookmarkType
import com.hentaichan.app.domain.model.DownloadStatus
import com.hentaichan.app.domain.model.Gallery
import com.hentaichan.app.domain.model.GalleryCategory
import com.hentaichan.app.domain.model.OfflineGallerySummary
import com.hentaichan.app.domain.model.ReadingHistoryItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepository @Inject constructor(
    private val database: AppDatabase,
    private val bookmarkDao: BookmarkDao,
    private val historyDao: HistoryDao,
    private val blacklistDao: BlacklistDao,
    private val offlineGalleryDao: OfflineGalleryDao,
    private val settingsRepository: SettingsRepository,
) {
    fun observeFolders(): Flow<List<BookmarkFolder>> = bookmarkDao.observeFolders().map { list ->
        list.map { BookmarkFolder(id = it.id, name = it.name, createdAtMillis = it.createdAtMillis) }
    }

    fun observeAllBookmarks(): Flow<List<BookmarkItem>> = bookmarkDao.observeAllBookmarks().map { list ->
        list.map { it.toDomain() }
    }

    fun observeBookmarksByFolder(folderId: Long): Flow<List<BookmarkItem>> =
        bookmarkDao.observeBookmarksByFolder(folderId).map { list -> list.map { it.toDomain() } }

    fun observeBookmarkFolderIds(type: BookmarkType, targetKey: String): Flow<Set<Long>> =
        bookmarkDao.observeFolderIdsForTarget(type.name, targetKey).map { it.toSet() }

    suspend fun ensureDefaultFolder(): Long {
        val existing = bookmarkDao.getAllFolders()
        if (existing.isNotEmpty()) return existing.first().id
        return bookmarkDao.insertFolder(
            BookmarkFolderEntity(
                name = DEFAULT_FOLDER_NAME,
                createdAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun createFolder(name: String): Long {
        val trimmed = name.trim().take(64)
        require(trimmed.isNotEmpty())
        return bookmarkDao.insertFolder(
            BookmarkFolderEntity(
                name = trimmed,
                createdAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteFolder(folderId: Long) {
        bookmarkDao.deleteFolder(folderId)
        ensureDefaultFolder()
    }

    suspend fun toggleGalleryBookmark(
        folderId: Long,
        gallery: Gallery,
        thumbUrl: String,
    ) {
        val targetKey = gallery.id.toString()
        val existing = bookmarkDao.findByTarget(BookmarkType.GALLERY.name, targetKey)
            .any { it.folderId == folderId }
        if (existing) {
            bookmarkDao.deleteBookmark(folderId, BookmarkType.GALLERY.name, targetKey)
        } else {
            bookmarkDao.insertBookmark(
                BookmarkEntity(
                    folderId = folderId,
                    type = BookmarkType.GALLERY.name,
                    targetKey = targetKey,
                    galleryId = gallery.id,
                    title = gallery.title,
                    thumbUrl = thumbUrl,
                    categoryId = gallery.category.id,
                    fileCount = gallery.fileCount,
                    createdAtMillis = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun addTargetBookmark(
        folderId: Long,
        type: BookmarkType,
        targetKey: String,
        title: String,
    ) {
        bookmarkDao.insertBookmark(
            BookmarkEntity(
                folderId = folderId,
                type = type.name,
                targetKey = targetKey,
                galleryId = null,
                title = title,
                createdAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteBookmarkById(id: Long) {
        bookmarkDao.deleteBookmarkById(id)
    }

    suspend fun deleteBookmarksByIds(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        database.withTransaction {
            ids.chunked(500).forEach { chunk ->
                bookmarkDao.deleteBookmarksByIds(chunk)
            }
        }
    }

    suspend fun moveBookmarksToFolder(ids: Collection<Long>, targetFolderId: Long): Int {
        if (ids.isEmpty()) return 0
        var movedCount = 0
        database.withTransaction {
            val targets = ids.chunked(500).flatMap { chunk ->
                bookmarkDao.getBookmarksByIds(chunk)
            }
            for (bookmark in targets) {
                if (bookmark.folderId == targetFolderId) continue
                bookmarkDao.deleteBookmarkById(bookmark.id)
                bookmarkDao.insertBookmark(bookmark.copy(id = 0L, folderId = targetFolderId))
                movedCount++
            }
        }
        return movedCount
    }

    suspend fun addHistoryItemsToBookmarkFolder(
        folderId: Long,
        items: Collection<ReadingHistoryItem>,
    ): Int {
        if (items.isEmpty()) return 0
        val now = System.currentTimeMillis()
        database.withTransaction {
            for (item in items) {
                bookmarkDao.insertBookmark(
                    BookmarkEntity(
                        folderId = folderId,
                        type = BookmarkType.GALLERY.name,
                        targetKey = item.galleryId.toString(),
                        galleryId = item.galleryId,
                        title = item.title,
                        thumbUrl = item.thumbUrl,
                        categoryId = item.category.id,
                        fileCount = item.fileCount,
                        createdAtMillis = now,
                    ),
                )
            }
        }
        return items.size
    }

    fun observeReadingHistory(): Flow<List<ReadingHistoryItem>> = historyDao.observeReadingHistory().map { list ->
        list.map {
            ReadingHistoryItem(
                galleryId = it.galleryId,
                title = it.title,
                thumbUrl = it.thumbUrl,
                category = GalleryCategory.fromId(it.categoryId),
                fileCount = it.fileCount,
                lastReadPage = it.lastReadPage,
                updatedAtMillis = it.updatedAtMillis,
            )
        }
    }

    fun observeReadingProgress(galleryId: Long): Flow<Int?> =
        historyDao.observeHistoryItem(galleryId).map { it?.lastReadPage }

    suspend fun getLastReadPage(galleryId: Long): Int? =
        historyDao.getHistoryItem(galleryId)?.lastReadPage

    suspend fun recordReadingProgress(
        galleryId: Long,
        title: String,
        thumbUrl: String,
        category: GalleryCategory,
        fileCount: Int,
        pageIndex: Int,
    ) {
        if (settingsRepository.isIncognitoEnabled()) return
        historyDao.upsertReadingHistory(
            ReadingHistoryEntity(
                galleryId = galleryId,
                title = title,
                thumbUrl = thumbUrl,
                categoryId = category.id,
                fileCount = fileCount,
                lastReadPage = pageIndex.coerceAtLeast(0),
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteHistoryItem(galleryId: Long) {
        historyDao.deleteReadingHistory(galleryId)
    }

    suspend fun deleteHistoryItems(galleryIds: Collection<Long>) {
        if (galleryIds.isEmpty()) return
        database.withTransaction {
            galleryIds.chunked(500).forEach { chunk ->
                historyDao.deleteReadingHistories(chunk)
            }
        }
    }

    suspend fun clearReadingHistory() {
        historyDao.clearReadingHistory()
    }

    fun observeSearchHistory(): Flow<List<String>> =
        historyDao.observeSearchHistory().map { list -> list.map { it.query } }

    suspend fun recordSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || settingsRepository.isIncognitoEnabled()) return
        historyDao.upsertSearchHistory(
            SearchHistoryEntity(
                query = trimmed,
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun clearSearchHistory() {
        historyDao.clearSearchHistory()
    }

    fun observeBlacklist(): Flow<List<BlacklistEntry>> = blacklistDao.observeAll().map { list ->
        list.map {
            BlacklistEntry(
                id = it.id,
                type = BlacklistType.entries.firstOrNull { t -> t.name == it.type } ?: BlacklistType.TAG,
                value = it.value,
                createdAtMillis = it.createdAtMillis,
            )
        }
    }

    suspend fun addToBlacklist(type: BlacklistType, value: String) {
        val normalized = value.trim().lowercase()
        if (normalized.isEmpty()) return
        blacklistDao.insert(
            BlacklistEntity(
                type = type.name,
                value = normalized,
                createdAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun removeBlacklistById(id: Long) {
        blacklistDao.deleteById(id)
    }

    suspend fun removeBlacklistByIds(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        database.withTransaction {
            ids.chunked(500).forEach { chunk ->
                blacklistDao.deleteByIds(chunk)
            }
        }
    }

    fun observeOfflineGalleries(): Flow<List<OfflineGallerySummary>> =
        offlineGalleryDao.observeAll().map { list ->
            list.map {
                OfflineGallerySummary(
                    galleryId = it.galleryId,
                    title = it.title,
                    titleJapanese = it.titleJapanese,
                    category = GalleryCategory.fromId(it.categoryId),
                    uploader = it.uploader,
                    fileCount = it.fileCount,
                    downloadedPages = it.downloadedPages,
                    status = DownloadStatus.entries.firstOrNull { s -> s.name == it.status }
                        ?: DownloadStatus.QUEUED,
                    coverPath = it.coverPath,
                    updatedAtMillis = it.updatedAtMillis,
                )
            }
        }

    fun observeOfflineGallery(galleryId: Long): Flow<OfflineGallerySummary?> =
        offlineGalleryDao.observeById(galleryId).map { entity ->
            entity?.let {
                OfflineGallerySummary(
                    galleryId = it.galleryId,
                    title = it.title,
                    titleJapanese = it.titleJapanese,
                    category = GalleryCategory.fromId(it.categoryId),
                    uploader = it.uploader,
                    fileCount = it.fileCount,
                    downloadedPages = it.downloadedPages,
                    status = DownloadStatus.entries.firstOrNull { s -> s.name == it.status }
                        ?: DownloadStatus.QUEUED,
                    coverPath = it.coverPath,
                    updatedAtMillis = it.updatedAtMillis,
                )
            }
        }

    suspend fun exportBackupJson(): String {
        val folders = bookmarkDao.getAllFolders()
        val folderNameById = folders.associate { it.id to it.name }
        val bookmarks = bookmarkDao.getAllBookmarks()
        val history = historyDao.getAllReadingHistory()
        val blacklist = blacklistDao.getAll()

        val payload = BackupPayload(
            exportedAtMillis = System.currentTimeMillis(),
            folders = folders.map {
                BackupFolderDto(id = it.id, name = it.name, createdAtMillis = it.createdAtMillis)
            },
            bookmarks = bookmarks.map {
                BackupBookmarkDto(
                    folderName = folderNameById[it.folderId] ?: DEFAULT_FOLDER_NAME,
                    type = it.type,
                    targetKey = it.targetKey,
                    galleryId = it.galleryId,
                    title = it.title,
                    thumbUrl = it.thumbUrl,
                    categoryId = it.categoryId,
                    fileCount = it.fileCount,
                    createdAtMillis = it.createdAtMillis,
                )
            },
            readingHistory = history.map {
                BackupHistoryDto(
                    galleryId = it.galleryId,
                    title = it.title,
                    thumbUrl = it.thumbUrl,
                    categoryId = it.categoryId,
                    fileCount = it.fileCount,
                    lastReadPage = it.lastReadPage,
                    updatedAtMillis = it.updatedAtMillis,
                )
            },
            blacklist = blacklist.map {
                BackupBlacklistDto(
                    type = it.type,
                    value = it.value,
                    createdAtMillis = it.createdAtMillis,
                )
            },
        )
        return BackupSerializer.encode(payload)
    }

    suspend fun importBackupJson(rawJson: String): Result<Int> {
        val validated = BackupSerializer.decodeAndValidate(rawJson).getOrElse {
            return Result.failure(it)
        }
        return runCatching {
            var importedCount = 0
            database.withTransaction {
                val existingFolders = bookmarkDao.getAllFolders().associateBy { it.name }.toMutableMap()
                for (folderDto in validated.folders) {
                    if (folderDto.name !in existingFolders) {
                        val newId = bookmarkDao.insertFolder(
                            BookmarkFolderEntity(
                                name = folderDto.name,
                                createdAtMillis = folderDto.createdAtMillis,
                            ),
                        )
                        existingFolders[folderDto.name] = BookmarkFolderEntity(
                            id = newId,
                            name = folderDto.name,
                            createdAtMillis = folderDto.createdAtMillis,
                        )
                    }
                }
                val defaultFolderId = existingFolders.values.firstOrNull()?.id ?: ensureDefaultFolder()

                for (bm in validated.bookmarks) {
                    val folderId = existingFolders[bm.folderName]?.id ?: defaultFolderId
                    bookmarkDao.insertBookmark(
                        BookmarkEntity(
                            folderId = folderId,
                            type = bm.type,
                            targetKey = bm.targetKey,
                            galleryId = bm.galleryId,
                            title = bm.title,
                            thumbUrl = bm.thumbUrl,
                            categoryId = bm.categoryId,
                            fileCount = bm.fileCount,
                            createdAtMillis = bm.createdAtMillis,
                        ),
                    )
                    importedCount++
                }

                for (h in validated.readingHistory) {
                    historyDao.upsertReadingHistory(
                        ReadingHistoryEntity(
                            galleryId = h.galleryId,
                            title = h.title,
                            thumbUrl = h.thumbUrl,
                            categoryId = h.categoryId,
                            fileCount = h.fileCount,
                            lastReadPage = h.lastReadPage,
                            updatedAtMillis = h.updatedAtMillis,
                        ),
                    )
                    importedCount++
                }

                for (bl in validated.blacklist) {
                    blacklistDao.insert(
                        BlacklistEntity(
                            type = bl.type,
                            value = bl.value.trim().lowercase(),
                            createdAtMillis = bl.createdAtMillis,
                        ),
                    )
                    importedCount++
                }
            }
            importedCount
        }
    }

    private fun BookmarkEntity.toDomain(): BookmarkItem = BookmarkItem(
        id = id,
        folderId = folderId,
        type = BookmarkType.entries.firstOrNull { it.name == type } ?: BookmarkType.GALLERY,
        targetKey = targetKey,
        galleryId = galleryId,
        title = title,
        thumbUrl = thumbUrl,
        category = GalleryCategory.fromId(categoryId),
        fileCount = fileCount,
        createdAtMillis = createdAtMillis,
    )

    companion object {
        const val DEFAULT_FOLDER_NAME = "기본 북마크"
    }
}
