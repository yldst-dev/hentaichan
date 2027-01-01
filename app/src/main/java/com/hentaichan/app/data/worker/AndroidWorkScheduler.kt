package com.hentaichan.app.data.worker

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.hentaichan.app.platform.BackgroundWorkScheduler
import com.hentaichan.app.platform.ExternalImportWorkState
import com.hentaichan.app.platform.PlatformFileRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AndroidWorkScheduler(
    private val context: Context,
) : BackgroundWorkScheduler {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _externalImportState = MutableStateFlow<ExternalImportWorkState>(ExternalImportWorkState.Idle)
    override val externalImportState: StateFlow<ExternalImportWorkState> = _externalImportState.asStateFlow()

    private val _preTranslateNotices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    override val preTranslateNotices: SharedFlow<String> = _preTranslateNotices.asSharedFlow()

    @Volatile
    private var lastHandledImportWorkId: String? = null

    init {
        scope.launch {
            WorkManager.getInstance(context)
                .getWorkInfosForUniqueWorkFlow(IMPORT_WORK_NAME)
                .collect { infos ->
                    val info = infos.firstOrNull() ?: return@collect
                    when (info.state) {
                        WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING -> {
                            val stage = info.progress.getString(ExternalImportWorker.KEY_STAGE)
                                ?: "외부 라이브러리 가져오는 중..."
                            val done = info.progress.getInt(ExternalImportWorker.KEY_DONE, 0)
                            val total = info.progress.getInt(ExternalImportWorker.KEY_TOTAL, 0)
                            _externalImportState.value = ExternalImportWorkState.Running(stage, done, total)
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            val workId = info.id.toString()
                            if (lastHandledImportWorkId != workId) {
                                lastHandledImportWorkId = workId
                                val count = info.outputData.getInt(ExternalImportWorker.KEY_IMPORTED, 0)
                                val pages = info.outputData.getInt(ExternalImportWorker.KEY_PAGES, 0)
                                _externalImportState.value = ExternalImportWorkState.Succeeded(count, pages)
                            }
                        }
                        WorkInfo.State.FAILED -> {
                            val workId = info.id.toString()
                            if (lastHandledImportWorkId != workId) {
                                lastHandledImportWorkId = workId
                                val err = info.outputData.getString(ExternalImportWorker.KEY_ERROR)
                                    ?: "가져오기에 실패했습니다."
                                _externalImportState.value = ExternalImportWorkState.Failed(err)
                            }
                        }
                        WorkInfo.State.CANCELLED -> {
                            _externalImportState.value = ExternalImportWorkState.Idle
                        }
                        else -> Unit
                    }
                }
        }
    }

    override fun enqueueDownload(galleryId: Long, wifiOnly: Boolean) {
        val request = OneTimeWorkRequestBuilder<GalleryDownloadWorker>()
            .setInputData(workDataOf(GalleryDownloadWorker.KEY_GALLERY_ID to galleryId))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .build(),
            )
            .addTag("download_$galleryId")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueDownloadName(galleryId),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    override fun cancelDownload(galleryId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueDownloadName(galleryId))
    }

    override fun enqueuePreTranslate(galleryId: Long) {
        val request = OneTimeWorkRequestBuilder<GalleryPreTranslateWorker>()
            .setInputData(workDataOf(GalleryPreTranslateWorker.KEY_GALLERY_ID to galleryId))
            .addTag("pretranslate_$galleryId")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniquePreTranslateName(galleryId),
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    override fun cancelPreTranslate(galleryId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(uniquePreTranslateName(galleryId))
    }

    override fun enqueueTagDictionarySync() {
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

    override fun enqueueExternalFolderImport(treeRef: PlatformFileRef) {
        val uri = treeRef.uriString.toUri()
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val req = OneTimeWorkRequestBuilder<ExternalImportWorker>()
            .setInputData(ExternalImportWorker.makeInputData(ExternalImportWorker.MODE_FOLDER, listOf(uri)))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(IMPORT_WORK_NAME, ExistingWorkPolicy.REPLACE, req)
    }

    override fun enqueueExternalArchivesImport(refs: List<PlatformFileRef>) {
        if (refs.isEmpty()) return
        val uris = refs.map { it.uriString.toUri() }
        uris.forEach { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val req = OneTimeWorkRequestBuilder<ExternalImportWorker>()
            .setInputData(ExternalImportWorker.makeInputData(ExternalImportWorker.MODE_ARCHIVES, uris))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(IMPORT_WORK_NAME, ExistingWorkPolicy.REPLACE, req)
    }

    override fun consumeExternalImportTerminalState() {
        val current = _externalImportState.value
        if (current is ExternalImportWorkState.Succeeded || current is ExternalImportWorkState.Failed) {
            _externalImportState.value = ExternalImportWorkState.Idle
        }
    }

    private fun uniqueDownloadName(galleryId: Long) = "offline_download_$galleryId"
    private fun uniquePreTranslateName(galleryId: Long) = "gallery_pretranslate_$galleryId"

    companion object {
        private const val TAG_SYNC_WORK_NAME = "tag_dictionary_sync"
        private const val IMPORT_WORK_NAME = "external_library_import"
    }
}
