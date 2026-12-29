package com.hentaichan.app.domain.importer

import com.hentaichan.app.domain.model.GalleryTag

data class ParsedComicInfo(
    val title: String? = null,
    val writer: String? = null,
    val tags: List<GalleryTag> = emptyList(),
)

object ComicInfoParser {

    private val tagRegexCache = mapOf(
        "Title" to Regex("""<Title>([\s\S]*?)</Title>""", RegexOption.IGNORE_CASE),
        "Series" to Regex("""<Series>([\s\S]*?)</Series>""", RegexOption.IGNORE_CASE),
        "Writer" to Regex("""<Writer>([\s\S]*?)</Writer>""", RegexOption.IGNORE_CASE),
        "Penciller" to Regex("""<Penciller>([\s\S]*?)</Penciller>""", RegexOption.IGNORE_CASE),
        "Tags" to Regex("""<Tags>([\s\S]*?)</Tags>""", RegexOption.IGNORE_CASE),
        "Genre" to Regex("""<Genre>([\s\S]*?)</Genre>""", RegexOption.IGNORE_CASE),
        "LanguageISO" to Regex("""<LanguageISO>([\s\S]*?)</LanguageISO>""", RegexOption.IGNORE_CASE),
    )

    fun parse(xml: String): ParsedComicInfo {
        if (xml.isBlank()) return ParsedComicInfo()
        val title = extractTag(xml, "Title") ?: extractTag(xml, "Series")
        val writer = extractTag(xml, "Writer") ?: extractTag(xml, "Penciller")
        val rawTags = listOfNotNull(extractTag(xml, "Tags"), extractTag(xml, "Genre"))
            .flatMap { it.split(',', ';') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val langIso = extractTag(xml, "LanguageISO")?.lowercase()

        val parsedTags = LinkedHashMap<String, GalleryTag>()
        writer?.split(',', ';')?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach { author ->
            val key = "artist:${author.lowercase()}"
            parsedTags[key] = GalleryTag(id = 0L, namespace = "artist", name = author.lowercase())
        }
        for (raw in rawTags) {
            val tag = if (':' in raw) {
                val ns = raw.substringBefore(':').trim().lowercase()
                val name = raw.substringAfter(':').trim().lowercase()
                if (ns.isNotEmpty() && name.isNotEmpty()) GalleryTag(id = 0L, namespace = ns, name = name) else null
            } else {
                GalleryTag(id = 0L, namespace = "other", name = raw.lowercase())
            }
            if (tag != null) {
                parsedTags[tag.canonical] = tag
            }
        }
        val langName = when (langIso) {
            "ko", "kor" -> "korean"
            "ja", "jp", "jpn" -> "japanese"
            "en", "eng" -> "english"
            "zh", "zho" -> "chinese"
            else -> null
        }
        if (langName != null) {
            parsedTags["language:$langName"] = GalleryTag(id = 0L, namespace = "language", name = langName)
        }
        return ParsedComicInfo(
            title = title?.take(200),
            writer = writer?.take(120),
            tags = parsedTags.values.toList(),
        )
    }

    private fun extractTag(xml: String, tagName: String): String? {
        val raw = tagRegexCache[tagName]?.find(xml)?.groupValues?.getOrNull(1)?.trim() ?: return null
        if (raw.isEmpty()) return null
        return unescapeXml(raw).takeIf { it.isNotBlank() }
    }

    private fun unescapeXml(value: String): String = value
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
}
