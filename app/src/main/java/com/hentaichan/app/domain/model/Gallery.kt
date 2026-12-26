package com.hentaichan.app.domain.model

enum class GalleryCategory(val id: Int) {
    DOUJINSHI(1),
    MANGA(2),
    ARTIST_CG(3),
    GAME_CG(4),
    WESTERN(5),
    IMAGE_SET(6),
    NON_H(7),
    COSPLAY(8),
    ASIAN_PORN(9),
    MISC(10),
    PRIVATE(11);

    companion object {
        val DEFAULT_SELECTED: Set<GalleryCategory> = setOf(DOUJINSHI, MANGA)

        fun fromId(id: Int): GalleryCategory = entries.firstOrNull { it.id == id } ?: MISC
    }
}

enum class ExpungedState(val code: Int) {
    NONE(0),
    EXPUNGED(1),
    DELETED(2);

    companion object {
        fun fromCode(code: Int): ExpungedState = entries.firstOrNull { it.code == code } ?: NONE
    }
}

enum class ArchiveSource(val code: Int) {
    NONE(0),
    EXHENTAI(1),
    HITOMI(2);

    companion object {
        fun fromCode(code: Int): ArchiveSource = entries.firstOrNull { it.code == code } ?: NONE
    }
}

data class GalleryTag(
    val id: Long,
    val namespace: String,
    val name: String,
) {
    val canonical: String
        get() = "$namespace:$name"
}

data class GalleryTorrent(
    val hash: String,
    val addedAtMillis: Long,
    val name: String,
    val totalSizeBytes: Long,
    val fileSizeBytes: Long,
)

data class Gallery(
    val id: Long,
    val token: String,
    val title: String,
    val titleJapanese: String,
    val category: GalleryCategory,
    val originalThumbUrl: String,
    val thumbExtension: String,
    val uploader: String?,
    val postedAtMillis: Long,
    val updatedAtMillis: Long,
    val fileCount: Int,
    val fileSizeBytes: Long,
    val expungedState: ExpungedState,
    val blocked: Int,
    val ratingRaw: Int,
    val torrentCount: Int,
    val parentGid: Long?,
    val currentGid: Long?,
    val firstGid: Long?,
    val archiveSource: ArchiveSource,
    val views: Long,
    val tags: List<GalleryTag>,
    val torrents: List<GalleryTorrent>,
    val favoriteIndex: Long? = null,
    val favoriteAddedAtMillis: Long? = null,
) {
    val ratingScore: Double
        get() = ratingRaw / 100.0

    val isReadable: Boolean
        get() = archiveSource != ArchiveSource.NONE

    val isBlocked: Boolean
        get() = blocked != 0

    val hasNewerVersion: Boolean
        get() = currentGid != null

    fun coverThumbnailUrl(thumbServerUrl: String): String {
        val base = thumbServerUrl.trimEnd('/')
        val step1 = id / 1_000_000L
        val step2 = (id % 1_000_000L) / 1_000L
        val step3 = id % 1_000L
        return "$base/$step1/$step2/$step3.$thumbExtension"
    }
}
