package com.hentaichan.app.data.remote.network

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InMemoryCookieJar @Inject constructor() : CookieJar {
    private val cookieStore = ConcurrentHashMap<String, ConcurrentHashMap<String, Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val hostCookies = cookieStore.computeIfAbsent(url.host) { ConcurrentHashMap() }
        val now = System.currentTimeMillis()
        for (cookie in cookies) {
            val key = "${cookie.name};${cookie.path}"
            if (cookie.expiresAt <= now) {
                hostCookies.remove(key)
            } else {
                hostCookies[key] = cookie
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val matched = mutableListOf<Cookie>()
        for ((_, cookies) in cookieStore) {
            val iterator = cookies.entries.iterator()
            while (iterator.hasNext()) {
                val cookie = iterator.next().value
                if (cookie.expiresAt <= now) {
                    iterator.remove()
                } else if (cookie.matches(url)) {
                    matched.add(cookie)
                }
            }
        }
        return matched
    }

    fun getCookieValue(host: String, name: String): String? {
        val now = System.currentTimeMillis()
        return cookieStore[host]
            ?.values
            ?.firstOrNull { it.name == name && it.expiresAt > now }
            ?.value
    }

    fun clear() {
        cookieStore.clear()
    }
}
