package com.hentaichan.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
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
