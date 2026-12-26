package com.hentaichan.app.data.remote.dto

import com.hentaichan.app.domain.model.ArchiveSource
import com.hentaichan.app.domain.model.ExpungedState
import com.hentaichan.app.domain.model.Gallery
import com.hentaichan.app.domain.model.GalleryCategory
import com.hentaichan.app.domain.model.GalleryDetail
import com.hentaichan.app.domain.model.GalleryPage
import com.hentaichan.app.domain.model.GalleryTag
import com.hentaichan.app.domain.model.GalleryTorrent
import com.hentaichan.app.domain.model.PageMedia
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Serializable
data class ThumbServerDto(
    val url: String = "",
)

@Serializable
data class ServerConfigDto(
    val searchLimit: Int? = null,
    val offsetLimit: Int? = null,
    val allCategories: List<Int>? = null,
    val thumbServer: ThumbServerDto? = null,
)

@Serializable
data class GalleryTagDto(
    val id: Long,
    val tag: List<String> = emptyList(),
)

@Serializable
data class GalleryTorrentDto(
    val hash: String,
    val added: Long = 0L,
    val name: String = "",
    val tsize: Long = 0L,
    val fsize: Long = 0L,
)

@Serializable
data class GalleryItemDto(
    val id: Long,
    val token: String = "",
    val title: String = "",
    @SerialName("title_jpn") val titleJpn: String = "",
    val category: Int = 10,
    val thumb: String = "",
    @SerialName("thumb_extension") val thumbExtension: String = "webp",
    val uploader: String? = null,
    val posted: Long = 0L,
    val filecount: Int = 0,
    val filesize: Long = 0L,
    val expunged: Int = 0,
    val blocked: Int = 0,
    val rating: Int = 0,
    val torrentcount: Int = 0,
    @SerialName("parent_gid") val parentGid: Long? = null,
    @SerialName("current_gid") val currentGid: Long? = null,
    @SerialName("first_gid") val firstGid: Long? = null,
    val updated: Long = 0L,
    val archived: Int = 0,
    val views: Long = 0L,
    val tags: List<GalleryTagDto> = emptyList(),
    val torrents: List<GalleryTorrentDto> = emptyList(),
    @SerialName("_index") val favoriteIndex: Long? = null,
    @SerialName("_time") val favoriteAddedAtMillis: Long? = null,
)

@Serializable
data class PageMediaDto(
    val id: String,
    val server: Int = 0,
    val extension: String = "webp",
    val size: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val orientation: Int? = null,
    val url: String,
)

@Serializable
data class GalleryFileDto(
    val id: String,
    val name: String = "",
    val image: PageMediaDto,
    val thumbnail: PageMediaDto,
)

@Serializable
data class GalleryDetailDto(
    val id: Long,
    val token: String = "",
    val title: String = "",
    @SerialName("title_jpn") val titleJpn: String = "",
    val category: Int = 10,
    val thumb: String = "",
    @SerialName("thumb_extension") val thumbExtension: String = "webp",
    val uploader: String? = null,
    val posted: Long = 0L,
    val filecount: Int = 0,
    val filesize: Long = 0L,
    val expunged: Int = 0,
    val blocked: Int = 0,
    val rating: Int = 0,
    val torrentcount: Int = 0,
    @SerialName("parent_gid") val parentGid: Long? = null,
    @SerialName("current_gid") val currentGid: Long? = null,
    @SerialName("first_gid") val firstGid: Long? = null,
    val updated: Long = 0L,
    val archived: Int = 0,
    val views: Long = 0L,
    val tags: List<GalleryTagDto> = emptyList(),
    val torrents: List<GalleryTorrentDto> = emptyList(),
    val files: List<GalleryFileDto> = emptyList(),
)

fun GalleryTagDto.toDomain(): GalleryTag {
    val namespace = if (tag.size >= 2) tag[0] else "other"
    val name = if (tag.size >= 2) tag[1] else tag.firstOrNull().orEmpty()
    return GalleryTag(id = id, namespace = namespace, name = name)
}

fun GalleryTorrentDto.toDomain(): GalleryTorrent = GalleryTorrent(
    hash = hash,
    addedAtMillis = added * 1000L,
    name = name,
    totalSizeBytes = tsize,
    fileSizeBytes = fsize,
)

fun GalleryItemDto.toDomain(): Gallery = Gallery(
    id = id,
    token = token,
    title = title,
    titleJapanese = titleJpn,
    category = GalleryCategory.fromId(category),
    originalThumbUrl = thumb,
    thumbExtension = thumbExtension,
    uploader = uploader,
    postedAtMillis = posted * 1000L,
    updatedAtMillis = updated,
    fileCount = filecount,
    fileSizeBytes = filesize,
    expungedState = ExpungedState.fromCode(expunged),
    blocked = blocked,
    ratingRaw = rating,
    torrentCount = torrentcount,
    parentGid = parentGid,
    currentGid = currentGid,
    firstGid = firstGid,
    archiveSource = ArchiveSource.fromCode(archived),
    views = views,
    tags = tags.map { it.toDomain() },
    torrents = torrents.map { it.toDomain() },
    favoriteIndex = favoriteIndex,
    favoriteAddedAtMillis = favoriteAddedAtMillis,
)

fun PageMediaDto.toDomain(): PageMedia = PageMedia(
    id = id,
    server = server,
    extension = extension,
    sizeBytes = size,
    width = width,
    height = height,
    orientation = orientation,
    url = url,
    expiresAtEpochSeconds = extractExpiresParam(url),
)

fun GalleryDetailDto.toDomain(): GalleryDetail {
    val gallery = Gallery(
        id = id,
        token = token,
        title = title,
        titleJapanese = titleJpn,
        category = GalleryCategory.fromId(category),
        originalThumbUrl = thumb,
        thumbExtension = thumbExtension,
        uploader = uploader,
        postedAtMillis = posted * 1000L,
        updatedAtMillis = updated,
        fileCount = filecount,
        fileSizeBytes = filesize,
        expungedState = ExpungedState.fromCode(expunged),
        blocked = blocked,
        ratingRaw = rating,
        torrentCount = torrentcount,
        parentGid = parentGid,
        currentGid = currentGid,
        firstGid = firstGid,
        archiveSource = ArchiveSource.fromCode(archived),
        views = views,
        tags = tags.map { it.toDomain() },
        torrents = torrents.map { it.toDomain() },
    )
    val pages = files.mapIndexed { index, file ->
        GalleryPage(
            index = index,
            id = file.id,
            name = file.name,
            image = file.image.toDomain(),
            thumbnail = file.thumbnail.toDomain(),
        )
    }
    val minExpires = pages
        .flatMap { listOfNotNull(it.image.expiresAtEpochSeconds, it.thumbnail.expiresAtEpochSeconds) }
        .minOrNull()
    return GalleryDetail(
        gallery = gallery,
        pages = pages,
        minExpiresAtEpochSeconds = minExpires,
    )
}

internal fun extractExpiresParam(url: String): Long? {
    return url.toHttpUrlOrNull()?.queryParameter("expires")?.toLongOrNull()
}
