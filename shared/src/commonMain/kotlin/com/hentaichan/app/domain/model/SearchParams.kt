package com.hentaichan.app.domain.model

enum class SearchSort(val queryValue: String) {
    ID_DESC("id_desc"),
    ID_ASC("id_asc"),
    POPULAR("popular"),
    RANDOM("random"),
    FAV_DESC("fav_desc"),
    FAV_ASC("fav_asc"),
}

data class SearchParams(
    val categories: Set<GalleryCategory> = GalleryCategory.entries.toSet(),
    val search: String = "",
    val uploader: String? = null,
    val minViews: Long? = null,
    val maxViews: Long? = null,
    val minRating: Int? = null,
    val maxRating: Int? = null,
    val minPages: Int? = null,
    val maxPages: Int? = null,
    val startDateEpochSeconds: Long? = null,
    val endDateEpochSeconds: Long? = null,
    val sort: SearchSort? = null,
    val nextId: Long? = null,
    val nextViews: Long? = null,
    val nextViewsId: Long? = null,
    val nextIndex: Long? = null,
    val offset: Int? = null,
) {
    fun toQueryMap(
        allCategoryIds: List<Int> = ServerConfig.DEFAULT_CATEGORIES,
        offsetLimit: Int = ServerConfig.DEFAULT_OFFSET_LIMIT,
    ): Map<String, String> = buildMap {
        val selectedIds = categories.map { it.id }.sorted()
        if (selectedIds.isNotEmpty() && !allCategoryIds.all { it in selectedIds }) {
            put("categories", selectedIds.joinToString(","))
        }
        val trimmedSearch = search.trim()
        if (trimmedSearch.isNotEmpty()) {
            put("search", trimmedSearch.take(MAX_SEARCH_LENGTH))
        }
        uploader?.trim()?.takeIf { it.isNotEmpty() }?.let {
            put("uploader", it.take(MAX_UPLOADER_LENGTH))
        }
        minViews?.takeIf { it >= 0 }?.let { put("min-views", it.toString()) }
        maxViews?.takeIf { it >= 0 }?.let { put("max-views", it.toString()) }
        minRating?.coerceIn(0, MAX_RATING)?.let { put("min-rating", it.toString()) }
        maxRating?.coerceIn(0, MAX_RATING)?.let { put("max-rating", it.toString()) }
        minPages?.coerceIn(1, MAX_PAGES)?.let { put("min-pages", it.toString()) }
        maxPages?.coerceIn(1, MAX_PAGES)?.let { put("max-pages", it.toString()) }
        startDateEpochSeconds?.let { put("start-date", it.toString()) }
        endDateEpochSeconds?.let { put("end-date", it.toString()) }
        sort?.let { put("sort", it.queryValue) }
        nextId?.takeIf { it >= 0 }?.let { put("next-id", it.toString()) }
        nextViews?.takeIf { it >= 0 }?.let { put("next-views", it.toString()) }
        nextViewsId?.takeIf { it >= 0 }?.let { put("next-views-id", it.toString()) }
        nextIndex?.takeIf { it >= 0 }?.let { put("next-index", it.toString()) }
        offset?.takeIf { it in 1..offsetLimit }?.let { put("offset", it.toString()) }
    }

    companion object {
        const val MAX_SEARCH_LENGTH = 255
        const val MAX_UPLOADER_LENGTH = 64
        const val MAX_RATING = 500
        const val MAX_PAGES = 2000
    }
}
