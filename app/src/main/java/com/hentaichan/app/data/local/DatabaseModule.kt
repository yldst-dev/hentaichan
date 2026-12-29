package com.hentaichan.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.hentaichan.app.data.local.dao.BlacklistDao
import com.hentaichan.app.data.local.dao.BookmarkDao
import com.hentaichan.app.data.local.dao.GalleryGlossaryDao
import com.hentaichan.app.data.local.dao.HistoryDao
import com.hentaichan.app.data.local.dao.OfflineGalleryDao
import com.hentaichan.app.data.local.dao.PageBookmarkDao
import com.hentaichan.app.data.local.dao.PageTranslationDao
import com.hentaichan.app.data.local.dao.TagDictionaryDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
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
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_page_translations_gallery_id` ON `page_translations` (`gallery_id`)",
            )
        }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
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
            db.execSQL(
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
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_page_bookmarks_gallery_id` ON `page_bookmarks` (`gallery_id`)",
            )
        }
    }

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "hentaichan.db",
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()
    }

    @Provides
    fun provideBookmarkDao(db: AppDatabase): BookmarkDao = db.bookmarkDao()

    @Provides
    fun provideHistoryDao(db: AppDatabase): HistoryDao = db.historyDao()

    @Provides
    fun provideBlacklistDao(db: AppDatabase): BlacklistDao = db.blacklistDao()

    @Provides
    fun provideOfflineGalleryDao(db: AppDatabase): OfflineGalleryDao = db.offlineGalleryDao()

    @Provides
    fun provideTagDictionaryDao(db: AppDatabase): TagDictionaryDao = db.tagDictionaryDao()

    @Provides
    fun providePageTranslationDao(db: AppDatabase): PageTranslationDao = db.pageTranslationDao()

    @Provides
    fun provideGalleryGlossaryDao(db: AppDatabase): GalleryGlossaryDao = db.galleryGlossaryDao()

    @Provides
    fun providePageBookmarkDao(db: AppDatabase): PageBookmarkDao = db.pageBookmarkDao()
}
