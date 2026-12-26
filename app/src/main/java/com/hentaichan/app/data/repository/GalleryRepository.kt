package com.hentaichan.app.data.repository

import android.content.Context
import android.net.Uri
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.hentaichan.app.data.local.dao.OfflineGalleryDao
import com.hentaichan.app.data.local.dao.TagDictionaryDao
import com.hentaichan.app.data.paging.GalleryPagingSource
import com.hentaichan.app.data.remote.adapter.CatalogClient
import com.hentaichan.app.data.remote.adapter.SignedUrlCache
import com.hentaichan.app.data.remote.adapter.TagDictionaryParser
import com.hentaichan.app.data.remote.api.KhentaiApi
import com.hentaichan.app.data.remote.dto.GalleryTagDto
import com.hentaichan.app.data.remote.dto.toDomain
import com.hentaichan.app.domain.model.ArchiveSource
import com.hentaichan.app.domain.model.DownloadStatus
import com.hentaichan.app.domain.model.ExpungedState
import com.hentaichan.app.domain.model.Gallery
import com.hentaichan.app.domain.model.GalleryCategory
import com.hentaichan.app.domain.model.GalleryDetail
import com.hentaichan.app.domain.model.GalleryPage
import com.hentaichan.app.domain.model.PageMedia
import com.hentaichan.app.domain.model.SearchParams
import com.hentaichan.app.domain.model.ServerConfig
import com.hentaichan.app.domain.model.TagSuggestion
import com.hentaichan.app.domain.search.HybridSearchPlan
import com.hentaichan.app.domain.search.SearchQueryBuilder
import com.hentaichan.app.domain.search.TagFilterChip
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GalleryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val catalogClient: CatalogClient,
    private val signedUrlCache: SignedUrlCache,
    private val tagDictionaryDao: TagDictionaryDao,
    private val tagDictionaryParser: TagDictionaryParser,
    private val offlineGalleryDao: OfflineGalleryDao,
    private val api: KhentaiApi,
    private val json: Json,
) {
    suspend fun getServerConfig(forceRefresh: Boolean = false): ServerConfig {
        return catalogClient.getServerConfig(forceRefresh)
    }

    fun searchPager(
        baseParams: SearchParams,
        tagChips: List<TagFilterChip>,
        freeText: String,
        globalBlockedTags: Set<String>,
        globalBlockedUploaders: Set<String>,
    ): Flow<PagingData<Gallery>> {
        val plan = SearchQueryBuilder.build(
            tagChips = tagChips,
            freeText = freeText,
            globalBlockedTags = globalBlockedTags,
            globalBlockedUploaders = globalBlockedUploaders,
        )
        return Pager(
            config = PagingConfig(
                pageSize = ServerConfig.DEFAULT_SEARCH_LIMIT,
                prefetchDistance = 12,
                enablePlaceholders = false,
            ),
            pagingSourceFactory = {
                GalleryPagingSource(
                    catalogClient = catalogClient,
                    baseParams = baseParams,
                    hybridPlan = plan,
                )
            },
        ).flow
    }

    suspend fun searchCount(
        baseParams: SearchParams,
        hybridPlan: HybridSearchPlan,
    ): Long {
        return catalogClient.searchCount(baseParams.copy(search = hybridPlan.serverSearchQuery))
    }

    suspend fun getGalleryDetail(galleryId: Long, preferOffline: Boolean = true): GalleryDetail {
        if (preferOffline) {
            loadOfflineGalleryDetail(galleryId)?.let { return it }
        }
        return signedUrlCache.getOrFetch(galleryId)
    }

    suspend fun autocompleteTags(input: String): List<TagSuggestion> {
        val trimmed = input.trim().removePrefix("-").removePrefix("+")
        if (trimmed.isEmpty()) return emptyList()

        val localMatches = withContext(Dispatchers.IO) {
            val sanitizedFts = buildFtsPrefixQuery(trimmed)
            val fts = if (sanitizedFts.isNotEmpty()) {
                runCatching { tagDictionaryDao.searchFts(sanitizedFts, limit = 15) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            if (fts.size >= 10) {
                fts
            } else {
                val fallback = tagDictionaryDao.searchFallback(trimmed, limit = 15)
                (fts + fallback).distinctBy { it.canonical }.take(15)
            }
        }.map {
            TagSuggestion(
                canonical = it.canonical,
                namespace = it.namespace,
                enName = it.enName,
                koName = it.koName,
                zhName = it.zhName,
            )
        }

        val isAsciiTagPrefix = Regex("""^[0-9a-zA-Z_.:-]+$""").matches(trimmed)
        if (!isAsciiTagPrefix || localMatches.size >= 10) {
            return localMatches
        }

        val remote = runCatching { catalogClient.searchTags(trimmed.lowercase()) }
            .getOrDefault(emptyList())
        if (remote.isEmpty()) return localMatches

        val localizedLookup = withContext(Dispatchers.IO) {
            tagDictionaryDao.findByCanonicals(remote).associateBy { it.canonical }
        }
        val remoteSuggestions = remote.map { canonical ->
            val parts = canonical.split(":", limit = 2)
            val existing = localizedLookup[canonical]
            TagSuggestion(
                canonical = canonical,
                namespace = parts.getOrElse(0) { "other" },
                enName = parts.getOrElse(1) { canonical },
                koName = existing?.koName.orEmpty(),
                zhName = existing?.zhName.orEmpty(),
            )
        }
        return (localMatches + remoteSuggestions).distinctBy { it.canonical }.take(20)
    }

    suspend fun localizeTags(canonicals: List<String>): Map<String, String> {
        if (canonicals.isEmpty()) return emptyMap()
        return withContext(Dispatchers.IO) {
            tagDictionaryDao.findByCanonicals(canonicals.distinct())
                .filter { it.koName.isNotBlank() }
                .associate { it.canonical to it.koName }
        }
    }

    fun observeTagDictionaryCount(): Flow<Int> = tagDictionaryDao.observeCount()

    suspend fun ensureTagDictionarySeeded() = withContext(Dispatchers.IO) {
        if (tagDictionaryDao.count() > 0) return@withContext
        val seedJson = context.assets.open("tag_dictionary_seed.json").bufferedReader().use { it.readText() }
        val entries = tagDictionaryParser.parseSeedJson(seedJson)
        if (entries.isNotEmpty()) {
            tagDictionaryDao.insertAll(entries)
        }
    }

    suspend fun syncTagDictionaryFromRemote(): Int = withContext(Dispatchers.IO) {
        val jsBody = api.fetchTagDictionaryJs().use { it.string() }
        val entries = tagDictionaryParser.parseLocalizedTagsJs(jsBody)
        if (entries.isNotEmpty()) {
            tagDictionaryDao.replaceAll(entries)
        }
        entries.size
    }

    private suspend fun loadOfflineGalleryDetail(galleryId: Long): GalleryDetail? = withContext(Dispatchers.IO) {
        val entity = offlineGalleryDao.getById(galleryId) ?: return@withContext null
        if (entity.status != DownloadStatus.COMPLETED.name) return@withContext null
        val pageEntities = offlineGalleryDao.getPages(galleryId)
        if (pageEntities.isEmpty()) return@withContext null

        val pages = pageEntities.mapNotNull { page ->
            val file = File(page.localFilePath)
            if (!file.exists()) return@mapNotNull null
            val uri = Uri.fromFile(file).toString()
            val media = PageMedia(
                id = "local_${page.pageIndex}",
                server = 0,
                extension = page.extension,
                sizeBytes = file.length(),
                width = page.width,
                height = page.height,
                orientation = page.orientation,
                url = uri,
                expiresAtEpochSeconds = null,
            )
            GalleryPage(
                index = page.pageIndex,
                id = "local_${page.pageIndex}",
                name = file.name,
                image = media,
                thumbnail = media,
            )
        }
        if (pages.isEmpty()) return@withContext null

        val tags = runCatching {
            json.decodeFromString<List<GalleryTagDto>>(entity.tagsJson).map { it.toDomain() }
        }.getOrDefault(emptyList())

        val coverUri = entity.coverPath.takeIf { it.isNotBlank() && File(it).exists() }
            ?.let { Uri.fromFile(File(it)).toString() }
            .orEmpty()

        val gallery = Gallery(
            id = entity.galleryId,
            token = "",
            title = entity.title,
            titleJapanese = entity.titleJapanese,
            category = GalleryCategory.fromId(entity.categoryId),
            originalThumbUrl = coverUri,
            thumbExtension = "webp",
            uploader = entity.uploader,
            postedAtMillis = entity.updatedAtMillis,
            updatedAtMillis = entity.updatedAtMillis,
            fileCount = pages.size,
            fileSizeBytes = pages.sumOf { it.image.sizeBytes },
            expungedState = ExpungedState.NONE,
            blocked = 0,
            ratingRaw = 0,
            torrentCount = 0,
            parentGid = null,
            currentGid = null,
            firstGid = null,
            archiveSource = ArchiveSource.EXHENTAI,
            views = 0L,
            tags = tags,
            torrents = emptyList(),
        )
        GalleryDetail(
            gallery = gallery,
            pages = pages,
            minExpiresAtEpochSeconds = null,
        )
    }

    private fun buildFtsPrefixQuery(raw: String): String {
        val tokens = raw.split(Regex("""[\s:_-]+"""))
            .map { it.replace(Regex("""[^0-9a-zA-Z가-힣\u4E00-\u9FFF]"""), "") }
            .filter { it.isNotBlank() }
        return tokens.joinToString(" ") { "$it*" }
    }
}
