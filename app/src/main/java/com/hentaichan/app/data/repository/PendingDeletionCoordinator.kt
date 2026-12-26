package com.hentaichan.app.data.repository

import com.hentaichan.app.data.worker.OfflineStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil

enum class PendingDeletionKind {
    BOOKMARK,
    DOWNLOAD,
}

data class PendingUndoBanner(
    val kind: PendingDeletionKind,
    val message: String,
    val itemCount: Int,
    val remainingSeconds: Int,
    val remainingFraction: Float,
)

@Singleton
class PendingDeletionCoordinator internal constructor(
    private val scope: CoroutineScope,
    private val deleteBookmarks: suspend (Set<Long>) -> Unit,
    private val pauseDownloadWork: (Long) -> Unit,
    private val deleteDownload: suspend (Long) -> Unit,
    private val resumeDownload: (Long) -> Unit,
) {
    @Inject
    constructor(
        libraryRepository: LibraryRepository,
        offlineStorageManager: OfflineStorageManager,
    ) : this(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        deleteBookmarks = { ids -> libraryRepository.deleteBookmarksByIds(ids) },
        pauseDownloadWork = { gid -> offlineStorageManager.cancelDownloadWorkOnly(gid) },
        deleteDownload = { gid -> offlineStorageManager.cancelAndDeleteDownload(gid) },
        resumeDownload = { gid -> offlineStorageManager.enqueueDownload(gid) },
    )

    private data class ActiveDeletion(
        val kind: PendingDeletionKind,
        val ids: Set<Long>,
        val resumeOnUndoIds: Set<Long>,
        val baseMessage: String,
    )

    private val lock = Any()
    private var activeDeletion: ActiveDeletion? = null
    private var timerJob: Job? = null

    private val _pendingBookmarkIds = MutableStateFlow<Set<Long>>(emptySet())
    val pendingBookmarkIds: StateFlow<Set<Long>> = _pendingBookmarkIds.asStateFlow()

    private val _pendingDownloadIds = MutableStateFlow<Set<Long>>(emptySet())
    val pendingDownloadIds: StateFlow<Set<Long>> = _pendingDownloadIds.asStateFlow()

    private val _undoBanner = MutableStateFlow<PendingUndoBanner?>(null)
    val undoBanner: StateFlow<PendingUndoBanner?> = _undoBanner.asStateFlow()

    fun scheduleBookmarkDeletion(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val message = if (ids.size == 1) {
            "북마크를 삭제했습니다"
        } else {
            "북마크 ${ids.size}건을 삭제했습니다"
        }
        replacePendingDeletion(
            ActiveDeletion(
                kind = PendingDeletionKind.BOOKMARK,
                ids = ids,
                resumeOnUndoIds = emptySet(),
                baseMessage = message,
            ),
        )
    }

    fun scheduleDownloadDeletion(
        galleryIds: Set<Long>,
        activeDownloadIds: Set<Long> = emptySet(),
    ) {
        if (galleryIds.isEmpty()) return
        galleryIds.forEach { pauseDownloadWork(it) }
        val message = if (galleryIds.size == 1) {
            "다운로드 작품을 삭제했습니다"
        } else {
            "다운로드 작품 ${galleryIds.size}건을 삭제했습니다"
        }
        replacePendingDeletion(
            ActiveDeletion(
                kind = PendingDeletionKind.DOWNLOAD,
                ids = galleryIds,
                resumeOnUndoIds = activeDownloadIds.intersect(galleryIds),
                baseMessage = message,
            ),
        )
    }

    fun undo(): Boolean {
        val cancelled: ActiveDeletion
        synchronized(lock) {
            cancelled = activeDeletion ?: return false
            activeDeletion = null
            timerJob?.cancel()
            timerJob = null
            _pendingBookmarkIds.value = emptySet()
            _pendingDownloadIds.value = emptySet()
            _undoBanner.value = null
        }
        if (cancelled.kind == PendingDeletionKind.DOWNLOAD) {
            cancelled.resumeOnUndoIds.forEach { resumeDownload(it) }
        }
        return true
    }

    private fun replacePendingDeletion(next: ActiveDeletion) {
        val previousToCommit: ActiveDeletion?
        synchronized(lock) {
            previousToCommit = activeDeletion
            timerJob?.cancel()
            activeDeletion = next
            when (next.kind) {
                PendingDeletionKind.BOOKMARK -> {
                    _pendingBookmarkIds.value = next.ids
                    _pendingDownloadIds.value = emptySet()
                }
                PendingDeletionKind.DOWNLOAD -> {
                    _pendingBookmarkIds.value = emptySet()
                    _pendingDownloadIds.value = next.ids
                }
            }
            _undoBanner.value = PendingUndoBanner(
                kind = next.kind,
                message = next.baseMessage,
                itemCount = next.ids.size,
                remainingSeconds = (UNDO_WINDOW_MILLIS / 1000L).toInt(),
                remainingFraction = 1f,
            )
            timerJob = scope.launch {
                runCountdownAndCommit(next)
            }
        }
        if (previousToCommit != null) {
            scope.launch { commitDeletion(previousToCommit) }
        }
    }

    private suspend fun runCountdownAndCommit(target: ActiveDeletion) {
        var remainingMillis = UNDO_WINDOW_MILLIS
        while (remainingMillis > 0L) {
            val step = minOf(COUNTDOWN_TICK_MILLIS, remainingMillis)
            delay(step)
            remainingMillis -= step
            synchronized(lock) {
                if (activeDeletion !== target) return
                if (remainingMillis > 0L) {
                    _undoBanner.value = PendingUndoBanner(
                        kind = target.kind,
                        message = target.baseMessage,
                        itemCount = target.ids.size,
                        remainingSeconds = ceil(remainingMillis / 1000.0).toInt().coerceAtLeast(1),
                        remainingFraction = (remainingMillis.toFloat() / UNDO_WINDOW_MILLIS.toFloat())
                            .coerceIn(0f, 1f),
                    )
                }
            }
        }

        val shouldCommit = synchronized(lock) {
            if (activeDeletion !== target) {
                false
            } else {
                activeDeletion = null
                timerJob = null
                _undoBanner.value = null
                true
            }
        }
        if (!shouldCommit) return

        commitDeletion(target)
        synchronized(lock) {
            if (activeDeletion == null) {
                if (target.kind == PendingDeletionKind.BOOKMARK) {
                    _pendingBookmarkIds.value = emptySet()
                } else {
                    _pendingDownloadIds.value = emptySet()
                }
            }
        }
    }

    private suspend fun commitDeletion(deletion: ActiveDeletion) {
        when (deletion.kind) {
            PendingDeletionKind.BOOKMARK -> deleteBookmarks(deletion.ids)
            PendingDeletionKind.DOWNLOAD -> deletion.ids.forEach { deleteDownload(it) }
        }
    }

    companion object {
        const val UNDO_WINDOW_MILLIS: Long = 5_000L
        private const val COUNTDOWN_TICK_MILLIS: Long = 100L
    }
}
