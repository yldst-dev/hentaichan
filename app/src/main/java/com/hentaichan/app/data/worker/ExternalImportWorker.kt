package com.hentaichan.app.data.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.hentaichan.app.data.importer.ExternalLibraryImporter
import com.hentaichan.app.data.preferences.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class ExternalImportWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val importer: ExternalLibraryImporter,
    private val settingsRepository: SettingsRepository,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val mode = inputData.getString(KEY_MODE) ?: return Result.failure()
        val rawUris = inputData.getStringArray(KEY_URIS)?.map { it.toUri() }.orEmpty()
        if (rawUris.isEmpty()) return Result.failure()

        ensureChannel()
        val hideTitles = settingsRepository.privacySettings.value.hideNotificationTitles
        setForeground(createForegroundInfo("외부 라이브러리 가져오는 중", 0, rawUris.size, hideTitles))

        val outcome = when (mode) {
            MODE_FOLDER -> importer.importMangaFromTreeUri(
                treeUri = rawUris.first(),
                onProgress = { progress ->
                    val label = if (hideTitles) "폴더 가져오기" else progress.stage
                    setProgressAsync(workDataOf(KEY_STAGE to label, KEY_DONE to progress.completed, KEY_TOTAL to progress.total))
                    setForegroundAsync(createForegroundInfo(label, progress.completed, progress.total.coerceAtLeast(1), hideTitles))
                },
            )
            MODE_ARCHIVES -> importer.importMangaArchives(
                uris = rawUris,
                onProgress = { progress ->
                    val label = if (hideTitles) "압축 파일 가져오기" else progress.stage
                    setProgressAsync(workDataOf(KEY_STAGE to label, KEY_DONE to progress.completed, KEY_TOTAL to progress.total))
                    setForegroundAsync(createForegroundInfo(label, progress.completed, progress.total.coerceAtLeast(1), hideTitles))
                },
            )
            else -> return Result.failure()
        }

        return outcome.fold(
            onSuccess = { summary ->
                Result.success(
                    workDataOf(
                        KEY_IMPORTED to summary.importedCount,
                        KEY_PAGES to summary.totalPages,
                    ),
                )
            },
            onFailure = { err ->
                Result.failure(workDataOf(KEY_ERROR to (err.localizedMessage ?: "가져오기에 실패했습니다.")))
            },
        )
    }

    private fun ensureChannel() {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "외부 라이브러리 가져오기", NotificationManager.IMPORTANCE_LOW),
            )
        }
    }

    private fun createForegroundInfo(
        stage: String,
        done: Int,
        total: Int,
        hideTitles: Boolean,
    ): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(if (hideTitles) "외부 라이브러리 가져오기" else stage)
            .setContentText("$done / $total 처리 중")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total.coerceAtLeast(1), done.coerceAtMost(total), total <= 0)
            .setVisibility(
                if (hideTitles) NotificationCompat.VISIBILITY_SECRET else NotificationCompat.VISIBILITY_PRIVATE,
            )
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val KEY_MODE = "import_mode"
        const val KEY_URIS = "import_uris"
        const val KEY_STAGE = "stage"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_IMPORTED = "imported"
        const val KEY_PAGES = "pages"
        const val KEY_ERROR = "error"
        const val MODE_FOLDER = "folder"
        const val MODE_ARCHIVES = "archives"
        private const val CHANNEL_ID = "hentaichan_external_import"
        private const val NOTIFICATION_ID = 42001

        fun makeInputData(mode: String, uris: List<Uri>) = workDataOf(
            KEY_MODE to mode,
            KEY_URIS to uris.map { it.toString() }.toTypedArray(),
        )
    }
}
