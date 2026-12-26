package com.hentaichan.app.data.remote.adapter

import com.hentaichan.app.data.remote.api.KhentaiApi
import com.hentaichan.app.data.remote.network.InMemoryCookieJar
import com.hentaichan.app.domain.model.ArchiveSource
import com.hentaichan.app.domain.model.ExpungedState
import com.hentaichan.app.domain.model.GalleryCategory
import com.hentaichan.app.domain.model.SearchParams
import com.hentaichan.app.domain.model.SearchSort
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class CatalogClientTest {

    private lateinit var server: MockWebServer
    private lateinit var cookieJar: InMemoryCookieJar
    private lateinit var client: CatalogClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        cookieJar = InMemoryCookieJar()
        val okHttp = OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .build()
        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(okHttp)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(KhentaiApi::class.java)
        val configLoader = ConfigLoader(api, json)
        val readerParser = ReaderParser(json)
        client = CatalogClient(api, configLoader, readerParser)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun searchMapsSchemaNormalizesTimestampsAndCapturesCsrfCookie() = runTest {
        server.enqueue(MockResponse().setBody(readFixture("fixtures/index_sample.html")))
        server.enqueue(
            MockResponse()
                .addHeader("Set-Cookie", "kh_csrf_token=deadbeef1234; path=/")
                .setBody(readFixture("fixtures/search_sample.json")),
        )

        val galleries = client.search(
            SearchParams(
                categories = setOf(GalleryCategory.NON_H, GalleryCategory.MANGA),
                search = "language:korean",
                sort = SearchSort.POPULAR,
                nextViews = 1500L,
                nextViewsId = 4432000L,
                minRating = 350,
            ),
        )

        val indexRequest = server.takeRequest()
        assertEquals("/", indexRequest.path)
        val searchRequest = server.takeRequest()
        val url = requireNotNull(searchRequest.requestUrl)
        assertEquals("/ajax/search", url.encodedPath)
        assertEquals("2,7", url.queryParameter("categories"))
        assertEquals("language:korean", url.queryParameter("search"))
        assertEquals("popular", url.queryParameter("sort"))
        assertEquals("1500", url.queryParameter("next-views"))
        assertEquals("4432000", url.queryParameter("next-views-id"))
        assertEquals("350", url.queryParameter("min-rating"))

        assertEquals("deadbeef1234", cookieJar.getCookieValue(server.hostName, "kh_csrf_token"))

        assertEquals(3, galleries.size)
        val first = galleries[0]
        assertEquals(1798239884000L, first.postedAtMillis)
        assertEquals(1798240086401L, first.updatedAtMillis)
        assertEquals(4.85, first.ratingScore, 0.001)
        assertTrue(first.isReadable)
        assertFalse(first.isBlocked)
        assertEquals(
            "https://khentai-t.siam-cdn.net/4/431/894.webp",
            first.coverThumbnailUrl("https://khentai-t.siam-cdn.net"),
        )

        val second = galleries[1]
        assertFalse(second.isReadable)
        assertEquals(ExpungedState.EXPUNGED, second.expungedState)
        assertEquals(4432000L, second.currentGid)
        assertTrue(second.hasNewerVersion)
        assertEquals(42L, second.favoriteIndex)

        val third = galleries[2]
        assertTrue(third.isBlocked)
        assertEquals(ArchiveSource.HITOMI, third.archiveSource)
        assertEquals(ExpungedState.DELETED, third.expungedState)
    }

    @Test
    fun searchOmitsCategoriesWhenAllSelectedAndEnforces255CharCap() = runTest {
        server.enqueue(MockResponse().setBody(readFixture("fixtures/index_sample.html")))
        server.enqueue(MockResponse().setBody("[]"))

        val oversizedSearch = "a".repeat(300)
        client.search(SearchParams(search = oversizedSearch))

        server.takeRequest()
        val searchRequest = server.takeRequest()
        val url = requireNotNull(searchRequest.requestUrl)
        assertNull(url.queryParameter("categories"))
        assertEquals(255, url.queryParameter("search")?.length)
    }

    @Test
    fun searchCountTagsAndDetailWorkEndToEnd() = runTest {
        server.enqueue(MockResponse().setBody(readFixture("fixtures/index_sample.html")))
        server.enqueue(MockResponse().setBody("193700"))
        server.enqueue(MockResponse().setBody("""["language:korean","language:japanese"]"""))
        server.enqueue(MockResponse().setBody(readFixture("fixtures/reader_sample.html")))

        val count = client.searchCount(SearchParams(categories = setOf(GalleryCategory.NON_H)))
        val tags = client.searchTags("language:")
        val detail = client.fetchGalleryDetail(4431894L)

        assertEquals(193700L, count)
        assertEquals(listOf("language:korean", "language:japanese"), tags)
        assertEquals(2, detail.pages.size)
        assertEquals(4431894L, detail.gallery.id)
    }

    private fun readFixture(path: String): String {
        return requireNotNull(javaClass.classLoader?.getResource(path)).readText()
    }
}
