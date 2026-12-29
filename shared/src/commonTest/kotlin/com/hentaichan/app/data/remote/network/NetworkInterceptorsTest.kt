package com.hentaichan.app.data.remote.network

import com.hentaichan.app.data.remote.adapter.SignedUrlCache
import com.hentaichan.app.domain.model.ArchiveSource
import com.hentaichan.app.domain.model.ExpungedState
import com.hentaichan.app.domain.model.Gallery
import com.hentaichan.app.domain.model.GalleryCategory
import com.hentaichan.app.domain.model.GalleryDetail
import com.hentaichan.app.domain.model.GalleryPage
import com.hentaichan.app.domain.model.PageMedia
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

class NetworkInterceptorsTest {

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
    fun rateLimitDebounceEnforcesMinimum500msSpacing() {
        val now = AtomicLong(10_000L)
        val slept = mutableListOf<Long>()
        val interceptor = RateLimitDebounceInterceptor(
            minIntervalMillis = 500L,
            clockMillis = { now.get() },
            sleeper = { ms ->
                slept.add(ms)
                now.addAndGet(ms)
            },
        )
        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        server.enqueue(MockResponse().setBody("1"))
        server.enqueue(MockResponse().setBody("2"))
        server.enqueue(MockResponse().setBody("3"))

        client.newCall(Request.Builder().url(server.url("/a")).build()).execute().close()
        now.addAndGet(100L)
        client.newCall(Request.Builder().url(server.url("/b")).build()).execute().close()
        now.addAndGet(600L)
        client.newCall(Request.Builder().url(server.url("/c")).build()).execute().close()

        assertEquals(listOf(400L), slept)
    }

    @Test
    fun exponentialBackoffRetriesOn429And503AndRespectsRetryAfter() {
        val delays = mutableListOf<Long>()
        val interceptor = ExponentialBackoffInterceptor(
            maxRetries = 3,
            initialDelayMillis = 500L,
            maxDelayMillis = 8000L,
            sleeper = { delays.add(it) },
        )
        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        server.enqueue(MockResponse().setResponseCode(429))
        server.enqueue(MockResponse().setResponseCode(503).addHeader("Retry-After", "2"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

        val response = client.newCall(Request.Builder().url(server.url("/test")).build()).execute()
        assertEquals(200, response.code)
        assertEquals("ok", response.body?.string())
        assertEquals(listOf(500L, 2000L), delays)
    }

    @Test
    fun signedUrlRefreshInterceptorFallsBackGracefullyWhenRefreshThrows() {
        val pageUrl = server.url("/storage/page1.webp?expires=10100").toString()
        val cache = SignedUrlCache(
            detailFetcher = { throw IOException("refresh failed") },
            clockEpochSeconds = { 10_000L },
        )
        val media = PageMedia(
            id = "p1",
            server = 1,
            extension = "webp",
            sizeBytes = 100L,
            width = 100,
            height = 100,
            orientation = null,
            url = pageUrl,
            expiresAtEpochSeconds = 10_100L,
        )
        cache.put(
            GalleryDetail(
                gallery = Gallery(
                    id = 42L,
                    token = "t",
                    title = "test",
                    titleJapanese = "",
                    category = GalleryCategory.DOUJINSHI,
                    originalThumbUrl = "",
                    thumbExtension = "webp",
                    uploader = null,
                    postedAtMillis = 0L,
                    updatedAtMillis = 0L,
                    fileCount = 1,
                    fileSizeBytes = 100L,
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
                ),
                pages = listOf(GalleryPage(0, "p1", "1.webp", media, media)),
                minExpiresAtEpochSeconds = 10_100L,
            ),
        )

        val client = OkHttpClient.Builder()
            .addInterceptor(SignedUrlRefreshInterceptor(cache))
            .build()

        server.enqueue(MockResponse().setResponseCode(200).setBody("still-valid"))
        client.newCall(Request.Builder().url(pageUrl).build()).execute().use { res ->
            assertEquals(200, res.code)
            assertEquals("still-valid", res.body?.string())
        }

        server.enqueue(MockResponse().setResponseCode(403).setBody("forbidden"))
        client.newCall(Request.Builder().url(pageUrl).build()).execute().use { res ->
            assertEquals(403, res.code)
            assertEquals("forbidden", res.body?.string())
        }
    }
}
