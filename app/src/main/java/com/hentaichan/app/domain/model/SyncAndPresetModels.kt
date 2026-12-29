package com.hentaichan.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class WebDavConfig(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val remoteFileName: String = "hentaichan-sync.json",
    val autoSyncOnStart: Boolean = false,
    val lastSyncedAtMillis: Long = 0L,
) {
    val isConfigured: Boolean
        get() = (serverUrl.trim().startsWith("https://") || serverUrl.trim().startsWith("http://")) &&
            serverUrl.trim().length > 10 &&
            remoteFileName.trim().isNotEmpty()
}

@Serializable
data class SavedSearchPreset(
    val id: String,
    val name: String,
    val query: SavedExploreQuery,
)

data class PinLockoutState(
    val failedAttempts: Int = 0,
    val lockedUntilMillis: Long = 0L,
)

data class StorageUsageSummary(
    val offlineGalleryBytes: Long = 0L,
    val imageCacheBytes: Long = 0L,
    val translationModelBytes: Long = 0L,
    val translationCachedPages: Int = 0,
) {
    val totalBytes: Long
        get() = offlineGalleryBytes + imageCacheBytes + translationModelBytes
}
