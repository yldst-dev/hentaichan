package com.hentaichan.app.domain.backup

import com.hentaichan.app.domain.model.BlacklistType
import com.hentaichan.app.domain.model.BookmarkType
import com.hentaichan.app.domain.model.SavedSearchPreset
import com.hentaichan.app.domain.security.SecretBox
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupFolderDto(
    val id: Long,
    val name: String,
    val createdAtMillis: Long,
)

@Serializable
data class BackupBookmarkDto(
    val folderName: String,
    val type: String,
    val targetKey: String,
    val galleryId: Long? = null,
    val title: String,
    val thumbUrl: String = "",
    val categoryId: Int = 10,
    val fileCount: Int = 0,
    val createdAtMillis: Long,
)

@Serializable
data class BackupHistoryDto(
    val galleryId: Long,
    val title: String,
    val thumbUrl: String,
    val categoryId: Int,
    val fileCount: Int,
    val lastReadPage: Int,
    val updatedAtMillis: Long,
)

@Serializable
data class BackupBlacklistDto(
    val type: String,
    val value: String,
    val createdAtMillis: Long,
)

@Serializable
data class BackupGlossaryDto(
    val galleryId: Long,
    val entries: Map<String, String> = emptyMap(),
    val toneOverride: String? = null,
    val updatedAtMillis: Long = 0L,
)

@Serializable
data class BackupPageBookmarkDto(
    val galleryId: Long,
    val pageIndex: Int,
    val note: String = "",
    val createdAtMillis: Long = 0L,
)

@Serializable
data class BackupReaderPrefsDto(
    val defaultReadMode: String = "RTL",
    val volumeKeyNavigation: Boolean = true,
    val invertVolumeKeys: Boolean = false,
    val invertTapZones: Boolean = false,
    val autoCropMargins: Boolean = false,
    val keepScreenOn: Boolean = true,
    val autoDoublePageOnUnfold: Boolean = true,
    val viewerBackground: String = "BLACK",
    val colorFilter: String = "NONE",
    val imageScaleMode: String = "FIT_SCREEN",
    val doublePageLtr: Boolean = false,
    val doublePageShiftOffset: Boolean = false,
    val orientationLock: String = "AUTO",
    val appThemeMode: String = "SYSTEM",
    val dynamicColorEnabled: Boolean = true,
    val downloadWifiOnly: Boolean = false,
)

@Serializable
data class BackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMillis: Long,
    val folders: List<BackupFolderDto> = emptyList(),
    val bookmarks: List<BackupBookmarkDto> = emptyList(),
    val readingHistory: List<BackupHistoryDto> = emptyList(),
    val blacklist: List<BackupBlacklistDto> = emptyList(),
    val readerPrefs: BackupReaderPrefsDto? = null,
    val enabledMasterFilters: List<String> = emptyList(),
    val savedSearchPresets: List<SavedSearchPreset> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val glossaries: List<BackupGlossaryDto> = emptyList(),
    val pageBookmarks: List<BackupPageBookmarkDto> = emptyList(),
) {
    fun mergeWith(remote: BackupPayload): BackupPayload {
        val preferRemotePrefs = remote.exportedAtMillis > exportedAtMillis

        val mergedFolders = LinkedHashMap<String, BackupFolderDto>()
        (folders + remote.folders).forEach { folder ->
            val existing = mergedFolders[folder.name]
            if (existing == null || folder.createdAtMillis < existing.createdAtMillis) {
                mergedFolders[folder.name] = folder
            }
        }

        val mergedBookmarks = LinkedHashMap<Triple<String, String, String>, BackupBookmarkDto>()
        (bookmarks + remote.bookmarks).forEach { bm ->
            val key = Triple(bm.folderName, bm.type, bm.targetKey)
            val existing = mergedBookmarks[key]
            if (existing == null || bm.createdAtMillis > existing.createdAtMillis) {
                mergedBookmarks[key] = bm
            }
        }

        val mergedHistory = LinkedHashMap<Long, BackupHistoryDto>()
        (readingHistory + remote.readingHistory).forEach { item ->
            val existing = mergedHistory[item.galleryId]
            if (existing == null ||
                item.updatedAtMillis > existing.updatedAtMillis ||
                (item.updatedAtMillis == existing.updatedAtMillis && item.lastReadPage > existing.lastReadPage)
            ) {
                mergedHistory[item.galleryId] = item
            }
        }

        val mergedBlacklist = LinkedHashMap<Pair<String, String>, BackupBlacklistDto>()
        (blacklist + remote.blacklist).forEach { entry ->
            val normalized = entry.copy(value = entry.value.trim().lowercase())
            val key = normalized.type to normalized.value
            if (key !in mergedBlacklist) {
                mergedBlacklist[key] = normalized
            }
        }

        val mergedPresets = LinkedHashMap<String, SavedSearchPreset>()
        val orderedPresets = if (preferRemotePrefs) remote.savedSearchPresets + savedSearchPresets else savedSearchPresets + remote.savedSearchPresets
        orderedPresets.forEach { preset ->
            val key = preset.name.trim().lowercase()
            if (key !in mergedPresets) {
                mergedPresets[key] = preset
            }
        }

        val mergedSearchHistory = LinkedHashSet<String>()
        if (preferRemotePrefs) {
            mergedSearchHistory.addAll(remote.searchHistory)
            mergedSearchHistory.addAll(searchHistory)
        } else {
            mergedSearchHistory.addAll(searchHistory)
            mergedSearchHistory.addAll(remote.searchHistory)
        }

        val mergedGlossaries = LinkedHashMap<Long, BackupGlossaryDto>()
        (glossaries + remote.glossaries).forEach { glossary ->
            val existing = mergedGlossaries[glossary.galleryId]
            if (existing == null || glossary.updatedAtMillis >= existing.updatedAtMillis) {
                mergedGlossaries[glossary.galleryId] = glossary
            }
        }

        val mergedPageBookmarks = LinkedHashMap<Pair<Long, Int>, BackupPageBookmarkDto>()
        (pageBookmarks + remote.pageBookmarks).forEach { pb ->
            val key = pb.galleryId to pb.pageIndex
            val existing = mergedPageBookmarks[key]
            if (existing == null || pb.createdAtMillis >= existing.createdAtMillis) {
                mergedPageBookmarks[key] = pb
            }
        }

        return BackupPayload(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            exportedAtMillis = maxOf(exportedAtMillis, remote.exportedAtMillis),
            folders = mergedFolders.values.toList(),
            bookmarks = mergedBookmarks.values.toList(),
            readingHistory = mergedHistory.values.sortedByDescending { it.updatedAtMillis },
            blacklist = mergedBlacklist.values.toList(),
            readerPrefs = if (preferRemotePrefs) remote.readerPrefs ?: readerPrefs else readerPrefs ?: remote.readerPrefs,
            enabledMasterFilters = (enabledMasterFilters + remote.enabledMasterFilters).distinct(),
            savedSearchPresets = mergedPresets.values.take(30),
            searchHistory = mergedSearchHistory.take(50),
            glossaries = mergedGlossaries.values.toList(),
            pageBookmarks = mergedPageBookmarks.values.toList(),
        )
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
    }
}

