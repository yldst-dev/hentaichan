package com.hentaichan.app.data.remote.adapter

import com.hentaichan.app.data.remote.api.KhentaiApi
import com.hentaichan.app.data.remote.dto.ServerConfigDto
import com.hentaichan.app.domain.model.ServerConfig
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConfigLoader @Inject constructor(
    private val api: KhentaiApi,
    private val json: Json,
) {
    private val mutex = Mutex()

    @Volatile
    private var cachedConfig: ServerConfig? = null

    suspend fun getConfig(forceRefresh: Boolean = false): ServerConfig {
        if (!forceRefresh) {
            cachedConfig?.let { return it }
        }
        return mutex.withLock {
            if (!forceRefresh) {
                cachedConfig?.let { return@withLock it }
            }
            val loaded = runCatching {
                val html = api.fetchIndexHtml().use { it.string() }
                parseServerConfig(html)
            }.getOrDefault(cachedConfig ?: ServerConfig.DEFAULT)
            cachedConfig = loaded
            loaded
        }
    }

    fun parseServerConfig(html: String): ServerConfig {
        val rawJsObject = JsonObjectExtractor.extractAssignedObject(html, "serverConfig")
            ?: return ServerConfig.DEFAULT
        val normalizedJson = JsonObjectExtractor.normalizeJsObjectToJson(rawJsObject)
        val dto = runCatching {
            json.decodeFromString(ServerConfigDto.serializer(), normalizedJson)
        }.getOrNull() ?: return ServerConfig.DEFAULT

        val thumbUrl = dto.thumbServer?.url
            ?.trim()
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?.trimEnd('/')
            ?: ServerConfig.DEFAULT_THUMB_SERVER_URL
        val searchLimit = dto.searchLimit?.takeIf { it > 0 } ?: ServerConfig.DEFAULT_SEARCH_LIMIT
        val offsetLimit = dto.offsetLimit?.takeIf { it > 0 } ?: ServerConfig.DEFAULT_OFFSET_LIMIT
        val allCategories = dto.allCategories?.takeIf { it.isNotEmpty() } ?: ServerConfig.DEFAULT_CATEGORIES

        return ServerConfig(
            thumbServerUrl = thumbUrl,
            searchLimit = searchLimit,
            offsetLimit = offsetLimit,
            allCategories = allCategories,
        )
    }

    fun clearCache() {
        cachedConfig = null
    }
}
