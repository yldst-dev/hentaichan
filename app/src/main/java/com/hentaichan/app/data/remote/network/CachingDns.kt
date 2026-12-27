package com.hentaichan.app.data.remote.network

import okhttp3.Dns
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException

class CachingDns(
    private val keyProvider: () -> String,
    private val delegateLookup: (providerKey: String, hostname: String) -> List<InetAddress>,
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) : Dns {

    private data class CacheKey(val providerKey: String, val hostname: String)
    private data class CacheEntry(val addresses: List<InetAddress>, val expiresAtMillis: Long)

    private val cache = ConcurrentHashMap<CacheKey, CacheEntry>()
    private val inFlight = ConcurrentHashMap<CacheKey, CompletableFuture<List<InetAddress>>>()

    override fun lookup(hostname: String): List<InetAddress> {
        val normalizedHost = hostname.trim().lowercase()
        val key = CacheKey(keyProvider(), normalizedHost)
        val now = clockMillis()
        cache[key]?.let { entry ->
            if (entry.expiresAtMillis > now && entry.addresses.isNotEmpty()) {
                return entry.addresses
            }
        }

        val created = CompletableFuture<List<InetAddress>>()
        val existing = inFlight.putIfAbsent(key, created)
        if (existing != null) {
            return awaitFuture(existing, hostname)
        }

        return try {
            val resolved = delegateLookup(key.providerKey, hostname)
            if (resolved.isNotEmpty()) {
                cache[key] = CacheEntry(
                    addresses = resolved,
                    expiresAtMillis = clockMillis() + ttlMillis,
                )
            }
            created.complete(resolved)
            resolved
        } catch (t: Throwable) {
            created.completeExceptionally(t)
            if (t is UnknownHostException) throw t
            throw UnknownHostException("DNS lookup failed for $hostname").apply { initCause(t) }
        } finally {
            inFlight.remove(key, created)
        }
    }

    fun clear() {
        cache.clear()
    }

    private fun awaitFuture(
        future: CompletableFuture<List<InetAddress>>,
        hostname: String,
    ): List<InetAddress> {
        return try {
            future.get()
        } catch (e: ExecutionException) {
            val cause = e.cause
            if (cause is UnknownHostException) throw cause
            throw UnknownHostException("DNS lookup failed for $hostname").apply { initCause(cause ?: e) }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw UnknownHostException("DNS lookup interrupted for $hostname").apply { initCause(e) }
        }
    }

    companion object {
        const val DEFAULT_TTL_MILLIS = 10L * 60L * 1000L
    }
}
