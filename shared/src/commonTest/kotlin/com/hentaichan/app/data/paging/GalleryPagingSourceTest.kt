package com.hentaichan.app.data.paging

import androidx.paging.PagingSource
import com.hentaichan.app.data.remote.adapter.CatalogClient
import com.hentaichan.app.data.remote.adapter.ConfigLoader
import com.hentaichan.app.data.remote.adapter.ReaderParser
import com.hentaichan.app.data.remote.api.KhentaiApi
import com.hentaichan.app.domain.model.SearchParams
import com.hentaichan.app.domain.model.SearchSort
import com.hentaichan.app.domain.search.HybridSearchPlan
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class GalleryPagingSourceTest {

    private lateinit var server: MockWebServer
    private lateinit var catalogClient: CatalogClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(KhentaiApi::class.java)
        catalogClient = CatalogClient(api, ConfigLoader(api, json), ReaderParser(json))
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun preservesNextCursorFromRawLastItemEvenWhenAllItemsFilteredClientSide() = runTest {
        server.enqueue(MockResponse().setBody(indexHtmlWithLimit(3)))
        server.enqueue(
            MockResponse().setBody(
                """
                [
                  {"id": 500, "title": "A", "blocked": 1, "archived": 1, "views": 100},
                  {"id": 499, "title": "B", "blocked": 0, "archived": 0, "views": 90},
                  {"id": 498, "title": "C", "blocked": 0, "archived": 1, "views": 80, "uploader": "muted_user"}
                ]
                """.trimIndent(),
            ),
        )

        val plan = HybridSearchPlan(
            serverSearchQuery = "",
            clientExcludedTags = setOf("other:ai_generated"),
            clientExcludedUploaders = setOf("muted_user"),
            overflowedExcludeTags = emptyList(),
        )
        val source = GalleryPagingSource(
            catalogClient = catalogClient,
            baseParams = SearchParams(sort = SearchSort.ID_DESC),
            hybridPlan = plan,
        )

        val result = source.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 3, placeholdersEnabled = false),
        )

        assertTrue(result is PagingSource.LoadResult.Page)
        val page = result as PagingSource.LoadResult.Page
        assertTrue(page.data.isEmpty())
        assertEquals(498L, page.nextKey?.nextId)
        assertEquals(false, page.nextKey?.isInitial)
    }

    @Test
    fun popularSortComputesViewsAndIdCursorAndRandomStopsPaging() = runTest {
        server.enqueue(MockResponse().setBody(indexHtmlWithLimit(2)))
        server.enqueue(
            MockResponse().setBody(
                """
                [
                  {"id": 900, "title": "Top 1", "archived": 1, "views": 5000},
                  {"id": 850, "title": "Top 2", "archived": 0, "views": 4200}
                ]
                """.trimIndent(),
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """
                [
                  {"id": 700, "title": "Rand 1", "archived": 1, "views": 10},
                  {"id": 600, "title": "Rand 2", "archived": 1, "views": 20}
                ]
                """.trimIndent(),
            ),
        )

        val plan = HybridSearchPlan("", emptySet(), emptySet(), emptyList())

        val popularSource = GalleryPagingSource(
            catalogClient = catalogClient,
            baseParams = SearchParams(sort = SearchSort.POPULAR),
            hybridPlan = plan,
        )
        val popularResult = popularSource.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 2, placeholdersEnabled = false),
        ) as PagingSource.LoadResult.Page
        assertEquals(listOf(900L), popularResult.data.map { it.id })
        assertEquals(4200L, popularResult.nextKey?.nextViews)
        assertEquals(850L, popularResult.nextKey?.nextViewsId)

        val randomSource = GalleryPagingSource(
            catalogClient = catalogClient,
            baseParams = SearchParams(sort = SearchSort.RANDOM),
            hybridPlan = plan,
        )
        val randomResult = randomSource.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 2, placeholdersEnabled = false),
        ) as PagingSource.LoadResult.Page
        assertNull(randomResult.nextKey)
    }

    private fun indexHtmlWithLimit(limit: Int): String = """
        <script>
        const serverConfig = {
            searchLimit: $limit,
            offsetLimit: 5000,
            allCategories: [1,2,3,4,5,6,7,8,9,10,11],
            thumbServer: {"url":"https:\/\/khentai-t.siam-cdn.net"}
        };
        </script>
    """.trimIndent()
}
