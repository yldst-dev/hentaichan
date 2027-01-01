package com.hentaichan.app.data.worker

import com.hentaichan.app.data.local.dao.OfflineGalleryDao
import com.hentaichan.app.data.local.dao.PageTranslationDao
import com.hentaichan.app.data.local.entity.OfflineGalleryEntity
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.translation.LocalModelManager
import com.hentaichan.app.domain.model.DownloadStatus
import com.hentaichan.app.domain.model.Gallery
import com.hentaichan.app.domain.model.StorageUsageSummary
import com.hentaichan.app.platform.BackgroundWorkScheduler
import com.hentaichan.app.platform.ExternalImportWorkState
import com.hentaichan.app.platform.PlatformEnvironment
import com.hentaichan.app.platform.PlatformFileRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File

class OfflineStorageManager(
    private val environment: PlatformEnvironment,
    private val workScheduler: BackgroundWorkScheduler,
    private val offlineGalleryDao: OfflineGalleryDao,
    private val pageTranslationDao: PageTranslationDao,
    private val settingsRepository: SettingsRepository,
    private val modelManager: LocalModelManager,
) {
    val externalImportState: StateFlow<ExternalImportWorkState> = workScheduler.externalImportState
    val preTranslateNotices: SharedFlow<String> = workScheduler.preTranslateNotices

    fun offlineRootDir(): File {
        val dir = File(environment.appFilesDir, OFFLINE_DIR_NAME)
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
        workScheduler.enqueueDownload(galleryId = galleryId, wifiOnly = wifiOnly)
    }

    fun enqueuePreTranslate(galleryId: Long) {
        workScheduler.enqueuePreTranslate(galleryId)
    }

    fun cancelPreTranslate(galleryId: Long) {
        workScheduler.cancelPreTranslate(galleryId)
    }

    fun cancelDownloadWorkOnly(galleryId: Long) {
        workScheduler.cancelDownload(galleryId)
    }

    suspend fun pauseDownload(galleryId: Long) {
        workScheduler.cancelDownload(galleryId)
        withContext(Dispatchers.IO) {
            offlineGalleryDao.updateStatus(
                galleryId = galleryId,
                status = DownloadStatus.PAUSED.name,
                updatedAt = System.currentTimeMillis(),
            )
        }
    }

    suspend fun cancelAndDeleteDownload(galleryId: Long) {
        workScheduler.cancelDownload(galleryId)
        workScheduler.cancelPreTranslate(galleryId)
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
            .sumOf { directorySizeBytes(File(environment.appCacheDir, it)) }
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
            .map { File(environment.appCacheDir, it) }
        val before = dirs.sumOf { directorySizeBytes(it) }
        runCatching { environment.clearImageLoaderCache() }
        dirs.forEach { it.deleteRecursively() }
        before
    }

    suspend fun clearAllCaches(): Pair<Long, Int> = withContext(Dispatchers.IO) {
        val cacheRoot = environment.appCacheDir
        val beforeBytes = directorySizeBytes(cacheRoot)
        val cachedPages = runCatching { pageTranslationDao.observeCount().first() }.getOrDefault(0)
        runCatching { environment.clearImageLoaderCache() }
        runCatching { pageTranslationDao.clearAll() }
        cacheRoot.listFiles().orEmpty().forEach { child ->
            runCatching { child.deleteRecursively() }
        }
        beforeBytes to cachedPages
    }

    fun enqueueTagDictionarySync() {
        workScheduler.enqueueTagDictionarySync()
    }

    fun enqueueExternalFolderImport(treeRef: PlatformFileRef) {
        workScheduler.enqueueExternalFolderImport(treeRef)
    }

    fun enqueueExternalArchivesImport(refs: List<PlatformFileRef>) {
        workScheduler.enqueueExternalArchivesImport(refs)
    }

    fun consumeExternalImportTerminalState() {
        workScheduler.consumeExternalImportTerminalState()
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

    companion object {
        private const val OFFLINE_DIR_NAME = "offline"
    }
}
