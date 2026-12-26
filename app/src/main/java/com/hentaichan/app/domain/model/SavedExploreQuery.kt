package com.hentaichan.app.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class LanguageTagPreset(
    val canonical: String,
    val label: String,
    val isModifier: Boolean = false,
) {
    KOREAN("language:korean", "한국어"),
    JAPANESE("language:japanese", "일본어"),
    ENGLISH("language:english", "영어"),
    CHINESE("language:chinese", "중국어"),
    SPEECHLESS("language:speechless", "대사없음"),
    TRANSLATED("language:translated", "번역", isModifier = true),
    REWRITE("language:rewrite", "재번역", isModifier = true),
    TEXT_CLEANED("language:text_cleaned", "식자제거", isModifier = true);

    companion object {
        private val byCanonicalMap = entries.associateBy { it.canonical }
        val primaryCanonicals: Set<String> = entries.filterNot { it.isModifier }.map { it.canonical }.toSet()
        val allCanonicals: Set<String> = byCanonicalMap.keys

        fun fromCanonical(canonical: String): LanguageTagPreset? =
            byCanonicalMap[canonical.trim().lowercase()]
    }
}

@Serializable
data class SavedTagChip(
    val canonical: String,
    val state: String,
    val displayLabel: String = "",
)

@Serializable
data class SavedExploreQuery(
    val categoryIds: List<Int> = GalleryCategory.DEFAULT_SELECTED.map { it.id }.sorted(),
    val tagChips: List<SavedTagChip> = emptyList(),
    val freeText: String = "",
    val uploader: String? = null,
    val minViews: Long? = null,
    val maxViews: Long? = null,
    val minRating: Int? = null,
    val maxRating: Int? = null,
    val minPages: Int? = null,
    val maxPages: Int? = null,
    val startDateEpochSeconds: Long? = null,
    val endDateEpochSeconds: Long? = null,
    val sortName: String = SearchSort.ID_DESC.name,
)

object SavedExploreQueryCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    fun encode(query: SavedExploreQuery): String = json.encodeToString(query)

    fun decodeOrNull(raw: String?): SavedExploreQuery? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString(SavedExploreQuery.serializer(), raw)
        }.getOrNull()
    }
}
