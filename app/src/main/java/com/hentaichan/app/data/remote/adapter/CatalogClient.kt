package com.hentaichan.app.data.remote.adapter

import com.hentaichan.app.data.remote.api.KhentaiApi
import com.hentaichan.app.data.remote.dto.toDomain
import com.hentaichan.app.domain.model.Gallery
import com.hentaichan.app.domain.model.GalleryDetail
import com.hentaichan.app.domain.model.SearchParams
import com.hentaichan.app.domain.model.ServerConfig
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CatalogClient @Inject constructor(
    private val api: KhentaiApi,
    private val configLoader: ConfigLoader,
    private val readerParser: ReaderParser,
) {
    suspend fun getServerConfig(forceRefresh: Boolean = false): ServerConfig {
        return configLoader.getConfig(forceRefresh)
    }

    suspend fun search(params: SearchParams): List<Gallery> {
        val config = configLoader.getConfig()
        val query = params.toQueryMap(
            allCategoryIds = config.allCategories,
            offsetLimit = config.offsetLimit,
        )
        return api.search(query).map { it.toDomain() }
    }

    suspend fun searchCount(params: SearchParams): Long {
        val config = configLoader.getConfig()
        val query = params.toQueryMap(
            allCategoryIds = config.allCategories,
            offsetLimit = config.offsetLimit,
        )
        val raw = api.searchCount(query).use { it.string().trim() }
        return raw.toLongOrNull() ?: 0L
    }

    suspend fun searchTags(prefix: String): List<String> {
        val trimmed = prefix.trim()
        if (trimmed.isEmpty()) return emptyList()
        return api.searchTags(trimmed)
    }

    suspend fun fetchGalleryDetail(galleryId: Long): GalleryDetail {
        val html = api.fetchReaderHtml(galleryId).use { it.string() }
        return readerParser.parseGalleryDetail(html)
    }
}
