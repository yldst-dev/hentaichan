package com.hentaichan.app.data.remote.network

import com.hentaichan.app.data.remote.adapter.SignedUrlCache
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response

class SignedUrlRefreshInterceptor(
    private val signedUrlCache: SignedUrlCache,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        var request = chain.request()
        val initialUrl = request.url.toString()

        if (signedUrlCache.isExpiringSoon(initialUrl)) {
            val refreshedUrl = runCatching {
                runBlocking { signedUrlCache.refreshUrlFor(initialUrl) }
            }.getOrNull()
            if (refreshedUrl != null && refreshedUrl != initialUrl) {
                request = request.newBuilder().url(refreshedUrl).build()
            }
        }

        val response = chain.proceed(request)
        if (response.code == HTTP_FORBIDDEN || response.code == HTTP_GONE) {
            val currentUrl = request.url.toString()
            val refreshedUrl = runCatching {
                runBlocking { signedUrlCache.refreshUrlFor(currentUrl) }
            }.getOrNull()
            if (refreshedUrl != null && refreshedUrl != currentUrl) {
                response.close()
                val retryRequest = request.newBuilder().url(refreshedUrl).build()
                return chain.proceed(retryRequest)
            }
        }

        return response
    }

    companion object {
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_GONE = 410
    }
}
