package com.hentaichan.app.domain.model

data class ServerConfig(
    val thumbServerUrl: String = DEFAULT_THUMB_SERVER_URL,
    val searchLimit: Int = DEFAULT_SEARCH_LIMIT,
    val offsetLimit: Int = DEFAULT_OFFSET_LIMIT,
    val allCategories: List<Int> = DEFAULT_CATEGORIES,
) {
    companion object {
        const val BASE_URL = "https://k-hentai.org"
        const val DEFAULT_THUMB_SERVER_URL = "https://khentai-t.siam-cdn.net"
        const val DEFAULT_SEARCH_LIMIT = 50
        const val DEFAULT_OFFSET_LIMIT = 5000
        val DEFAULT_CATEGORIES = (1..11).toList()
        val DEFAULT = ServerConfig()
    }
}
