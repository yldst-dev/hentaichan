package com.hentaichan.app.data.remote.network

import okhttp3.Interceptor
import okhttp3.Response

class RateLimitDebounceInterceptor(
    private val minIntervalMillis: Long = DEFAULT_MIN_INTERVAL_MILLIS,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) },
) : Interceptor {

    private val lock = Any()
    private var lastRequestTimeMillis: Long = 0L

    override fun intercept(chain: Interceptor.Chain): Response {
        val waitMillis = synchronized(lock) {
            val now = clockMillis()
            val elapsed = now - lastRequestTimeMillis
            val delay = if (lastRequestTimeMillis == 0L || elapsed >= minIntervalMillis) {
                0L
            } else {
                minIntervalMillis - elapsed
            }
            lastRequestTimeMillis = now + delay
            delay
        }
        if (waitMillis > 0L) {
            sleeper(waitMillis)
        }
        return chain.proceed(chain.request())
    }

    companion object {
        const val DEFAULT_MIN_INTERVAL_MILLIS = 500L
    }
}
