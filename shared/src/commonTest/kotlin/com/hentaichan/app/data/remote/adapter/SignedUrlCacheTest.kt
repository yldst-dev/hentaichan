package com.hentaichan.app.data.remote.adapter

import com.hentaichan.app.data.remote.network.SignedUrlRefreshInterceptor
import com.hentaichan.app.domain.model.ArchiveSource
import com.hentaichan.app.domain.model.ExpungedState
import com.hentaichan.app.domain.model.Gallery
import com.hentaichan.app.domain.model.GalleryCategory
import com.hentaichan.app.domain.model.GalleryDetail
import com.hentaichan.app.domain.model.GalleryPage
import com.hentaichan.app.domain.model.PageMedia
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class SignedUrlCacheTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun singleFlightDeduplicatesConcurrentRefreshes() = runTest {
        val fetchCount = AtomicInteger(0)
        val now = AtomicLong(1_000_000L)
        val cache = SignedUrlCache(
            detailFetcher = { galleryId ->
                fetchCount.incrementAndGet()
                delay(50)
                sampleDetail(galleryId, expiresAt = now.get() + 3600L, token = "fresh")
            },
            clockEpochSeconds = { now.get() },
        )

        val results = (1..5).map {
            async { cache.getOrFetch(4431894L) }
        }.awaitAll()

        assertEquals(1, fetchCount.get())
        assertTrue(results.all { it.pages.first().image.url.contains("md5=fresh") })
    }

    @Test
    fun getCachedExpiresWithinFiveMinuteSafetyMargin() = runTest {
        val now = AtomicLong(1_000_000L)
        val cache = SignedUrlCache(
            detailFetcher = { galleryId ->
                sampleDetail(galleryId, expiresAt = now.get() + 3600L, token = "v2")
            },
            clockEpochSeconds = { now.get() },
        )

        val initial = sampleDetail(4431894L, expiresAt = 1_000_299L, token = "v1")
        cache.put(initial)

        assertTrue(cache.isExpiringSoon(initial.pages.first().image.url))
        assertNull(cache.getCached(4431894L))

        val refreshed = cache.getOrFetch(4431894L)
        assertTrue(refreshed.pages.first().image.url.contains("md5=v2"))
        assertFalse(cache.isExpiringSoon(refreshed.pages.first().image.url))
    }

    @Test
    fun interceptorRefreshesAndRetriesOn403And410() = runTest {
        val fetchCount = AtomicInteger(0)
        val now = AtomicLong(1_000_000L)
        val baseUrl = server.url("/").toString().trimEnd('/')
        val expiredUrl = "$baseUrl/storage/a7/7c/hash.webp?md5=old&expires=1003600"
        val refreshedUrl = "$baseUrl/storage/a7/7c/hash.webp?md5=new&expires=1007200"

        val cache = SignedUrlCache(
            detailFetcher = { galleryId ->
                fetchCount.incrementAndGet()
                sampleDetail(galleryId, expiresAt = 1_007_200L, token = "new", customUrl = refreshedUrl)
            },
            clockEpochSeconds = { now.get() },
        )
        cache.put(sampleDetail(4431894L, expiresAt = 1_003_600L, token = "old", customUrl = expiredUrl))

        val httpClient = OkHttpClient.Builder()
            .addInterceptor(SignedUrlRefreshInterceptor(cache))
            .build()

        server.enqueue(MockResponse().setResponseCode(403))
        server.enqueue(MockResponse().setResponseCode(200).setBody("image-bytes"))

        val response = httpClient.newCall(Request.Builder().url(expiredUrl).build()).execute()
        assertEquals(200, response.code)
        assertEquals("image-bytes", response.body?.string())
        assertEquals(1, fetchCount.get())

        val firstReq = server.takeRequest()
        val secondReq = server.takeRequest()
        assertEquals("old", firstReq.requestUrl?.queryParameter("md5"))
        assertEquals("new", secondReq.requestUrl?.queryParameter("md5"))
    }

    @Test
    fun lruEvictionBoundsGalleryAndUrlIndexSize() {
        val now = AtomicLong(1_000_000L)
        val cache = SignedUrlCache(
            detailFetcher = { sampleDetail(it, now.get() + 3600L, "t") },
            clockEpochSeconds = { now.get() },
            maxEntries = 3,
        )
        for (gid in 1L..4L) {
            cache.put(
                sampleDetail(
                    galleryId = gid,
                    expiresAt = now.get() + 3600L,
                    token = "t$gid",
                    customUrl = "https://cdn.example.invalid/storage/$gid/page.webp?md5=t$gid&expires=1003600",
                ),
            )
        }
        assertEquals(3, cache.cachedGalleryCount())
        assertNull(cache.getCached(1L))
        assertTrue(cache.getCached(4L) != null)
        assertTrue(cache.indexedUrlCount() <= 6)
    }

    private fun sampleDetail(
        galleryId: Long,
        expiresAt: Long,
        token: String,
        customUrl: String? = null,
    ): GalleryDetail {
        val imageUrl = customUrl
            ?: "https://khentai-6-9.siam-cdn.net/storage/a7/7c/hash.webp?md5=$token&expires=$expiresAt"
        val thumbUrl = "https://khentai-6-9.siam-cdn.net/storage/d1/ba/thumb.jpg?md5=$token&expires=$expiresAt"
        val media = PageMedia(
            id = "hash",
            server = 6,
            extension = "webp",
            sizeBytes = 1024L,
            width = 800,
            height = 1200,
            orientation = null,
            url = imageUrl,
            expiresAtEpochSeconds = expiresAt,
        )
        val thumb = media.copy(id = "thumb", extension = "jpg", url = thumbUrl)
        val gallery = Gallery(
            id = galleryId,
            token = "tok",
            title = "Sample",
            titleJapanese = "",
            category = GalleryCategory.NON_H,
            originalThumbUrl = "",
            thumbExtension = "webp",
            uploader = null,
            postedAtMillis = 0L,
            updatedAtMillis = 0L,
            fileCount = 1,
            fileSizeBytes = 1024L,
            expungedState = ExpungedState.NONE,
            blocked = 0,
            ratingRaw = 0,
            torrentCount = 0,
            parentGid = null,
            currentGid = null,
            firstGid = null,
            archiveSource = ArchiveSource.EXHENTAI,
            views = 0L,
            tags = emptyList(),
            torrents = emptyList(),
        )
        return GalleryDetail(
            gallery = gallery,
            pages = listOf(GalleryPage(0, "p1", "001.webp", media, thumb)),
            minExpiresAtEpochSeconds = expiresAt,
        )
    }
}
