package com.hentaichan.app.data.remote.adapter

import com.hentaichan.app.data.local.entity.TagDictionaryEntity
import com.hentaichan.app.domain.search.TagFallbackTranslator
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class SeedTagEntryDto(
    val canonical: String,
    val namespace: String,
    val enName: String,
    val koName: String = "",
    val zhName: String = "",
)

@Singleton
class TagDictionaryParser @Inject constructor(
    private val json: Json,
) {
    private val langHeaderRegex = Regex("""["'](ko|zh)["']\s*:\s*\[""")
    private val pairRegex = Regex("""\[\s*"([^"\\]+)"\s*,\s*"((?:[^"\\]|\\.)*)"\s*]""")

    fun parseSeedJson(rawJson: String): List<TagDictionaryEntity> {
        val items = json.decodeFromString<List<SeedTagEntryDto>>(rawJson)
        return items.map { dto ->
            TagDictionaryEntity(
                canonical = dto.canonical,
                namespace = dto.namespace,
                enName = dto.enName,
                koName = TagFallbackTranslator.cleanTagText(dto.koName),
                zhName = dto.zhName.trim(),
            )
        }
    }

    fun parseLocalizedTagsJs(jsSource: String): List<TagDictionaryEntity> {
        val scopedSource = extractLocalizedTagsBlock(jsSource)
        val merged = LinkedHashMap<String, MutableTagEntry>()
        val headers = langHeaderRegex.findAll(scopedSource).toList()

        for (index in headers.indices) {
            val lang = headers[index].groupValues[1]
            val start = headers[index].range.last + 1
            val end = if (index + 1 < headers.size) headers[index + 1].range.first else scopedSource.length
            val section = scopedSource.substring(start, end)

            for (match in pairRegex.findAll(section)) {
                val canonical = match.groupValues[1].trim()
                val localized = unescapeJsonString(match.groupValues[2].trim())
                val colonIndex = canonical.indexOf(':')
                if (colonIndex <= 0 || colonIndex == canonical.lastIndex) continue
                val namespace = canonical.substring(0, colonIndex)
                val enName = canonical.substring(colonIndex + 1)
                val entry = merged.getOrPut(canonical) {
                    MutableTagEntry(canonical = canonical, namespace = namespace, enName = enName)
                }
                if (lang == "ko") {
                    entry.koName = TagFallbackTranslator.cleanTagText(localized)
                } else if (lang == "zh") {
                    entry.zhName = localized.trim()
                }
            }
        }

        return merged.values.map {
            TagDictionaryEntity(
                canonical = it.canonical,
                namespace = it.namespace,
                enName = it.enName,
                koName = it.koName,
                zhName = it.zhName,
            )
        }
    }

    private fun extractLocalizedTagsBlock(jsSource: String): String {
        val marker = jsSource.indexOf("localizedTags")
        val blockStart = if (marker >= 0) jsSource.indexOf('{', marker) else -1
        if (blockStart < 0) return jsSource
        val blockEnd = jsSource.indexOf("};", blockStart)
        return if (blockEnd > blockStart) {
            jsSource.substring(blockStart, blockEnd + 2)
        } else {
            jsSource.substring(blockStart)
        }
    }

    private fun unescapeJsonString(raw: String): String {
        if ('\\' !in raw) return raw
        return runCatching { json.decodeFromString<String>("\"$raw\"") }.getOrDefault(raw)
    }

    private class MutableTagEntry(
        val canonical: String,
        val namespace: String,
        val enName: String,
        var koName: String = "",
        var zhName: String = "",
    )
}
