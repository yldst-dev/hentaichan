package com.hentaichan.app.data.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.hentaichan.app.data.local.dao.OfflineGalleryDao
import com.hentaichan.app.domain.model.DownloadStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OfflineStorageManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val offlineGalleryDao: OfflineGalleryDao,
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

    fun enqueueDownload(galleryId: Long) {
        val request = OneTimeWorkRequestBuilder<GalleryDownloadWorker>()
            .setInputData(workDataOf(GalleryDownloadWorker.KEY_GALLERY_ID to galleryId))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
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
        withContext(Dispatchers.IO) {
            offlineGalleryDao.deletePages(galleryId)
            offlineGalleryDao.deleteGallery(galleryId)
            File(offlineRootDir(), galleryId.toString()).deleteRecursively()
        }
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

    private fun ensureNoMediaFile(dir: File) {
        val noMedia = File(dir, ".nomedia")
        if (!noMedia.exists()) {
            runCatching { noMedia.createNewFile() }
        }
    }

    private fun uniqueDownloadName(galleryId: Long) = "offline_download_$galleryId"

    private fun downloadTag(galleryId: Long) = "download_$galleryId"

    companion object {
        private const val OFFLINE_DIR_NAME = "offline"
        private const val TAG_SYNC_WORK_NAME = "tag_dictionary_sync"
    }
}
