package com.hentaichan.app.domain.backup

import com.hentaichan.app.domain.model.BlacklistType
import com.hentaichan.app.domain.model.BookmarkType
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
data class BackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMillis: Long,
    val folders: List<BackupFolderDto> = emptyList(),
    val bookmarks: List<BackupBookmarkDto> = emptyList(),
    val readingHistory: List<BackupHistoryDto> = emptyList(),
    val blacklist: List<BackupBlacklistDto> = emptyList(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

object BackupSerializer {
    private const val MAX_BACKUP_BYTES = 10 * 1024 * 1024
    private const val MAX_ITEMS_PER_SECTION = 20_000

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(payload: BackupPayload): String = json.encodeToString(payload)

    fun decodeAndValidate(rawJson: String): Result<BackupPayload> = runCatching {
        require(rawJson.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
            "백업 파일 크기가 허용 한도를 초과했습니다."
        }
        val payload = json.decodeFromString(BackupPayload.serializer(), rawJson)
        require(payload.schemaVersion == BackupPayload.CURRENT_SCHEMA_VERSION) {
            "지원하지 않는 백업 스키마 버전입니다: ${payload.schemaVersion}"
        }
        require(payload.folders.size <= MAX_ITEMS_PER_SECTION) { "폴더 개수가 너무 많습니다." }
        require(payload.bookmarks.size <= MAX_ITEMS_PER_SECTION) { "북마크 개수가 너무 많습니다." }
        require(payload.readingHistory.size <= MAX_ITEMS_PER_SECTION) { "읽기 기록 개수가 너무 많습니다." }
        require(payload.blacklist.size <= MAX_ITEMS_PER_SECTION) { "차단 항목 개수가 너무 많습니다." }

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
        )
    }
}