object BackupSerializer {
    private const val MAX_BACKUP_BYTES = 16 * 1024 * 1024
    private const val MAX_ITEMS_PER_SECTION = 20_000

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(payload: BackupPayload): String = json.encodeToString(payload)

    fun encodeWithOptionalPassword(payload: BackupPayload, password: String?): String {
        val plain = encode(payload)
        val trimmed = password?.trim().orEmpty()
        return if (trimmed.isNotEmpty()) {
            SecretBox.encryptWithPassword(plain, trimmed)
        } else {
            plain
        }
    }

    fun isEncryptedBackup(rawContent: String): Boolean = SecretBox.isEncryptedBackup(rawContent)

    fun decodeWithOptionalPassword(rawContent: String, password: String?): Result<BackupPayload> {
        val trimmed = rawContent.trim()
        if (SecretBox.isEncryptedBackup(trimmed)) {
            val pwd = password?.trim().orEmpty()
            if (pwd.isEmpty()) {
                return Result.failure(IllegalArgumentException("암호화된 백업 파일입니다. 복호화 비밀번호를 입력하세요."))
            }
            val decrypted = runCatching { SecretBox.decryptWithPassword(trimmed, pwd) }.getOrElse {
                return Result.failure(IllegalArgumentException("비밀번호가 올바르지 않거나 파일이 손상되었습니다."))
            }
            return decodeAndValidate(decrypted)
        }
        return decodeAndValidate(trimmed)
    }

    fun decodeAndValidate(rawJson: String): Result<BackupPayload> = runCatching {
        require(rawJson.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
            "백업 파일 크기가 허용 한도를 초과했습니다."
        }
        val payload = json.decodeFromString(BackupPayload.serializer(), rawJson)
        require(payload.schemaVersion in 1..BackupPayload.CURRENT_SCHEMA_VERSION) {
            "지원하지 않는 백업 스키마 버전입니다: ${payload.schemaVersion}"
        }
        require(payload.folders.size <= MAX_ITEMS_PER_SECTION) { "폴더 개수가 너무 많습니다." }
        require(payload.bookmarks.size <= MAX_ITEMS_PER_SECTION) { "북마크 개수가 너무 많습니다." }
        require(payload.readingHistory.size <= MAX_ITEMS_PER_SECTION) { "읽기 기록 개수가 너무 많습니다." }
        require(payload.blacklist.size <= MAX_ITEMS_PER_SECTION) { "차단 항목 개수가 너무 많습니다." }
        require(payload.glossaries.size <= MAX_ITEMS_PER_SECTION) { "용어집 항목이 너무 많습니다." }
        require(payload.pageBookmarks.size <= MAX_ITEMS_PER_SECTION) { "페이지 북마크 항목이 너무 많습니다." }

        val validBookmarkTypes = BookmarkType.entries.map { it.name }.toSet()
        val validBlacklistTypes = BlacklistType.entries.map { it.name }.toSet()

        payload.copy(
            folders = payload.folders.filter { it.name.isNotBlank() && it.name.length <= 64 },
            bookmarks = payload.bookmarks.filter {
                it.type in validBookmarkTypes &&
                    it.targetKey.isNotBlank() &&
                    it.folderName.isNotBlank() &&
                    it.title.length <= 512
            },
            readingHistory = payload.readingHistory.filter {
                it.galleryId > 0L && it.lastReadPage >= 0 && it.title.length <= 512
            },
            blacklist = payload.blacklist.filter {
                it.type in validBlacklistTypes && it.value.isNotBlank() && it.value.length <= 128
            },
            savedSearchPresets = payload.savedSearchPresets.filter {
                it.name.isNotBlank() && it.name.length <= 64
            }.take(30),
            searchHistory = payload.searchHistory.map { it.trim() }.filter { it.isNotBlank() && it.length <= 256 }.distinct().take(50),
            glossaries = payload.glossaries.filter { it.galleryId > 0L && it.entries.size <= 200 },
            pageBookmarks = payload.pageBookmarks.filter { it.galleryId > 0L && it.pageIndex >= 0 },
        )
    }
}
