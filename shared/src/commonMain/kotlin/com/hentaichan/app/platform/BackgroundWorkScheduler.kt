package com.hentaichan.app.platform

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

sealed interface ExternalImportWorkState {
    data object Idle : ExternalImportWorkState
    data class Running(val stage: String, val done: Int, val total: Int) : ExternalImportWorkState
    data class Succeeded(val importedCount: Int, val totalPages: Int) : ExternalImportWorkState
    data class Failed(val message: String) : ExternalImportWorkState
}

interface BackgroundWorkScheduler {
    val externalImportState: StateFlow<ExternalImportWorkState>
    val preTranslateNotices: SharedFlow<String>
    fun enqueueDownload(galleryId: Long, wifiOnly: Boolean)
    fun cancelDownload(galleryId: Long)
    fun enqueuePreTranslate(galleryId: Long)
    fun cancelPreTranslate(galleryId: Long)
    fun enqueueTagDictionarySync()
    fun enqueueExternalFolderImport(treeRef: PlatformFileRef)
    fun enqueueExternalArchivesImport(refs: List<PlatformFileRef>)
    fun consumeExternalImportTerminalState()
}
