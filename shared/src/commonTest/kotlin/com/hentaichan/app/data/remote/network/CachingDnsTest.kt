package com.hentaichan.app.data.remote.network

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class CachingDnsTest {

    @Test
    fun cachesWithinTtlExpiresAfterTtlAndSeparatesByProvider() {
        val now = AtomicLong(1_000L)
        val provider = AtomicReference("CLOUDFLARE")
        val calls = AtomicInteger(0)
        val dns = CachingDns(
            keyProvider = { provider.get() },
            delegateLookup = { _, _ ->
                calls.incrementAndGet()
                listOf(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
            },
            ttlMillis = 5_000L,
            clockMillis = { now.get() },
        )

        dns.lookup("khentai-t.siam-cdn.net")
        dns.lookup("khentai-t.siam-cdn.net")
        assertEquals(1, calls.get())

        now.addAndGet(6_000L)
        dns.lookup("khentai-t.siam-cdn.net")
        assertEquals(2, calls.get())

        provider.set("GOOGLE")
        dns.lookup("khentai-t.siam-cdn.net")
        assertEquals(3, calls.get())
    }

    @Test
    fun coalescesConcurrentLookupsIntoSingleUpstreamCall() {
        val calls = AtomicInteger(0)
        val gate = CountDownLatch(1)
        val dns = CachingDns(
            keyProvider = { "CLOUDFLARE" },
            delegateLookup = { _, _ ->
                calls.incrementAndGet()
                gate.await()
                listOf(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
            },
        )

        val pool = Executors.newFixedThreadPool(4)
        try {
            val futures = (1..4).map {
                pool.submit<List<InetAddress>> { dns.lookup("cdn.example.com") }
            }
            Thread.sleep(50L)
            gate.countDown()
            futures.forEach { assertEquals(1, it.get().size) }
            assertEquals(1, calls.get())
        } finally {
            pool.shutdownNow()
        }
    }
}
