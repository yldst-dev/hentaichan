package com.hentaichan.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.hentaichan.app.data.local.entity.BlacklistEntity
import com.hentaichan.app.data.local.entity.BookmarkEntity
import com.hentaichan.app.data.local.entity.BookmarkFolderEntity
import com.hentaichan.app.data.local.entity.GalleryGlossaryEntity
import com.hentaichan.app.data.local.entity.OfflineGalleryEntity
import com.hentaichan.app.data.local.entity.OfflinePageEntity
import com.hentaichan.app.data.local.entity.PageBookmarkEntity
import com.hentaichan.app.data.local.entity.PageTranslationEntity
import com.hentaichan.app.data.local.entity.ReadingHistoryEntity
import com.hentaichan.app.data.local.entity.SearchHistoryEntity
import com.hentaichan.app.data.local.entity.TagDictionaryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmark_folders ORDER BY id ASC")
    fun observeFolders(): Flow<List<BookmarkFolderEntity>>

    @Query("SELECT * FROM bookmark_folders ORDER BY id ASC")
    suspend fun getAllFolders(): List<BookmarkFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: BookmarkFolderEntity): Long

    @Query("UPDATE bookmark_folders SET name = :name WHERE id = :folderId")
    suspend fun renameFolder(folderId: Long, name: String)

    @Query("DELETE FROM bookmark_folders WHERE id = :folderId")
    suspend fun deleteFolder(folderId: Long)

    @Query("SELECT * FROM bookmarks ORDER BY created_at_millis DESC")
    fun observeAllBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE folder_id = :folderId ORDER BY created_at_millis DESC")
    fun observeBookmarksByFolder(folderId: Long): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY created_at_millis DESC")
    suspend fun getAllBookmarks(): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks WHERE type = :type AND target_key = :targetKey")
    suspend fun findByTarget(type: String, targetKey: String): List<BookmarkEntity>

    @Query("SELECT folder_id FROM bookmarks WHERE type = :type AND target_key = :targetKey")
    fun observeFolderIdsForTarget(type: String, targetKey: String): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE folder_id = :folderId AND type = :type AND target_key = :targetKey")
    suspend fun deleteBookmark(folderId: Long, type: String, targetKey: String)

    @Query("SELECT * FROM bookmarks WHERE id IN (:ids)")
    suspend fun getBookmarksByIds(ids: List<Long>): List<BookmarkEntity>

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)

    @Query("DELETE FROM bookmarks WHERE id IN (:ids)")
    suspend fun deleteBookmarksByIds(ids: List<Long>)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM reading_history ORDER BY updated_at_millis DESC")
    fun observeReadingHistory(): Flow<List<ReadingHistoryEntity>>

    @Query("SELECT * FROM reading_history ORDER BY updated_at_millis DESC")
    suspend fun getAllReadingHistory(): List<ReadingHistoryEntity>

    @Query("SELECT * FROM reading_history WHERE gallery_id = :galleryId LIMIT 1")
    fun observeHistoryItem(galleryId: Long): Flow<ReadingHistoryEntity?>

    @Query("SELECT * FROM reading_history WHERE gallery_id = :galleryId LIMIT 1")
    suspend fun getHistoryItem(galleryId: Long): ReadingHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReadingHistory(entity: ReadingHistoryEntity)

    @Query("DELETE FROM reading_history WHERE gallery_id = :galleryId")
    suspend fun deleteReadingHistory(galleryId: Long)

    @Query("DELETE FROM reading_history WHERE gallery_id IN (:galleryIds)")
    suspend fun deleteReadingHistories(galleryIds: List<Long>)

    @Query("DELETE FROM reading_history")
    suspend fun clearReadingHistory()

    @Query("SELECT * FROM search_history ORDER BY updated_at_millis DESC LIMIT 20")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history ORDER BY updated_at_millis DESC LIMIT 50")
    suspend fun getAllSearchHistory(): List<SearchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchHistory(entity: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteSearchHistoryByQuery(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()
}

@Dao
interface BlacklistDao {
    @Query("SELECT * FROM blacklist ORDER BY created_at_millis DESC")
    fun observeAll(): Flow<List<BlacklistEntity>>

    @Query("SELECT * FROM blacklist ORDER BY created_at_millis DESC")
    suspend fun getAll(): List<BlacklistEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: BlacklistEntity): Long

    @Query("DELETE FROM blacklist WHERE type = :type AND value = :value")
    suspend fun delete(type: String, value: String)

    @Query("DELETE FROM blacklist WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM blacklist WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}

@Dao
interface OfflineGalleryDao {
    @Query("SELECT * FROM offline_galleries ORDER BY updated_at_millis DESC")
    fun observeAll(): Flow<List<OfflineGalleryEntity>>

    @Query("SELECT * FROM offline_galleries WHERE gallery_id = :galleryId LIMIT 1")
    fun observeById(galleryId: Long): Flow<OfflineGalleryEntity?>

    @Query("SELECT * FROM offline_galleries WHERE gallery_id = :galleryId LIMIT 1")
    suspend fun getById(galleryId: Long): OfflineGalleryEntity?

    @Upsert
    suspend fun upsertGallery(entity: OfflineGalleryEntity)

    @Query("UPDATE offline_galleries SET status = :status, downloaded_pages = :downloadedPages, updated_at_millis = :updatedAt WHERE gallery_id = :galleryId")
    suspend fun updateProgress(galleryId: Long, status: String, downloadedPages: Int, updatedAt: Long)

    @Query("UPDATE offline_galleries SET status = :status, updated_at_millis = :updatedAt WHERE gallery_id = :galleryId")
    suspend fun updateStatus(galleryId: Long, status: String, updatedAt: Long)

    @Query("DELETE FROM offline_galleries WHERE gallery_id = :galleryId")
    suspend fun deleteGallery(galleryId: Long)

    @Query("SELECT * FROM offline_pages WHERE gallery_id = :galleryId ORDER BY page_index ASC")
    suspend fun getPages(galleryId: Long): List<OfflinePageEntity>

    @Upsert
    suspend fun upsertPage(page: OfflinePageEntity)

    @Query("DELETE FROM offline_pages WHERE gallery_id = :galleryId")
    suspend fun deletePages(galleryId: Long)
}

@Dao
interface TagDictionaryDao {
    @Query("SELECT COUNT(*) FROM tag_dictionary")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM tag_dictionary")
    suspend fun count(): Int

    @Query(
        """
        SELECT td.* FROM tag_dictionary td
        JOIN tag_dictionary_fts fts ON td.rowid = fts.docid
        WHERE tag_dictionary_fts MATCH :ftsQuery
        LIMIT :limit
        """
    )
    suspend fun searchFts(ftsQuery: String, limit: Int = 20): List<TagDictionaryEntity>

    @Query(
        """
        SELECT * FROM tag_dictionary
        WHERE ko_name LIKE '%' || :query || '%'
           OR en_name LIKE '%' || :query || '%'
           OR canonical LIKE '%' || :query || '%'
           OR zh_name LIKE '%' || :query || '%'
        LIMIT :limit
        """
    )
    suspend fun searchFallback(query: String, limit: Int = 20): List<TagDictionaryEntity>

    @Query("SELECT * FROM tag_dictionary WHERE canonical IN (:canonicals)")
    suspend fun findByCanonicals(canonicals: List<String>): List<TagDictionaryEntity>

    @Query("SELECT * FROM tag_dictionary WHERE en_name IN (:enNames) AND ko_name != ''")
    suspend fun findByEnNames(enNames: List<String>): List<TagDictionaryEntity>

    @Query("SELECT * FROM tag_dictionary")
    suspend fun getAll(): List<TagDictionaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<TagDictionaryEntity>)

    @Query("DELETE FROM tag_dictionary")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(entries: List<TagDictionaryEntity>) {
        clearAll()
        entries.chunked(500).forEach { insertAll(it) }
    }
}

@Dao
interface PageTranslationDao {
    @Query(
        """
        SELECT * FROM page_translations
        WHERE gallery_id = :galleryId
          AND page_index = :pageIndex
          AND model_signature = :modelSignature
        LIMIT 1
        """
    )
    suspend fun get(
        galleryId: Long,
        pageIndex: Int,
        modelSignature: String,
    ): PageTranslationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PageTranslationEntity)

    @Query("DELETE FROM page_translations WHERE gallery_id = :galleryId AND page_index = :pageIndex")
    suspend fun deletePage(galleryId: Long, pageIndex: Int)

    @Query("DELETE FROM page_translations WHERE gallery_id = :galleryId AND page_index = :pageIndex AND model_signature = :modelSignature")
    suspend fun deletePageForSignature(galleryId: Long, pageIndex: Int, modelSignature: String)

    @Query("DELETE FROM page_translations WHERE gallery_id = :galleryId")
    suspend fun deleteGallery(galleryId: Long)

    @Query("DELETE FROM page_translations")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM page_translations")
    fun observeCount(): Flow<Int>
}

