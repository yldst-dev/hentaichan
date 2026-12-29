package com.hentaichan.app.data.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import coil3.SingletonImageLoader
import com.hentaichan.app.data.local.dao.OfflineGalleryDao
import com.hentaichan.app.data.local.dao.PageTranslationDao
import com.hentaichan.app.data.local.entity.OfflineGalleryEntity
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.translation.LocalModelManager
import com.hentaichan.app.domain.model.DownloadStatus
import com.hentaichan.app.domain.model.Gallery
import com.hentaichan.app.domain.model.StorageUsageSummary
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OfflineStorageManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val offlineGalleryDao: OfflineGalleryDao,
    private val pageTranslationDao: PageTranslationDao,
    private val settingsRepository: SettingsRepository,
    private val modelManager: LocalModelManager,
) {
    fun offlineRootDir(): File {
        val dir = File(context.filesDir, OFFLINE_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        ensureNoMediaFile(dir)
        return dir
    }

    fun galleryDir(galleryId: Long): File {
        val dir = File(offlineRootDir(), galleryId.toString())
        if (!dir.exists()) dir.mkdirs()
        ensureNoMediaFile(dir)
        return dir
    }

    fun enqueueDownload(galleryId: Long, seedGallery: Gallery? = null) {
        val wifiOnly = runCatching {
            runBlocking(Dispatchers.IO) { settingsRepository.readerSettings.first().downloadWifiOnly }
        }.getOrDefault(false)
        if (seedGallery != null) {
            runCatching {
                runBlocking(Dispatchers.IO) {
                    val existing = offlineGalleryDao.getById(galleryId)
                    if (existing == null) {
                        offlineGalleryDao.upsertGallery(
                            OfflineGalleryEntity(
                                galleryId = galleryId,
                                title = seedGallery.title,
                                titleJapanese = seedGallery.titleJapanese,
                                categoryId = seedGallery.category.id,
                                uploader = seedGallery.uploader,
                                fileCount = seedGallery.fileCount,
                                downloadedPages = 0,
                                status = DownloadStatus.QUEUED.name,
                                tagsJson = "[]",
                                coverPath = "",
                                updatedAtMillis = System.currentTimeMillis(),
                            ),
                        )
                    } else {
                        offlineGalleryDao.updateStatus(
                            galleryId = galleryId,
                            status = DownloadStatus.QUEUED.name,
                            updatedAt = System.currentTimeMillis(),
                        )
                    }
                }
            }
        }
        val request = OneTimeWorkRequestBuilder<GalleryDownloadWorker>()
            .setInputData(workDataOf(GalleryDownloadWorker.KEY_GALLERY_ID to galleryId))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .build(),
            )
            .addTag(downloadTag(galleryId))
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueDownloadName(galleryId),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun enqueuePreTranslate(galleryId: Long) {
        val request = OneTimeWorkRequestBuilder<GalleryPreTranslateWorker>()
            .setInputData(workDataOf(GalleryPreTranslateWorker.KEY_GALLERY_ID to galleryId))
            .addTag(preTranslateTag(galleryId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniquePreTranslateName(galleryId),
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun cancelPreTranslate(galleryId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(uniquePreTranslateName(galleryId))
    }

    fun cancelDownloadWorkOnly(galleryId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueDownloadName(galleryId))
    }

    suspend fun pauseDownload(galleryId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueDownloadName(galleryId))
        withContext(Dispatchers.IO) {
            offlineGalleryDao.updateStatus(
                galleryId = galleryId,
                status = DownloadStatus.PAUSED.name,
                updatedAt = System.currentTimeMillis(),
            )
        }
    }

    suspend fun cancelAndDeleteDownload(galleryId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueDownloadName(galleryId))
        WorkManager.getInstance(context).cancelUniqueWork(uniquePreTranslateName(galleryId))
        withContext(Dispatchers.IO) {
            offlineGalleryDao.deletePages(galleryId)
            offlineGalleryDao.deleteGallery(galleryId)
            pageTranslationDao.deleteGallery(galleryId)
            File(offlineRootDir(), galleryId.toString()).deleteRecursively()
        }
    }

    suspend fun computeStorageUsage(): StorageUsageSummary = withContext(Dispatchers.IO) {
        val offlineBytes = directorySizeBytes(offlineRootDir())
        val imageCacheBytes = listOf("coil_image_cache", "image_cache", "coil3_disk_cache")
            .sumOf { directorySizeBytes(File(context.cacheDir, it)) }
        val modelBytes = directorySizeBytes(modelManager.modelsDir())
        val cachedPages = runCatching { pageTranslationDao.observeCount().first() }.getOrDefault(0)
        StorageUsageSummary(
            offlineGalleryBytes = offlineBytes,
            imageCacheBytes = imageCacheBytes,
            translationModelBytes = modelBytes,
            translationCachedPages = cachedPages,
        )
    }

    suspend fun clearImageCache(): Long = withContext(Dispatchers.IO) {
        val dirs = listOf("coil_image_cache", "image_cache", "coil3_disk_cache", "shared_pages")
            .map { File(context.cacheDir, it) }
        val before = dirs.sumOf { directorySizeBytes(it) }
        runCatching {
            val loader = SingletonImageLoader.get(context)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
        dirs.forEach { it.deleteRecursively() }
        before
    }

    fun enqueueTagDictionarySync() {
        val request = OneTimeWorkRequestBuilder<TagDictionarySyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            TAG_SYNC_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    private fun directorySizeBytes(root: File): Long {
        if (!root.exists()) return 0L
        if (root.isFile) return root.length()
        return root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun ensureNoMediaFile(dir: File) {
        val noMedia = File(dir, ".nomedia")
        if (!noMedia.exists()) {
            runCatching { noMedia.createNewFile() }
        }
    }

    private fun uniqueDownloadName(galleryId: Long) = "offline_download_$galleryId"

    private fun downloadTag(galleryId: Long) = "download_$galleryId"

    private fun uniquePreTranslateName(galleryId: Long) = "gallery_pretranslate_$galleryId"

    private fun preTranslateTag(galleryId: Long) = "pretranslate_$galleryId"

    companion object {
        private const val OFFLINE_DIR_NAME = "offline"
        private const val TAG_SYNC_WORK_NAME = "tag_dictionary_sync"
    }
}
