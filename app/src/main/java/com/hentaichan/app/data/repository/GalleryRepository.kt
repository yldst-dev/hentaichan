package com.hentaichan.app.data.repository

import android.content.Context
import android.net.Uri
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.hentaichan.app.data.local.dao.OfflineGalleryDao
import com.hentaichan.app.data.local.dao.TagDictionaryDao
import com.hentaichan.app.data.local.entity.TagDictionaryEntity
import com.hentaichan.app.data.paging.GalleryPagingSource
import com.hentaichan.app.data.preferences.SettingsRepository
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
import com.hentaichan.app.domain.search.TagFallbackTranslator
import com.hentaichan.app.domain.search.TagFilterChip
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val settingsRepository: SettingsRepository,
    private val api: KhentaiApi,
    private val json: Json,
) {
    private val seedMutex = Mutex()

    @Volatile
    private var isSeedVerified = false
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
        ensureTagDictionarySeeded()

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
                koName = TagFallbackTranslator.cleanTagText(it.koName),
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

        val localizedLookup = localizeTags(remote)
        val existingLookup = withContext(Dispatchers.IO) {
            tagDictionaryDao.findByCanonicals(remote).associateBy { it.canonical }
        }
        val remoteSuggestions = remote.map { canonical ->
            val parts = canonical.split(":", limit = 2)
            val existing = existingLookup[canonical]
            TagSuggestion(
                canonical = canonical,
                namespace = parts.getOrElse(0) { "other" },
                enName = parts.getOrElse(1) { canonical },
                koName = localizedLookup[canonical].orEmpty(),
                zhName = existing?.zhName.orEmpty(),
            )
        }
        return (localMatches + remoteSuggestions).distinctBy { it.canonical }.take(20)
    }

    suspend fun localizeTags(canonicals: List<String>): Map<String, String> {
        val distinct = canonicals.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (distinct.isEmpty()) return emptyMap()
        ensureTagDictionarySeeded()

        return withContext(Dispatchers.IO) {
            val resolved = LinkedHashMap<String, String>(distinct.size)
            val exactMap = distinct.chunked(500)
                .flatMap { chunk -> tagDictionaryDao.findByCanonicals(chunk) }
                .filter { it.koName.isNotBlank() }
                .associate { it.canonical to TagFallbackTranslator.cleanTagText(it.koName) }

            val unresolved = mutableListOf<String>()
            for (canonical in distinct) {
                val exact = exactMap[canonical]
                if (!exact.isNullOrBlank()) {
                    resolved[canonical] = exact
                } else {
                    unresolved.add(canonical)
                }
            }

            if (unresolved.isNotEmpty()) {
                val enNameToCanonicals = HashMap<String, MutableList<String>>()
                for (canonical in unresolved) {
                    val colonIndex = canonical.indexOf(':')
                    val ns = if (colonIndex > 0) canonical.substring(0, colonIndex).lowercase() else ""
                    if (ns in PROPER_NOUN_NAMESPACES) continue
                    val enName = if (colonIndex > 0) canonical.substring(colonIndex + 1) else canonical
                    if (enName.isNotBlank()) {
                        enNameToCanonicals.getOrPut(enName) { mutableListOf() }.add(canonical)
                    }
                }
                if (enNameToCanonicals.isNotEmpty()) {
                    val byEnName = enNameToCanonicals.keys.toList().chunked(500)
                        .flatMap { chunk -> tagDictionaryDao.findByEnNames(chunk) }
                        .filter { it.koName.isNotBlank() }
                        .associateBy({ it.enName }, { TagFallbackTranslator.cleanTagText(it.koName) })
                    for ((enName, targets) in enNameToCanonicals) {
                        val ko = byEnName[enName] ?: continue
                        targets.forEach { canonical -> resolved.putIfAbsent(canonical, ko) }
                    }
                }
            }

            for (canonical in unresolved) {
                if (canonical in resolved) continue
                val fallback = TagFallbackTranslator.translateCanonical(canonical)
                if (!fallback.isNullOrBlank()) {
                    resolved[canonical] = fallback
                }
            }

            resolved
        }
    }

    fun observeTagDictionaryCount(): Flow<Int> = tagDictionaryDao.observeCount()

    suspend fun ensureTagDictionarySeeded() {
        if (isSeedVerified) return
        seedMutex.withLock {
            if (isSeedVerified) return
            withContext(Dispatchers.IO) {
                val storedVersion = settingsRepository.loadTagSeedVersion()
                val currentCount = tagDictionaryDao.count()
                if (storedVersion < CURRENT_TAG_SEED_VERSION || currentCount < MIN_SEED_ENTRY_COUNT) {
                    val seedJson = context.assets.open("tag_dictionary_seed.json")
                        .bufferedReader()
                        .use { it.readText() }
                    val seedEntries = tagDictionaryParser.parseSeedJson(seedJson)
                    if (seedEntries.isNotEmpty()) {
                        val existing = if (currentCount > 0) tagDictionaryDao.getAll() else emptyList()
                        val merged = mergeDictionaryEntries(base = existing, incoming = seedEntries)
                        tagDictionaryDao.replaceAll(merged)
                        settingsRepository.setTagSeedVersion(CURRENT_TAG_SEED_VERSION)
                    }
                }
                isSeedVerified = true
            }
        }
    }

    suspend fun syncTagDictionaryFromRemote(): Int = withContext(Dispatchers.IO) {
        ensureTagDictionarySeeded()
        val jsBody = api.fetchTagDictionaryJs().use { it.string() }
        val remoteEntries = tagDictionaryParser.parseLocalizedTagsJs(jsBody)
        if (remoteEntries.isNotEmpty()) {
            val existing = tagDictionaryDao.getAll()
            val merged = mergeDictionaryEntries(base = existing, incoming = remoteEntries)
            tagDictionaryDao.replaceAll(merged)
            merged.size
        } else {
            tagDictionaryDao.count()
        }
    }

    private fun mergeDictionaryEntries(
        base: List<TagDictionaryEntity>,
        incoming: List<TagDictionaryEntity>,
    ): List<TagDictionaryEntity> {
        val merged = LinkedHashMap<String, TagDictionaryEntity>(base.size + incoming.size)
        for (item in base) {
            merged[item.canonical] = item.copy(
                koName = TagFallbackTranslator.cleanTagText(item.koName),
                zhName = item.zhName.trim(),
            )
        }
        for (item in incoming) {
            val cleanedKo = TagFallbackTranslator.cleanTagText(item.koName)
            val cleanedZh = item.zhName.trim()
            val prev = merged[item.canonical]
            if (prev == null) {
                merged[item.canonical] = item.copy(
                    koName = cleanedKo,
                    zhName = cleanedZh,
                )
            } else {
                merged[item.canonical] = prev.copy(
                    koName = cleanedKo.ifBlank { prev.koName },
                    zhName = cleanedZh.ifBlank { prev.zhName },
                )
            }
        }
        return merged.values.toList()
    }

    private companion object {
        const val CURRENT_TAG_SEED_VERSION = 2
        const val MIN_SEED_ENTRY_COUNT = 500
        val PROPER_NOUN_NAMESPACES = setOf("artist", "group", "character", "cosplayer", "parody")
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
