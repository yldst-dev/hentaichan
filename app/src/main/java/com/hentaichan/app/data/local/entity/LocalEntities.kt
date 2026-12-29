package com.hentaichan.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "bookmark_folders")
data class BookmarkFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "created_at_millis") val createdAtMillis: Long,
)

@Entity(
    tableName = "bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = BookmarkFolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folder_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["folder_id"]),
        Index(value = ["folder_id", "type", "target_key"], unique = true),
    ],
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "folder_id") val folderId: Long,
    val type: String,
    @ColumnInfo(name = "target_key") val targetKey: String,
    @ColumnInfo(name = "gallery_id") val galleryId: Long? = null,
    val title: String,
    @ColumnInfo(name = "thumb_url") val thumbUrl: String = "",
    @ColumnInfo(name = "category_id") val categoryId: Int = 10,
    @ColumnInfo(name = "file_count") val fileCount: Int = 0,
    @ColumnInfo(name = "created_at_millis") val createdAtMillis: Long,
)

@Entity(tableName = "reading_history")
data class ReadingHistoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "gallery_id") val galleryId: Long,
    val title: String,
    @ColumnInfo(name = "thumb_url") val thumbUrl: String,
    @ColumnInfo(name = "category_id") val categoryId: Int,
    @ColumnInfo(name = "file_count") val fileCount: Int,
    @ColumnInfo(name = "last_read_page") val lastReadPage: Int,
    @ColumnInfo(name = "updated_at_millis") val updatedAtMillis: Long,
)

@Entity(
    tableName = "search_history",
    indices = [Index(value = ["query"], unique = true)],
)
data class SearchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val query: String,
    @ColumnInfo(name = "updated_at_millis") val updatedAtMillis: Long,
)

@Entity(
    tableName = "blacklist",
    indices = [Index(value = ["type", "value"], unique = true)],
)
data class BlacklistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String,
    val value: String,
    @ColumnInfo(name = "created_at_millis") val createdAtMillis: Long,
)

@Entity(tableName = "offline_galleries")
data class OfflineGalleryEntity(
    @PrimaryKey
    @ColumnInfo(name = "gallery_id") val galleryId: Long,
    val title: String,
    @ColumnInfo(name = "title_japanese") val titleJapanese: String,
    @ColumnInfo(name = "category_id") val categoryId: Int,
    val uploader: String?,
    @ColumnInfo(name = "file_count") val fileCount: Int,
    @ColumnInfo(name = "downloaded_pages") val downloadedPages: Int,
    val status: String,
    @ColumnInfo(name = "tags_json") val tagsJson: String,
    @ColumnInfo(name = "cover_path") val coverPath: String,
    @ColumnInfo(name = "updated_at_millis") val updatedAtMillis: Long,
)

@Entity(
    tableName = "offline_pages",
    primaryKeys = ["gallery_id", "page_index"],
    foreignKeys = [
        ForeignKey(
            entity = OfflineGalleryEntity::class,
            parentColumns = ["gallery_id"],
            childColumns = ["gallery_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["gallery_id"])],
)
data class OfflinePageEntity(
    @ColumnInfo(name = "gallery_id") val galleryId: Long,
    @ColumnInfo(name = "page_index") val pageIndex: Int,
    @ColumnInfo(name = "local_file_path") val localFilePath: String,
    val width: Int,
    val height: Int,
    val orientation: Int?,
    val extension: String,
)

@Entity(
    tableName = "tag_dictionary",
    indices = [Index(value = ["canonical"], unique = true)],
)
data class TagDictionaryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "rowid") val rowId: Int = 0,
    val canonical: String,
    val namespace: String,
    @ColumnInfo(name = "en_name") val enName: String,
    @ColumnInfo(name = "ko_name") val koName: String = "",
    @ColumnInfo(name = "zh_name") val zhName: String = "",
)

@Fts4(contentEntity = TagDictionaryEntity::class)
@Entity(tableName = "tag_dictionary_fts")
data class TagDictionaryFtsEntity(
    val canonical: String,
    val namespace: String,
    @ColumnInfo(name = "en_name") val enName: String,
    @ColumnInfo(name = "ko_name") val koName: String,
    @ColumnInfo(name = "zh_name") val zhName: String,
)

@Entity(
    tableName = "page_translations",
    primaryKeys = ["gallery_id", "page_index", "model_signature"],
    indices = [Index(value = ["gallery_id"])],
)
data class PageTranslationEntity(
    @ColumnInfo(name = "gallery_id") val galleryId: Long,
    @ColumnInfo(name = "page_index") val pageIndex: Int,
    @ColumnInfo(name = "model_signature") val modelSignature: String,
    @ColumnInfo(name = "blocks_json") val blocksJson: String,
    @ColumnInfo(name = "updated_at_millis") val updatedAtMillis: Long,
)

@Entity(tableName = "gallery_glossaries")
data class GalleryGlossaryEntity(
    @PrimaryKey
    @ColumnInfo(name = "gallery_id") val galleryId: Long,
    @ColumnInfo(name = "entries_json") val entriesJson: String,
    @ColumnInfo(name = "tone_override") val toneOverride: String? = null,
    @ColumnInfo(name = "updated_at_millis") val updatedAtMillis: Long,
)

@Entity(
    tableName = "page_bookmarks",
    primaryKeys = ["gallery_id", "page_index"],
    indices = [Index(value = ["gallery_id"])],
)
data class PageBookmarkEntity(
    @ColumnInfo(name = "gallery_id") val galleryId: Long,
    @ColumnInfo(name = "page_index") val pageIndex: Int,
    val note: String = "",
    @ColumnInfo(name = "created_at_millis") val createdAtMillis: Long,
)
