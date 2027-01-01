package com.hentaichan.app.data.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.repository.GalleryRepository
import com.hentaichan.app.data.translation.MangaTranslationOrchestrator
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.translation.AlreadyInTargetLanguageException
import com.hentaichan.app.domain.translation.GalleryLanguageGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

class GalleryPreTranslateWorker(
    appContext: Context,
    workerParams: WorkerParameters,
    private val galleryRepository: GalleryRepository,
    private val orchestrator: MangaTranslationOrchestrator,
    private val settingsRepository: SettingsRepository,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val galleryId = inputData.getLong(KEY_GALLERY_ID, -1L)
        if (galleryId <= 0L) return Result.failure()

        ensureChannel()
        val readerSettings = settingsRepository.readerSettings.first()
        val hideTitles = settingsRepository.privacySettings.value.hideNotificationTitles
        val detail = runCatching {
            galleryRepository.getGalleryDetail(galleryId, preferOffline = true)
        }.getOrElse {
            return Result.failure(workDataOf(KEY_ERROR to (it.localizedMessage ?: "작품 정보를 불러오지 못했습니다.")))
        }
        val total = detail.pages.size
        if (total == 0) return Result.success()

        if (GalleryLanguageGuard.isTargetLanguageGallery(detail.gallery.tags)) {
            return Result.success(
                workDataOf(KEY_CANCELLED_REASON to "이미 한국어 작품이어서 사전 번역을 취소했습니다."),
            )
        }

        val displayTitle = if (hideTitles) "만화 번역 준비" else detail.gallery.title.take(36)
        setForeground(createForegroundInfo(galleryId, displayTitle, 0, total, hideTitles))

        val hints = detail.gallery.tags
            .filter { it.namespace in PRETRANSLATE_HINT_NAMESPACES }
            .mapNotNull { it.name.takeIf(String::isNotBlank) }
            .distinct()
            .take(8)
        val previousLines = ArrayDeque<String>()
        var translatedCount = 0

        for ((idx, page) in detail.pages.withIndex()) {
            if (isStopped) return Result.success()
            try {
                val res = orchestrator.translatePage(
                    galleryId = galleryId,
                    page = page,
                    readMode = readerSettings.defaultReadMode.takeIf { it != ReadMode.DOUBLE_PAGE } ?: ReadMode.RTL,
                    autoCrop = readerSettings.autoCropMargins,
                    tagHintsKorean = hints,
                    previousPageLines = previousLines.toList(),
                    galleryTags = detail.gallery.tags,
                )
                translatedCount++
                res.blocks.takeLast(4).forEach { block ->
                    if (block.translatedText.isNotBlank()) {
                        previousLines.addLast(block.translatedText.take(60))
                        while (previousLines.size > 4) previousLines.removeFirst()
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (targetLang: AlreadyInTargetLanguageException) {
                return Result.success(
                    workDataOf(
                        KEY_CANCELLED_REASON to (targetLang.message ?: "이미 한국어 작품이어서 사전 번역을 취소했습니다."),
                    ),
                )
            } catch (_: Throwable) {
            }
            setProgress(workDataOf(KEY_DONE to (idx + 1), KEY_TOTAL to total))
            setForeground(createForegroundInfo(galleryId, displayTitle, idx + 1, total, hideTitles))
        }

        return Result.success(workDataOf(KEY_DONE to translatedCount, KEY_TOTAL to total))
    }

    private fun ensureChannel() {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "만화 사전 번역",
                NotificationManager.IMPORTANCE_LOW,
            )
            manager.createNotificationChannel(channel)
        }
    }

    private fun createForegroundInfo(
        galleryId: Long,
        title: String,
        current: Int,
        total: Int,
        hideTitles: Boolean,
    ): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText("페이지 번역 중 ($current/$total)")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total.coerceAtLeast(1), current.coerceAtMost(total), false)
            .setVisibility(
                if (hideTitles) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PRIVATE,
            )
            .build()
        val notificationId = NOTIFICATION_ID_BASE + (galleryId % 10000L).toInt()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    companion object {
        const val KEY_GALLERY_ID = "gallery_id"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_ERROR = "error"
        const val KEY_CANCELLED_REASON = "cancelled_reason"
        private const val CHANNEL_ID = "hentaichan_pretranslate"
        private const val NOTIFICATION_ID_BASE = 41000
        private val PRETRANSLATE_HINT_NAMESPACES = setOf("female", "male", "mixed", "other", "parody", "character", "artist")
    }
}
