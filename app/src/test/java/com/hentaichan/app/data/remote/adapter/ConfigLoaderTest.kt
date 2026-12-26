package com.hentaichan.app.data.remote.adapter

import com.hentaichan.app.data.remote.api.KhentaiApi
import com.hentaichan.app.domain.model.ServerConfig
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class ConfigLoaderTest {

    private lateinit var server: MockWebServer
    private lateinit var configLoader: ConfigLoader
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(KhentaiApi::class.java)
        configLoader = ConfigLoader(api, json)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun parseServerConfigExtractsUnquotedJsObjectFromFixture() {
        val html = readFixture("fixtures/index_sample.html")
        val config = configLoader.parseServerConfig(html)

        assertEquals("https://khentai-t.siam-cdn.net", config.thumbServerUrl)
        assertEquals(50, config.searchLimit)
        assertEquals(5000, config.offsetLimit)
        assertEquals((1..11).toList(), config.allCategories)
    }

    @Test
    fun parseServerConfigFallsBackToDefaultWhenMissing() {
        val config = configLoader.parseServerConfig("<html><body>no config</body></html>")
        assertEquals(ServerConfig.DEFAULT, config)
    }

    @Test
    fun getConfigCachesResultAndSupportsForceRefresh() = runTest {
        val customHtml = """
            <script>
            const serverConfig = {
                searchLimit: 40,
                offsetLimit: 3000,
                allCategories: [1,2,3],
                thumbServer: {"url":"https:\/\/mirror-thumb.example.net\/"}
            };
            </script>
        """.trimIndent()
        server.enqueue(MockResponse().setBody(customHtml))
        server.enqueue(MockResponse().setBody(readFixture("fixtures/index_sample.html")))

        val first = configLoader.getConfig()
        val cached = configLoader.getConfig()
        val refreshed = configLoader.getConfig(forceRefresh = true)

        assertEquals(2, server.requestCount)
        assertEquals("https://mirror-thumb.example.net", first.thumbServerUrl)
        assertEquals(40, first.searchLimit)
        assertEquals(first, cached)
        assertEquals("https://khentai-t.siam-cdn.net", refreshed.thumbServerUrl)
        assertEquals(50, refreshed.searchLimit)
    }

    @Test
    fun getConfigFallsBackToDefaultOnServerError() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        val config = configLoader.getConfig()
        assertEquals(ServerConfig.DEFAULT, config)
    }

    private fun readFixture(path: String): String {
        return requireNotNull(javaClass.classLoader?.getResource(path)).readText()
    }
}
