package com.hentaichan.app.data.local

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.immediateTransaction
import androidx.room.migration.Migration
import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.hentaichan.app.data.local.dao.BlacklistDao
import com.hentaichan.app.data.local.dao.BookmarkDao
import com.hentaichan.app.data.local.dao.GalleryGlossaryDao
import com.hentaichan.app.data.local.dao.HistoryDao
import com.hentaichan.app.data.local.dao.OfflineGalleryDao
import com.hentaichan.app.data.local.dao.PageBookmarkDao
import com.hentaichan.app.data.local.dao.PageTranslationDao
import com.hentaichan.app.data.local.dao.TagDictionaryDao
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
import com.hentaichan.app.data.local.entity.TagDictionaryFtsEntity

@Database(
    entities = [
        BookmarkFolderEntity::class,
        BookmarkEntity::class,
        ReadingHistoryEntity::class,
        SearchHistoryEntity::class,
        BlacklistEntity::class,
        OfflineGalleryEntity::class,
        OfflinePageEntity::class,
        TagDictionaryEntity::class,
        TagDictionaryFtsEntity::class,
        PageTranslationEntity::class,
        GalleryGlossaryEntity::class,
        PageBookmarkEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun blacklistDao(): BlacklistDao
    abstract fun offlineGalleryDao(): OfflineGalleryDao
    abstract fun tagDictionaryDao(): TagDictionaryDao
    abstract fun pageTranslationDao(): PageTranslationDao
    abstract fun galleryGlossaryDao(): GalleryGlossaryDao
    abstract fun pageBookmarkDao(): PageBookmarkDao
}

@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}

suspend fun <R> AppDatabase.runInWriteTransaction(block: suspend () -> R): R =
    useWriterConnection { transactor ->
        transactor.immediateTransaction { block() }
    }

object AppDatabaseMigrations {
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `page_translations` (
                    `gallery_id` INTEGER NOT NULL,
                    `page_index` INTEGER NOT NULL,
                    `model_signature` TEXT NOT NULL,
                    `blocks_json` TEXT NOT NULL,
                    `updated_at_millis` INTEGER NOT NULL,
                    PRIMARY KEY(`gallery_id`, `page_index`, `model_signature`)
                )
                """.trimIndent(),
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_page_translations_gallery_id` ON `page_translations` (`gallery_id`)",
            )
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `gallery_glossaries` (
                    `gallery_id` INTEGER NOT NULL,
                    `entries_json` TEXT NOT NULL,
                    `tone_override` TEXT,
                    `updated_at_millis` INTEGER NOT NULL,
                    PRIMARY KEY(`gallery_id`)
                )
                """.trimIndent(),
            )
            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `page_bookmarks` (
                    `gallery_id` INTEGER NOT NULL,
                    `page_index` INTEGER NOT NULL,
                    `note` TEXT NOT NULL,
                    `created_at_millis` INTEGER NOT NULL,
                    PRIMARY KEY(`gallery_id`, `page_index`)
                )
                """.trimIndent(),
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_page_bookmarks_gallery_id` ON `page_bookmarks` (`gallery_id`)",
            )
        }
    }
}
