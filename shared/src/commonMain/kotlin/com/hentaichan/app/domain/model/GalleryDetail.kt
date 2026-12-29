package com.hentaichan.app.domain.model

data class PageMedia(
    val id: String,
    val server: Int,
    val extension: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val orientation: Int?,
    val url: String,
    val expiresAtEpochSeconds: Long?,
) {
    val isRotatedDimensions: Boolean
        get() = orientation != null && orientation >= 5

    val effectiveWidth: Int
        get() = if (isRotatedDimensions) height else width

    val effectiveHeight: Int
        get() = if (isRotatedDimensions) width else height
}

data class GalleryPage(
    val index: Int,
    val id: String,
    val name: String,
    val image: PageMedia,
    val thumbnail: PageMedia,
)

data class GalleryDetail(
    val gallery: Gallery,
    val pages: List<GalleryPage>,
    val minExpiresAtEpochSeconds: Long?,
)
