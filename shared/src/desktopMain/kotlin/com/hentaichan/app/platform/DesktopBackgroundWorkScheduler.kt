package com.hentaichan.app.platform

import com.hentaichan.app.data.local.entity.OfflineGalleryEntity
import com.hentaichan.app.data.local.entity.OfflinePageEntity
import com.hentaichan.app.data.remote.dto.GalleryTagDto
import com.hentaichan.app.di.AppContainer
import com.hentaichan.app.domain.model.DownloadStatus
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.translation.AlreadyInTargetLanguageException
import com.hentaichan.app.domain.translation.GalleryLanguageGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class DesktopBackgroundWorkScheduler(
    private val container: AppContainer,
) : BackgroundWorkScheduler {

    private val workScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadJobs = ConcurrentHashMap<Long, Job>()
    private val preTranslateJobs = ConcurrentHashMap<Long, Job>()
    @Volatile
    private var tagSyncJob: Job? = null
    @Volatile
    private var importJob: Job? = null

    private val _externalImportState = MutableStateFlow<ExternalImportWorkState>(ExternalImportWorkState.Idle)
    override val externalImportState: StateFlow<ExternalImportWorkState> = _externalImportState.asStateFlow()

    private val _preTranslateNotices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    override val preTranslateNotices: SharedFlow<String> = _preTranslateNotices.asSharedFlow()

    override fun enqueueDownload(galleryId: Long, wifiOnly: Boolean) {
        downloadJobs.remove(galleryId)?.cancel()
        val job = workScope.launch {
            runGalleryDownload(galleryId)
        }
        downloadJobs[galleryId] = job
        job.invokeOnCompletion { downloadJobs.remove(galleryId, job) }
    }

    override fun cancelDownload(galleryId: Long) {
        downloadJobs.remove(galleryId)?.cancel()
    }

    override fun enqueuePreTranslate(galleryId: Long) {
        if (preTranslateJobs[galleryId]?.isActive == true) return
        val job = workScope.launch {
            runPreTranslate(galleryId)
        }
        preTranslateJobs[galleryId] = job
        job.invokeOnCompletion { preTranslateJobs.remove(galleryId, job) }
    }

    override fun cancelPreTranslate(galleryId: Long) {
        preTranslateJobs.remove(galleryId)?.cancel()
    }

    override fun enqueueTagDictionarySync() {
        if (tagSyncJob?.isActive == true) return
        tagSyncJob = workScope.launch {
            runCatching { container.galleryRepository.syncTagDictionaryFromRemote() }
        }
    }

    override fun enqueueExternalFolderImport(treeRef: PlatformFileRef) {
        importJob?.cancel()
        importJob = workScope.launch {
            _externalImportState.value = ExternalImportWorkState.Running("외부 폴더 스캔 중...", 0, 1)
            val result = container.externalLibraryImporter.importMangaFromTreeRef(treeRef) { progress ->
                _externalImportState.value = ExternalImportWorkState.Running(
                    stage = progress.stage,
                    done = progress.completed,
                    total = progress.total,
                )
            }
            _externalImportState.value = result.fold(
                onSuccess = { ExternalImportWorkState.Succeeded(it.importedCount, it.totalPages) },
                onFailure = { ExternalImportWorkState.Failed(it.localizedMessage ?: "가져오기에 실패했습니다.") },
            )
        }
    }

    override fun enqueueExternalArchivesImport(refs: List<PlatformFileRef>) {
        importJob?.cancel()
        importJob = workScope.launch {
            _externalImportState.value = ExternalImportWorkState.Running("압축 파일 가져오는 중...", 0, refs.size)
            val result = container.externalLibraryImporter.importMangaArchives(refs) { progress ->
                _externalImportState.value = ExternalImportWorkState.Running(
                    stage = progress.stage,
                    done = progress.completed,
                    total = progress.total,
                )
            }
            _externalImportState.value = result.fold(
                onSuccess = { ExternalImportWorkState.Succeeded(it.importedCount, it.totalPages) },
                onFailure = { ExternalImportWorkState.Failed(it.localizedMessage ?: "가져오기에 실패했습니다.") },
            )
        }
    }

    override fun consumeExternalImportTerminalState() {
        val current = _externalImportState.value
        if (current is ExternalImportWorkState.Succeeded || current is ExternalImportWorkState.Failed) {
            _externalImportState.value = ExternalImportWorkState.Idle
        }
    }

    private suspend fun runGalleryDownload(galleryId: Long) = withContext(Dispatchers.IO) {
        val offlineDao = container.offlineGalleryDao
        val storageManager = container.offlineStorageManager
        val completedCount = AtomicInteger(0)
        try {
            val detail = container.signedUrlCache.refreshGallery(galleryId)
            val gallery = detail.gallery
            val targetDir = storageManager.galleryDir(galleryId)
            val totalPages = detail.pages.size

            val config = container.catalogClient.getServerConfig()
            val coverUrl = gallery.coverThumbnailUrl(config.thumbServerUrl)
            val coverFile = File(targetDir, "cover.${gallery.thumbExtension}")
            if (!coverFile.exists()) {
                runCatching { downloadToFile(coverUrl, coverFile) }
            }

            val serializedTags = container.json.encodeToString(
                gallery.tags.map { GalleryTagDto(it.id, listOf(it.namespace, it.name)) },
            )
            offlineDao.upsertGallery(
                OfflineGalleryEntity(
                    galleryId = galleryId,
                    title = gallery.title,
                    titleJapanese = gallery.titleJapanese,
                    categoryId = gallery.category.id,
                    uploader = gallery.uploader,
                    fileCount = totalPages,
                    downloadedPages = 0,
                    status = DownloadStatus.DOWNLOADING.name,
                    tagsJson = serializedTags,
                    coverPath = if (coverFile.exists()) coverFile.absolutePath else "",
                    updatedAtMillis = System.currentTimeMillis(),
                ),
            )

            val concurrency = container.bypassConfigProvider.current().maxConcurrentImageDownloads.coerceIn(2, 16)
            val semaphore = Semaphore(concurrency)
            coroutineScope {
                detail.pages.map { page ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            if (!isActive) return@withPermit
                            val ext = page.image.extension.ifBlank { "webp" }
                            val pageFile = File(targetDir, String.format(Locale.ROOT, "%04d.%s", page.index + 1, ext))
                            if (!pageFile.exists() || pageFile.length() == 0L) {
                                downloadToFile(page.image.url, pageFile)
                            }
                            offlineDao.upsertPage(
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
                            offlineDao.updateProgress(
                                galleryId = galleryId,
                                status = DownloadStatus.DOWNLOADING.name,
                                downloadedPages = done,
                                updatedAt = System.currentTimeMillis(),
                            )
                        }
                    }
                }.awaitAll()
            }

            offlineDao.updateProgress(
                galleryId = galleryId,
                status = DownloadStatus.COMPLETED.name,
                downloadedPages = completedCount.get(),
                updatedAt = System.currentTimeMillis(),
            )
        } catch (cancel: CancellationException) {
            withContext(NonCancellable) {
                offlineDao.updateProgress(
                    galleryId = galleryId,
                    status = DownloadStatus.PAUSED.name,
                    downloadedPages = completedCount.get(),
                    updatedAt = System.currentTimeMillis(),
                )
            }
            throw cancel
        } catch (_: Exception) {
            offlineDao.updateStatus(
                galleryId = galleryId,
                status = DownloadStatus.FAILED.name,
                updatedAt = System.currentTimeMillis(),
            )
        }
    }

    private suspend fun runPreTranslate(galleryId: Long) = withContext(Dispatchers.IO) {
        val readerSettings = container.settingsRepository.readerSettings.first()
        val detail = runCatching {
            container.galleryRepository.getGalleryDetail(galleryId, preferOffline = true)
        }.getOrNull() ?: return@withContext
        if (GalleryLanguageGuard.isTargetLanguageGallery(detail.gallery.tags)) {
            _preTranslateNotices.tryEmit("이미 한국어 작품이어서 사전 번역을 취소했습니다.")
            return@withContext
        }
        val hints = detail.gallery.tags
            .filter { it.namespace in PRETRANSLATE_HINT_NAMESPACES }
            .mapNotNull { it.name.takeIf(String::isNotBlank) }
            .distinct()
            .take(8)
        val previousLines = ArrayDeque<String>()
        for (page in detail.pages) {
            if (!isActive) return@withContext
            try {
                val res = container.translationOrchestrator.translatePage(
                    galleryId = galleryId,
                    page = page,
                    readMode = readerSettings.defaultReadMode.takeIf { it != ReadMode.DOUBLE_PAGE } ?: ReadMode.RTL,
                    autoCrop = readerSettings.autoCropMargins,
                    tagHintsKorean = hints,
                    previousPageLines = previousLines.toList(),
                    galleryTags = detail.gallery.tags,
                )
                res.blocks.takeLast(4).forEach { block ->
                    if (block.translatedText.isNotBlank()) {
                        previousLines.addLast(block.translatedText.take(60))
                        while (previousLines.size > 4) previousLines.removeFirst()
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (targetLang: AlreadyInTargetLanguageException) {
                _preTranslateNotices.tryEmit(targetLang.message ?: "이미 한국어 작품이어서 사전 번역을 취소했습니다.")
                return@withContext
            } catch (_: Throwable) {
            }
        }
    }

    private fun downloadToFile(url: String, destination: File) {
        val request = Request.Builder().url(url).get().build()
        val temp = File(destination.parentFile, "${destination.name}.part")
        try {
            container.imageOkHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body ?: error("빈 응답")
                body.byteStream().use { input ->
                    temp.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
            if (destination.exists()) destination.delete()
            if (!temp.renameTo(destination)) {
                temp.copyTo(destination, overwrite = true)
                temp.delete()
            }
        } catch (t: Throwable) {
            temp.delete()
            throw t
        }
    }

    companion object {
        private val PRETRANSLATE_HINT_NAMESPACES = setOf(
            "female", "male", "mixed", "other", "parody", "character", "artist",
        )
    }
}
