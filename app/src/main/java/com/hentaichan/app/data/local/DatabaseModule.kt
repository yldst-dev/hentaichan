package com.hentaichan.app.data.local

import android.content.Context
import androidx.room.Room
import com.hentaichan.app.data.local.dao.BlacklistDao
import com.hentaichan.app.data.local.dao.BookmarkDao
import com.hentaichan.app.data.local.dao.HistoryDao
import com.hentaichan.app.data.local.dao.OfflineGalleryDao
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

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "hentaichan.db",
        ).build()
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
}
