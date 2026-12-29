package com.hentaichan.app.data.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.hentaichan.app.data.local.dao.OfflineGalleryDao
import com.hentaichan.app.data.local.entity.OfflineGalleryEntity
import com.hentaichan.app.data.local.entity.OfflinePageEntity
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.remote.adapter.CatalogClient
import com.hentaichan.app.data.remote.adapter.SignedUrlCache
import com.hentaichan.app.data.remote.dto.GalleryTagDto
import com.hentaichan.app.data.remote.network.BypassConfigProvider
import com.hentaichan.app.data.remote.network.ImageOkHttpClient
import com.hentaichan.app.domain.model.DownloadStatus
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@HiltWorker
class GalleryDownloadWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val catalogClient: CatalogClient,
    private val signedUrlCache: SignedUrlCache,
    private val offlineGalleryDao: OfflineGalleryDao,
    private val storageManager: OfflineStorageManager,
    private val settingsRepository: SettingsRepository,
    private val bypassConfigProvider: BypassConfigProvider,
    @ImageOkHttpClient private val imageOkHttpClient: OkHttpClient,
    private val json: Json,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val galleryId = inputData.getLong(KEY_GALLERY_ID, -1L)
        if (galleryId <= 0L) return@withContext Result.failure()

        createNotificationChannel()
        val notificationId = (NOTIFICATION_BASE_ID + (galleryId % 10_000L)).toInt()

        try {
            val detail = signedUrlCache.refreshGallery(galleryId)
            val gallery = detail.gallery
            val targetDir = storageManager.galleryDir(galleryId)
            val totalPages = detail.pages.size

            val config = catalogClient.getServerConfig()
            val coverUrl = gallery.coverThumbnailUrl(config.thumbServerUrl)
            val coverFile = File(targetDir, "cover.${gallery.thumbExtension}")
            if (!coverFile.exists()) {
                runCatching { downloadToFile(coverUrl, coverFile) }
            }

            val serializedTags = json.encodeToString(
                gallery.tags.map { GalleryTagDto(it.id, listOf(it.namespace, it.name)) },
            )
            val hideTitle = settingsRepository.privacySettings.value.hideNotificationTitles
            val preExistingDone = detail.pages.count { page ->
                val ext = page.image.extension.ifBlank { "webp" }
                val f = File(targetDir, String.format(Locale.ROOT, "%04d.%s", page.index + 1, ext))
                f.exists() && f.length() > 0L
            }
            offlineGalleryDao.upsertGallery(
                OfflineGalleryEntity(
                    galleryId = galleryId,
                    title = gallery.title,
                    titleJapanese = gallery.titleJapanese,
                    categoryId = gallery.category.id,
                    uploader = gallery.uploader,
                    fileCount = totalPages,
                    downloadedPages = preExistingDone,
                    status = DownloadStatus.DOWNLOADING.name,
                    tagsJson = serializedTags,
                    coverPath = if (coverFile.exists()) coverFile.absolutePath else "",
                    updatedAtMillis = System.currentTimeMillis(),
                ),
            )

            setForeground(buildForegroundInfo(notificationId, gallery.title, preExistingDone, totalPages, hideTitle))

            val completedCount = AtomicInteger(0)
            val concurrency = bypassConfigProvider.config.value.maxConcurrentImageDownloads.coerceIn(2, 8)
            val semaphore = Semaphore(concurrency)
            val pausedByStop = AtomicBoolean(false)

            coroutineScope {
                detail.pages.map { page ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            if (isStopped) {
                                pausedByStop.set(true)
                                return@withPermit
                            }
                            val ext = page.image.extension.ifBlank { "webp" }
                            val pageFile = File(targetDir, String.format(Locale.ROOT, "%04d.%s", page.index + 1, ext))
                            if (!pageFile.exists() || pageFile.length() == 0L) {
                                downloadToFile(page.image.url, pageFile)
                            }
                            offlineGalleryDao.upsertPage(
                                OfflinePageEntity(
                                    galleryId = galleryId,
                                    pageIndex = page.index,
                                    localFilePath = pageFile.absolutePath,
                                    width = page.image.width,
                                    height = page.image.height,
                                    orientation = page.image.orientation,
                                    extension = ext,
                                ),
                            )
                            val done = completedCount.incrementAndGet()
                            offlineGalleryDao.updateProgress(
                                galleryId = galleryId,
                                status = DownloadStatus.DOWNLOADING.name,
                                downloadedPages = done,
                                updatedAt = System.currentTimeMillis(),
                            )
                            setForeground(buildForegroundInfo(notificationId, gallery.title, done, totalPages, hideTitle))
                        }
                    }
                }.awaitAll()
            }

            if (pausedByStop.get() || isStopped) {
                withContext(NonCancellable) {
                    offlineGalleryDao.updateProgress(
                        galleryId = galleryId,
                        status = DownloadStatus.PAUSED.name,
                        downloadedPages = completedCount.get(),
                        updatedAt = System.currentTimeMillis(),
                    )
                }
                return@withContext Result.success()
            }

            offlineGalleryDao.updateProgress(
                galleryId = galleryId,
                status = DownloadStatus.COMPLETED.name,
                downloadedPages = completedCount.get(),
                updatedAt = System.currentTimeMillis(),
            )
            Result.success()
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) {
                offlineGalleryDao.updateStatus(
                    galleryId = galleryId,
                    status = DownloadStatus.PAUSED.name,
                    updatedAt = System.currentTimeMillis(),
                )
            }
            throw cancelled
        } catch (_: Exception) {
            withContext(NonCancellable) {
                offlineGalleryDao.updateStatus(
                    galleryId = galleryId,
                    status = DownloadStatus.FAILED.name,
                    updatedAt = System.currentTimeMillis(),
                )
            }
            Result.retry()
        }
    }

    private fun downloadToFile(url: String, destination: File) {
        val tempFile = File(destination.parentFile, "${destination.name}.part")
        try {
            val request = Request.Builder().url(url).build()
            imageOkHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Download failed with HTTP ${response.code}")
                }
                val body = response.body ?: throw IllegalStateException("Empty image body")
                body.byteStream().use { input ->
                    tempFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
            if (destination.exists()) destination.delete()
            if (!tempFile.renameTo(destination)) {
                tempFile.copyTo(destination, overwrite = true)
                tempFile.delete()
            }
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }

    private fun createNotificationChannel() {
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "오프라인 다운로드",
                NotificationManager.IMPORTANCE_LOW,
            )
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildForegroundInfo(
        notificationId: Int,
        title: String,
        current: Int,
        total: Int,
        hideTitle: Boolean,
    ): ForegroundInfo {
        val displayTitle = if (hideTitle) "오프라인 다운로드" else title.take(40)
        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(displayTitle)
            .setContentText("$current / $total 페이지 저장 중")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total.coerceAtLeast(1), current, total == 0)
        if (hideTitle) {
            builder.setVisibility(NotificationCompat.VISIBILITY_SECRET)
        }
        val notification = builder.build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    companion object {
        const val KEY_GALLERY_ID = "gallery_id"
        private const val CONCURRENT_PAGE_DOWNLOADS = 4
        private const val CHANNEL_ID = "hentaichan_offline_downloads"
        private const val NOTIFICATION_BASE_ID = 40_000
    }
}
