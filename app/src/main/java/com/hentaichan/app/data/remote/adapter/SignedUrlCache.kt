package com.hentaichan.app.data.remote.adapter

import com.hentaichan.app.data.remote.dto.extractExpiresParam
import com.hentaichan.app.domain.model.GalleryDetail
import kotlinx.coroutines.CompletableDeferred
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SignedUrlCache internal constructor(
    private val detailFetcher: suspend (Long) -> GalleryDetail,
    private val clockEpochSeconds: () -> Long,
    private val maxEntries: Int = MAX_CACHED_GALLERIES,
) {
    @Inject
    constructor(catalogClient: CatalogClient) : this(
        detailFetcher = { galleryId -> catalogClient.fetchGalleryDetail(galleryId) },
        clockEpochSeconds = { System.currentTimeMillis() / 1000L },
        maxEntries = MAX_CACHED_GALLERIES,
    )

    private data class UrlOwner(
        val galleryId: Long,
        val pageIndex: Int,
        val isThumbnail: Boolean,
    )

    private val lock = Any()
    private val galleryCache = object : LinkedHashMap<Long, GalleryDetail>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, GalleryDetail>?): Boolean {
            if (size <= maxEntries || eldest == null) return false
            evictUrlIndexFor(eldest.key, eldest.value)
            return true
        }
    }
    private val urlIndex = ConcurrentHashMap<String, UrlOwner>()
    private val inFlightRefreshes = ConcurrentHashMap<Long, CompletableDeferred<GalleryDetail>>()

    fun getCached(galleryId: Long): GalleryDetail? {
        val detail = synchronized(lock) { galleryCache[galleryId] } ?: return null
        if (isExpiredOrExpiringSoon(detail.minExpiresAtEpochSeconds)) return null
        return detail
    }

    fun put(detail: GalleryDetail) {
        val galleryId = detail.gallery.id
        synchronized(lock) {
            galleryCache[galleryId]?.let { previous ->
                evictUrlIndexFor(galleryId, previous)
            }
            galleryCache[galleryId] = detail
            for (page in detail.pages) {
                urlIndex[normalizeUrlKey(page.image.url)] = UrlOwner(
                    galleryId = galleryId,
                    pageIndex = page.index,
                    isThumbnail = false,
                )
                urlIndex[normalizeUrlKey(page.thumbnail.url)] = UrlOwner(
                    galleryId = galleryId,
                    pageIndex = page.index,
                    isThumbnail = true,
                )
            }
        }
    }

    suspend fun getOrFetch(galleryId: Long): GalleryDetail {
        getCached(galleryId)?.let { return it }
        return refreshGallery(galleryId)
    }

    suspend fun refreshGallery(galleryId: Long): GalleryDetail {
        val candidate = CompletableDeferred<GalleryDetail>()
        val existing = inFlightRefreshes.putIfAbsent(galleryId, candidate)
        if (existing != null) {
            return existing.await()
        }
        return try {
            val fresh = detailFetcher(galleryId)
            put(fresh)
            candidate.complete(fresh)
            fresh
        } catch (t: Throwable) {
            candidate.completeExceptionally(t)
            throw t
        } finally {
            inFlightRefreshes.remove(galleryId, candidate)
        }
    }

    fun isExpiringSoon(url: String): Boolean {
        val expires = extractExpiresParam(url) ?: return false
        return isExpiredOrExpiringSoon(expires)
    }

    suspend fun refreshUrlFor(url: String): String? {
        val owner = urlIndex[normalizeUrlKey(url)] ?: return null
        val freshDetail = refreshGallery(owner.galleryId)
        val page = freshDetail.pages.getOrNull(owner.pageIndex) ?: return null
        return if (owner.isThumbnail) page.thumbnail.url else page.image.url
    }

    fun invalidate(galleryId: Long) {
        synchronized(lock) {
            val removed = galleryCache.remove(galleryId)
            if (removed != null) {
                evictUrlIndexFor(galleryId, removed)
            } else {
                urlIndex.entries.removeIf { it.value.galleryId == galleryId }
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            galleryCache.clear()
            urlIndex.clear()
        }
    }

    internal fun cachedGalleryCount(): Int = synchronized(lock) { galleryCache.size }

    internal fun indexedUrlCount(): Int = urlIndex.size

    private fun evictUrlIndexFor(galleryId: Long, detail: GalleryDetail) {
        for (page in detail.pages) {
            val imgKey = normalizeUrlKey(page.image.url)
            if (urlIndex[imgKey]?.galleryId == galleryId) urlIndex.remove(imgKey)
            val thumbKey = normalizeUrlKey(page.thumbnail.url)
            if (urlIndex[thumbKey]?.galleryId == galleryId) urlIndex.remove(thumbKey)
        }
    }

    private fun isExpiredOrExpiringSoon(expiresAtEpochSeconds: Long?): Boolean {
        val expires = expiresAtEpochSeconds ?: return false
        return (expires - clockEpochSeconds()) < EXPIRY_SAFETY_MARGIN_SECONDS
    }

    private fun normalizeUrlKey(url: String): String {
        val parsed = url.toHttpUrlOrNull() ?: return url.substringBefore('?')
        val path = parsed.encodedPath
        return if (path.startsWith("/storage/")) path else "${parsed.host}$path"
    }

    companion object {
        const val EXPIRY_SAFETY_MARGIN_SECONDS = 300L
        const val MAX_CACHED_GALLERIES = 128
    }
}
