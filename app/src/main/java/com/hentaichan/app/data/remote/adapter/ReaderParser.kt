package com.hentaichan.app.data.remote.adapter

import com.hentaichan.app.data.remote.dto.GalleryDetailDto
import com.hentaichan.app.data.remote.dto.toDomain
import com.hentaichan.app.domain.model.GalleryDetail
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

class ReaderParseException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

@Singleton
class ReaderParser @Inject constructor(
    private val json: Json,
) {
    fun parseGalleryDetail(html: String): GalleryDetail {
        val rawJson = JsonObjectExtractor.extractAssignedObject(html, "gallery")
            ?: throw ReaderParseException("Could not locate balanced gallery JSON object in reader HTML")

        val dto = try {
            json.decodeFromString(GalleryDetailDto.serializer(), rawJson)
        } catch (e: Exception) {
            throw ReaderParseException("Failed to deserialize gallery JSON object", e)
        }
        return dto.toDomain()
    }
}