@Dao
interface GalleryGlossaryDao {
    @Query("SELECT * FROM gallery_glossaries WHERE gallery_id = :galleryId LIMIT 1")
    fun observe(galleryId: Long): Flow<GalleryGlossaryEntity?>

    @Query("SELECT * FROM gallery_glossaries WHERE gallery_id = :galleryId LIMIT 1")
    suspend fun get(galleryId: Long): GalleryGlossaryEntity?

    @Query("SELECT * FROM gallery_glossaries ORDER BY updated_at_millis DESC")
    suspend fun getAll(): List<GalleryGlossaryEntity>

    @Upsert
    suspend fun upsert(entity: GalleryGlossaryEntity)

    @Query("DELETE FROM gallery_glossaries WHERE gallery_id = :galleryId")
    suspend fun delete(galleryId: Long)
}

@Dao
interface PageBookmarkDao {
    @Query("SELECT * FROM page_bookmarks WHERE gallery_id = :galleryId ORDER BY page_index ASC")
    fun observeForGallery(galleryId: Long): Flow<List<PageBookmarkEntity>>

    @Query("SELECT * FROM page_bookmarks ORDER BY created_at_millis DESC")
    suspend fun getAll(): List<PageBookmarkEntity>

    @Query("SELECT * FROM page_bookmarks WHERE gallery_id = :galleryId AND page_index = :pageIndex LIMIT 1")
    suspend fun get(galleryId: Long, pageIndex: Int): PageBookmarkEntity?

    @Upsert
    suspend fun upsert(entity: PageBookmarkEntity)

    @Query("DELETE FROM page_bookmarks WHERE gallery_id = :galleryId AND page_index = :pageIndex")
    suspend fun delete(galleryId: Long, pageIndex: Int)
}
