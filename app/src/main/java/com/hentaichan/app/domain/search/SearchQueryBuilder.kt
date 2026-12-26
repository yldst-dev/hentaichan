package com.hentaichan.app.domain.search

import com.hentaichan.app.domain.model.Gallery
import com.hentaichan.app.domain.model.SearchParams

enum class TagChipState {
    INCLUDE,
    EXCLUDE,
}

data class TagFilterChip(
    val canonical: String,
    val state: TagChipState,
    val displayLabel: String = canonical,
) {
    fun toggled(): TagFilterChip = copy(
        state = if (state == TagChipState.INCLUDE) TagChipState.EXCLUDE else TagChipState.INCLUDE,
    )
}

data class HybridSearchPlan(
    val serverSearchQuery: String,
    val clientExcludedTags: Set<String>,
    val clientExcludedUploaders: Set<String>,
    val overflowedExcludeTags: List<String>,
) {
    fun shouldKeep(gallery: Gallery): Boolean {
        if (!gallery.isReadable) return false
        if (gallery.isBlocked) return false
        val uploader = gallery.uploader?.trim()?.lowercase()
        if (uploader != null && uploader in clientExcludedUploaders) return false
        if (clientExcludedTags.isNotEmpty()) {
            val galleryTags = gallery.tags.map { it.canonical.lowercase() }
            if (galleryTags.any { it in clientExcludedTags }) return false
        }
        return true
    }
}

object SearchQueryBuilder {

    fun build(
        tagChips: List<TagFilterChip>,
        freeText: String = "",
        globalBlockedTags: Set<String> = emptySet(),
        globalBlockedUploaders: Set<String> = emptySet(),
        maxLength: Int = SearchParams.MAX_SEARCH_LENGTH,
    ): HybridSearchPlan {
        val includeTokens = tagChips
            .filter { it.state == TagChipState.INCLUDE }
            .map { formatTagToken(it.canonical, excluded = false) }
            .distinct()

        val excludeItems = tagChips
            .filter { it.state == TagChipState.EXCLUDE }
            .distinctBy { it.canonical.lowercase() }

        val queryBuilder = StringBuilder()

        fun tryAppend(token: String): Boolean {
            if (token.isBlank()) return true
            val separatorLength = if (queryBuilder.isEmpty()) 0 else 1
            val candidateLen = queryBuilder.length + separatorLength + token.length
            val candidateBytes = (queryBuilder.toString() + (if (separatorLength == 1) " " else "") + token)
                .toByteArray(Charsets.UTF_8).size
            if (candidateLen > maxLength || candidateBytes > maxLength) return false
            if (separatorLength == 1) queryBuilder.append(' ')
            queryBuilder.append(token)
            return true
        }

        for (token in includeTokens) {
            tryAppend(token)
        }

        val trimmedFreeText = freeText.trim()
        if (trimmedFreeText.isNotEmpty()) {
            for (word in trimmedFreeText.split(Regex("\\s+"))) {
                tryAppend(word)
            }
        }

        val overflowedExcludes = mutableListOf<String>()
        for (chip in excludeItems) {
            val token = formatTagToken(chip.canonical, excluded = true)
            if (!tryAppend(token)) {
                overflowedExcludes.add(chip.canonical.lowercase())
            }
        }

        val normalizedClientTags = buildSet {
            globalBlockedTags.forEach { add(it.trim().lowercase()) }
            overflowedExcludes.forEach { add(it) }
        }
        val normalizedClientUploaders = globalBlockedUploaders
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()

        return HybridSearchPlan(
            serverSearchQuery = queryBuilder.toString(),
            clientExcludedTags = normalizedClientTags,
            clientExcludedUploaders = normalizedClientUploaders,
            overflowedExcludeTags = overflowedExcludes,
        )
    }

    private fun formatTagToken(rawTag: String, excluded: Boolean): String {
        val cleaned = rawTag.trim().removePrefix("-").removePrefix("+")
        val formatted = if (' ' in cleaned && !cleaned.startsWith('"')) {
            "\"$cleaned\""
        } else {
            cleaned
        }
        return if (excluded) "-$formatted" else formatted
    }
}
