package com.hentaichan.app.data.remote.network

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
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
}
