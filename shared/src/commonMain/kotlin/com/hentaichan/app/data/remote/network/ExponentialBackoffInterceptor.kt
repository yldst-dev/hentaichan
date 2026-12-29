package com.hentaichan.app.data.remote.network

import okhttp3.Interceptor
import okhttp3.Response
import kotlin.math.min

class ExponentialBackoffInterceptor(
    private val maxRetries: Int = DEFAULT_MAX_RETRIES,
    private val initialDelayMillis: Long = DEFAULT_INITIAL_DELAY_MILLIS,
    private val maxDelayMillis: Long = DEFAULT_MAX_DELAY_MILLIS,
    private val retryStatusCodes: Set<Int> = DEFAULT_RETRY_CODES,
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) },
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var attempt = 0
        var response = chain.proceed(request)

        while (response.code in retryStatusCodes && attempt < maxRetries) {
            val retryAfterMillis = parseRetryAfterMillis(response.header("Retry-After"))
            val backoffMillis = retryAfterMillis
                ?: min(initialDelayMillis shl attempt, maxDelayMillis)
            response.close()
            sleeper(backoffMillis)
            attempt++
            response = chain.proceed(request)
        }

        return response
    }

    private fun parseRetryAfterMillis(headerValue: String?): Long? {
        val seconds = headerValue?.trim()?.toLongOrNull() ?: return null
        if (seconds <= 0L) return null
        return min(seconds * 1000L, maxDelayMillis)
    }

    companion object {
        const val DEFAULT_MAX_RETRIES = 3
        const val DEFAULT_INITIAL_DELAY_MILLIS = 500L
        const val DEFAULT_MAX_DELAY_MILLIS = 8000L
        val DEFAULT_RETRY_CODES = setOf(429, 503)
    }
}
