package com.hentaichan.app.domain.importer

import com.hentaichan.app.domain.backup.BackupSerializer
import com.hentaichan.app.domain.model.BookmarkType
import com.hentaichan.app.domain.model.GalleryCategory
import com.hentaichan.app.domain.model.ServerConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream

object NaturalOrderComparator : Comparator<String> {
    override fun compare(a: String?, b: String?): Int {
        if (a === b) return 0
        if (a == null) return -1
        if (b == null) return 1
        var ia = 0
        var ib = 0
        val lenA = a.length
        val lenB = b.length
        while (ia < lenA && ib < lenB) {
            val ca = a[ia]
            val cb = b[ib]
            if (ca.isDigit() && cb.isDigit()) {
                var endA = ia
                while (endA < lenA && a[endA].isDigit()) endA++
                var endB = ib
                while (endB < lenB && b[endB].isDigit()) endB++

                val numA = a.substring(ia, endA).trimStart('0')
                val numB = b.substring(ib, endB).trimStart('0')
                if (numA.length != numB.length) {
                    return numA.length.compareTo(numB.length)
                }
                val cmp = numA.compareTo(numB)
                if (cmp != 0) return cmp
                val rawLenCmp = (endA - ia).compareTo(endB - ib)
                if (rawLenCmp != 0) return rawLenCmp
                ia = endA
                ib = endB
            } else {
                val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (cmp != 0) return cmp
                ia++
                ib++
            }
        }
        return (lenA - ia).compareTo(lenB - ib)
    }
}

object ExternalBookmarkParser {

    private const val DEFAULT_IMPORT_FOLDER = "가져온 북마크"
    private const val MAX_DECOMPRESSED_BYTES = 50 * 1024 * 1024
    private val SUPPORTED_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "avif", "bmp")

    private val URL_ID_PATTERNS = listOf(
        Regex("""k-hentai\.org/r/(\d{3,10})""", RegexOption.IGNORE_CASE),
        Regex("""e[x-]?hentai\.org/g/(\d{3,10})""", RegexOption.IGNORE_CASE),
        Regex("""hitomi\.la/[^"'\s]*?[-/](\d{3,10})(?:\.html)?""", RegexOption.IGNORE_CASE),
        Regex("""nhentai\.net/g/(\d{3,10})""", RegexOption.IGNORE_CASE),
        Regex("""(?:^|/)(?:r|g|gallery|reader)/(\d{3,10})(?:[/?#.]|$)""", RegexOption.IGNORE_CASE),
    )

    private val HTML_ANCHOR_REGEX = Regex(
        """<a\b[^>]*href=["']([^"']+)["'][^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    private val NAME_BRACKET_ID_REGEX = Regex("""^[\[(](\d{4,9})[\])][\s._-]*(.*)$""")
    private val NAME_PREFIX_ID_REGEX = Regex("""^(\d{4,9})[\s._-]+(.+)$""")
    private val NAME_SUFFIX_ID_REGEX = Regex("""^(.+?)[\s._-]*[\[(](\d{4,9})[\])]$""")

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun isSupportedImageName(name: String): Boolean {
        val base = name.substringAfterLast('/').substringAfterLast('\\')
        if (base.isBlank() || base.startsWith(".")) return false
        if (name.contains("__MACOSX/", ignoreCase = true)) return false
        val ext = base.substringAfterLast('.', "").lowercase()
        return ext in SUPPORTED_IMAGE_EXTENSIONS
    }

    fun imageExtensionOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return if (ext in SUPPORTED_IMAGE_EXTENSIONS) ext else "webp"
    }

    fun extractGalleryIdAndCleanTitle(rawName: String): Pair<Long?, String> {
        val withoutExt = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("""\.(cbz|zip)$""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (withoutExt.isEmpty()) return null to "로컬 만화"

        NAME_BRACKET_ID_REGEX.matchEntire(withoutExt)?.let { m ->
            val gid = m.groupValues[1].toLongOrNull()
            val title = m.groupValues[2].trim().ifEmpty { withoutExt }
            return gid to title
        }
        NAME_PREFIX_ID_REGEX.matchEntire(withoutExt)?.let { m ->
            val gid = m.groupValues[1].toLongOrNull()
            val title = m.groupValues[2].trim().ifEmpty { withoutExt }
            return gid to title
        }
        NAME_SUFFIX_ID_REGEX.matchEntire(withoutExt)?.let { m ->
            val title = m.groupValues[1].trim().ifEmpty { withoutExt }
            val gid = m.groupValues[2].toLongOrNull()
            return gid to title
        }
        val pureDigits = withoutExt.toLongOrNull()
        if (pureDigits != null && withoutExt.length in 4..9) {
            return pureDigits to "#$pureDigits"
        }
        return null to withoutExt
    }

    fun extractGalleryId(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.all(Char::isDigit) && trimmed.length in 4..10) {
            return trimmed.toLongOrNull()?.takeIf { it > 0L }
        }
        for (pattern in URL_ID_PATTERNS) {
            val match = pattern.find(trimmed) ?: continue
            val parsed = match.groupValues[1].toLongOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return null
    }

    fun buildDefaultThumbUrl(galleryId: Long, thumbServerUrl: String): String {
        val step1 = galleryId / 1_000_000L
        val step2 = (galleryId % 1_000_000L) / 1_000L
        val step3 = galleryId % 1_000L
        return "${thumbServerUrl.trimEnd('/')}/$step1/$step2/$step3.webp"
    }

    fun parseBytes(
        bytes: ByteArray,
        fileName: String = "",
        thumbServerUrl: String = ServerConfig.DEFAULT_THUMB_SERVER_URL,
    ): ExternalBookmarkParseResult {
        if (bytes.isEmpty()) {
            return ExternalBookmarkParseResult("알 수 없는 파일", emptyList(), 0)
        }
        val payload = if (isGzip(bytes)) {
            decompressGzip(bytes)
        } else {
            bytes
        }
        if (payload.isEmpty()) {
            return ExternalBookmarkParseResult("빈 파일", emptyList(), 0)
        }

        val lowerName = fileName.lowercase()
        val trimmedTextStart = firstNonWhitespaceByte(payload)
        if (trimmedTextStart == '{'.code.toByte() || trimmedTextStart == '['.code.toByte()) {
            val text = payload.toString(Charsets.UTF_8)
            return parseJsonText(text, thumbServerUrl)
        }

        if (isGzip(bytes) || lowerName.endsWith(".tachibk") || lowerName.endsWith(".proto")) {
            val protoResult = runCatching { parseMihonProtobuf(payload, thumbServerUrl) }.getOrNull()
            if (protoResult != null && (protoResult.bookmarks.isNotEmpty() || protoResult.skippedCount > 0)) {
                return protoResult
            }
        }

        val text = payload.toString(Charsets.UTF_8)
        if (text.contains("<a ", ignoreCase = true) || text.contains("NETSCAPE-Bookmark", ignoreCase = true)) {
            val htmlResult = parseHtmlBookmarks(text, thumbServerUrl)
            if (htmlResult.bookmarks.isNotEmpty()) return htmlResult
        }

        val textResult = parsePlainTextList(text, thumbServerUrl)
        if (textResult.bookmarks.isNotEmpty()) return textResult

        val fallbackProto = runCatching { parseMihonProtobuf(payload, thumbServerUrl) }.getOrNull()
        if (fallbackProto != null && fallbackProto.bookmarks.isNotEmpty()) {
            return fallbackProto
        }

        return ExternalBookmarkParseResult("인식할 수 없는 형식", emptyList(), 0)
    }

    private fun parseJsonText(
        rawJson: String,
        thumbServerUrl: String,
    ): ExternalBookmarkParseResult {
        val nativeBackup = BackupSerializer.decodeAndValidate(rawJson).getOrNull()
        if (nativeBackup != null && nativeBackup.bookmarks.isNotEmpty()) {
            val records = nativeBackup.bookmarks.map { bm ->
                ImportedBookmarkRecord(
                    folderName = bm.folderName.ifBlank { DEFAULT_IMPORT_FOLDER },
                    type = BookmarkType.entries.firstOrNull { it.name == bm.type } ?: BookmarkType.GALLERY,
                    targetKey = bm.targetKey,
                    galleryId = bm.galleryId,
                    title = bm.title,
                    thumbUrl = bm.thumbUrl,
                    categoryId = bm.categoryId,
                    fileCount = bm.fileCount,
                    createdAtMillis = bm.createdAtMillis,
                )
            }
            return ExternalBookmarkParseResult("HentaiChan JSON", records, 0)
        }

        val root = runCatching { lenientJson.parseToJsonElement(rawJson) }.getOrNull()
            ?: return ExternalBookmarkParseResult("잘못된 JSON", emptyList(), 0)

        if (root is JsonObject && root["backupManga"] is JsonArray) {
            return parseMihonJson(root, thumbServerUrl)
        }

        val records = mutableListOf<ImportedBookmarkRecord>()
        var skipped = 0
        val seenKeys = HashSet<String>()

        fun collectElement(element: JsonElement, inheritedFolder: String) {
            when (element) {
                is JsonPrimitive -> {
                    val gid = extractGalleryId(element.content)
                    if (gid != null) {
                        val key = "$inheritedFolder|G|$gid"
                        if (seenKeys.add(key)) {
                            records.add(
                                ImportedBookmarkRecord(
                                    folderName = inheritedFolder,
                                    type = BookmarkType.GALLERY,
                                    targetKey = gid.toString(),
                                    galleryId = gid,
                                    title = "#$gid",
                                    thumbUrl = buildDefaultThumbUrl(gid, thumbServerUrl),
                                ),
                            )
                        }
                    } else {
                        skipped++
                    }
                }
                is JsonArray -> {
                    element.forEach { collectElement(it, inheritedFolder) }
                }
                is JsonObject -> {
                    val containerKeys = listOf(
                        "bookmarks",
                        "favorites",
                        "galleries",
                        "articles",
                        "items",
                        "data",
                        "manga",
                        "list",
                    )
                    var matchedNested = false
                    for (k in containerKeys) {
                        val child = element[k]
                        if (child is JsonArray || child is JsonObject) {
                            val folder = element.firstString("name", "folder", "folderName", "group", "category")
                                ?: inheritedFolder
                            collectElement(child, folder)
                            matchedNested = true
                        }
                    }
                    if (matchedNested) return

                    val rawId = element.firstLong("galleryId", "gallery_id", "gid", "article", "articleId", "id")
                        ?: element.firstString("url", "link", "href", "targetKey", "article", "gid", "id")
                            ?.let(::extractGalleryId)
                    val folder = element.firstString("folderName", "folder", "groupName", "group", "category")
                        ?.takeIf { it.isNotBlank() }
                        ?: inheritedFolder
                    val title = element.firstString("title", "name", "title_jpn")
                        ?.takeIf { it.isNotBlank() }
                    val thumb = element.firstString("thumbUrl", "thumb_url", "thumbnailUrl", "thumb", "cover")
                        .orEmpty()
                    val pages = element.firstInt("fileCount", "file_count", "pages", "pageCount") ?: 0

                    if (rawId != null && rawId > 0L) {
                        val key = "$folder|G|$rawId"
                        if (seenKeys.add(key)) {
                            records.add(
                                ImportedBookmarkRecord(
                                    folderName = folder,
                                    type = BookmarkType.GALLERY,
                                    targetKey = rawId.toString(),
                                    galleryId = rawId,
                                    title = title ?: "#$rawId",
                                    thumbUrl = thumb.ifBlank { buildDefaultThumbUrl(rawId, thumbServerUrl) },
                                    fileCount = pages.coerceAtLeast(0),
                                ),
                            )
                        }
                    } else {
                        val artist = element.firstString("artist", "author")?.trim()?.takeIf { it.isNotEmpty() }
                        if (artist != null) {
                            val normalized = "artist:${artist.lowercase().replace(' ', '_')}"
                            val key = "$folder|A|$normalized"
                            if (seenKeys.add(key)) {
                                records.add(
                                    ImportedBookmarkRecord(
                                        folderName = folder,
                                        type = BookmarkType.ARTIST,
                                        targetKey = normalized,
                                        galleryId = null,
                                        title = artist,
                                    ),
                                )
                            }
                        } else {
                            skipped++
                        }
                    }
                }
            }
        }

        collectElement(root, DEFAULT_IMPORT_FOLDER)
        return ExternalBookmarkParseResult("JSON 백업", records, skipped)
    }

    private fun parseMihonJson(
        root: JsonObject,
        thumbServerUrl: String,
    ): ExternalBookmarkParseResult {
        val categoriesByOrder = HashMap<Int, String>()
        val categories = root["backupCategories"] as? JsonArray
        categories?.forEachIndexed { idx, el ->
            val obj = el as? JsonObject ?: return@forEachIndexed
            val name = obj.firstString("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEachIndexed
            val order = obj.firstInt("order") ?: idx
            categoriesByOrder[order] = name
            categoriesByOrder.putIfAbsent(idx, name)
        }

        val records = mutableListOf<ImportedBookmarkRecord>()
        var skipped = 0
        val mangaList = root["backupManga"] as? JsonArray ?: JsonArray(emptyList())
        for (el in mangaList) {
            val obj = el as? JsonObject ?: continue
            val url = obj.firstString("url").orEmpty()
            val title = obj.firstString("title").orEmpty().trim()
            val artist = obj.firstString("artist", "author").orEmpty().trim()
            val thumb = obj.firstString("thumbnailUrl").orEmpty().trim()
            val catIds = (obj["categories"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }
                .orEmpty()
            val folderNames = catIds.mapNotNull { categoriesByOrder[it] }.ifEmpty { listOf("Mihon 북마크") }

            val gid = extractGalleryId(url) ?: extractGalleryId(title)
            if (gid != null && gid > 0L) {
                for (folder in folderNames.distinct()) {
                    records.add(
                        ImportedBookmarkRecord(
                            folderName = folder,
                            type = BookmarkType.GALLERY,
                            targetKey = gid.toString(),
                            galleryId = gid,
                            title = title.ifBlank { "#$gid" },
                            thumbUrl = thumb.ifBlank { buildDefaultThumbUrl(gid, thumbServerUrl) },
                        ),
                    )
                }
            } else if (artist.isNotBlank()) {
                val normalized = "artist:${artist.lowercase().replace(' ', '_')}"
                records.add(
                    ImportedBookmarkRecord(
                        folderName = folderNames.first(),
                        type = BookmarkType.ARTIST,
                        targetKey = normalized,
                        galleryId = null,
                        title = artist,
                    ),
                )
            } else {
                skipped++
            }
        }
        return ExternalBookmarkParseResult("Mihon / Tachiyomi JSON", records, skipped)
    }

    private fun parseMihonProtobuf(
        payload: ByteArray,
        thumbServerUrl: String,
    ): ExternalBookmarkParseResult {
        val rawManga = mutableListOf<MihonProtoManga>()
        val categories = mutableListOf<MihonProtoCategory>()

        val reader = ProtoWireReader(payload)
        while (reader.hasRemaining()) {
            val tag = reader.readVarint() ?: break
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when {
                fieldNumber == 1 && wireType == 2 -> {
                    val sub = reader.readBytes() ?: break
                    rawManga.add(parseMihonMangaMessage(sub))
                }
                fieldNumber == 2 && wireType == 2 -> {
                    val sub = reader.readBytes() ?: break
                    categories.add(parseMihonCategoryMessage(sub))
                }
                else -> if (!reader.skipField(wireType)) break
            }
        }

        val categoryByOrder = HashMap<Long, String>()
        categories.forEachIndexed { idx, cat ->
            if (cat.name.isNotBlank()) {
                categoryByOrder[cat.order] = cat.name
                categoryByOrder.putIfAbsent(idx.toLong(), cat.name)
            }
        }

        val records = mutableListOf<ImportedBookmarkRecord>()
        var skipped = 0
        for (manga in rawManga) {
            val folderNames = manga.categories
                .mapNotNull { categoryByOrder[it] }
                .ifEmpty { listOf("Mihon 북마크") }
                .distinct()
            val gid = extractGalleryId(manga.url) ?: extractGalleryId(manga.title)
            if (gid != null && gid > 0L) {
                for (folder in folderNames) {
                    records.add(
                        ImportedBookmarkRecord(
                            folderName = folder,
                            type = BookmarkType.GALLERY,
                            targetKey = gid.toString(),
                            galleryId = gid,
                            title = manga.title.ifBlank { "#$gid" },
                            thumbUrl = manga.thumbnailUrl.ifBlank { buildDefaultThumbUrl(gid, thumbServerUrl) },
                        ),
                    )
                }
            } else {
                val artist = manga.artist.ifBlank { manga.author }.trim()
                if (artist.isNotBlank()) {
                    val normalized = "artist:${artist.lowercase().replace(' ', '_')}"
                    records.add(
                        ImportedBookmarkRecord(
                            folderName = folderNames.first(),
                            type = BookmarkType.ARTIST,
                            targetKey = normalized,
                            galleryId = null,
                            title = artist,
                        ),
                    )
                } else {
                    skipped++
                }
            }
        }
        return ExternalBookmarkParseResult("Mihon / Tachiyomi 백업", records, skipped)
    }

    private fun parseMihonCategoryMessage(bytes: ByteArray): MihonProtoCategory {
        var name = ""
        var order = 0L
        val reader = ProtoWireReader(bytes)
        while (reader.hasRemaining()) {
            val tag = reader.readVarint() ?: break
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when {
                fieldNumber == 1 && wireType == 2 -> name = reader.readString().orEmpty().trim()
                fieldNumber == 2 && wireType == 0 -> order = reader.readVarint() ?: 0L
                else -> if (!reader.skipField(wireType)) break
            }
        }
        return MihonProtoCategory(name = name, order = order)
    }

    private fun parseMihonMangaMessage(bytes: ByteArray): MihonProtoManga {
        var url = ""
        var title = ""
        var artist = ""
        var author = ""
        var thumbnailUrl = ""
        val categories = mutableListOf<Long>()
        val reader = ProtoWireReader(bytes)
        while (reader.hasRemaining()) {
            val tag = reader.readVarint() ?: break
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when {
                fieldNumber == 2 && wireType == 2 -> url = reader.readString().orEmpty().trim()
                fieldNumber == 3 && wireType == 2 -> title = reader.readString().orEmpty().trim()
                fieldNumber == 4 && wireType == 2 -> artist = reader.readString().orEmpty().trim()
                fieldNumber == 5 && wireType == 2 -> author = reader.readString().orEmpty().trim()
                fieldNumber == 9 && wireType == 2 -> thumbnailUrl = reader.readString().orEmpty().trim()
                fieldNumber == 17 && wireType == 0 -> reader.readVarint()?.let(categories::add)
                fieldNumber == 17 && wireType == 2 -> {
                    val packed = reader.readBytes() ?: break
                    val sub = ProtoWireReader(packed)
                    while (sub.hasRemaining()) {
                        sub.readVarint()?.let(categories::add) ?: break
                    }
                }
                else -> if (!reader.skipField(wireType)) break
            }
        }
        return MihonProtoManga(
            url = url,
            title = title,
            artist = artist,
            author = author,
            thumbnailUrl = thumbnailUrl,
            categories = categories,
        )
    }

    private fun parseHtmlBookmarks(
        html: String,
        thumbServerUrl: String,
    ): ExternalBookmarkParseResult {
        val records = mutableListOf<ImportedBookmarkRecord>()
        val seen = HashSet<Long>()
        var skipped = 0
        for (match in HTML_ANCHOR_REGEX.findAll(html)) {
            val href = match.groupValues[1]
            val text = match.groupValues[2]
                .replace(Regex("<[^>]+>"), "")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .trim()
            val gid = extractGalleryId(href)
            if (gid != null && gid > 0L) {
                if (seen.add(gid)) {
                    records.add(
                        ImportedBookmarkRecord(
                            folderName = "브라우저 북마크",
                            type = BookmarkType.GALLERY,
                            targetKey = gid.toString(),
                            galleryId = gid,
                            title = text.ifBlank { "#$gid" },
                            thumbUrl = buildDefaultThumbUrl(gid, thumbServerUrl),
                        ),
                    )
                }
            } else {
                skipped++
            }
        }
        return ExternalBookmarkParseResult("HTML 북마크", records, skipped)
    }

    private fun parsePlainTextList(
        text: String,
        thumbServerUrl: String,
    ): ExternalBookmarkParseResult {
        val records = mutableListOf<ImportedBookmarkRecord>()
        val seen = HashSet<Long>()
        var skipped = 0
        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { line ->
                val parts = line.split(Regex("""[\t,|]"""), limit = 2)
                val first = parts[0].trim()
                val second = parts.getOrNull(1)?.trim().orEmpty()
                val gid = extractGalleryId(first) ?: extractGalleryId(line)
                if (gid != null && gid > 0L) {
                    if (seen.add(gid)) {
                        records.add(
                            ImportedBookmarkRecord(
                                folderName = DEFAULT_IMPORT_FOLDER,
                                type = BookmarkType.GALLERY,
                                targetKey = gid.toString(),
                                galleryId = gid,
                                title = second.ifBlank { "#$gid" },
                                thumbUrl = buildDefaultThumbUrl(gid, thumbServerUrl),
                            ),
                        )
                    }
                } else {
                    skipped++
                }
            }
        return ExternalBookmarkParseResult("텍스트 / URL 목록", records, skipped)
    }

    private fun isGzip(bytes: ByteArray): Boolean {
        return bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()
    }

    private fun decompressGzip(bytes: ByteArray): ByteArray {
        GZIPInputStream(ByteArrayInputStream(bytes)).use { gzip ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = gzip.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_DECOMPRESSED_BYTES) {
                    throw IllegalArgumentException("백업 파일 크기가 허용 한도(50MB)를 초과합니다.")
                }
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }

    private fun firstNonWhitespaceByte(bytes: ByteArray): Byte? {
        var idx = 0
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            idx = 3
        }
        while (idx < bytes.size) {
            val b = bytes[idx]
            if (b != ' '.code.toByte() && b != '\n'.code.toByte() && b != '\r'.code.toByte() && b != '\t'.code.toByte()) {
                return b
            }
            idx++
        }
        return null
    }

    private fun JsonObject.firstString(vararg keys: String): String? {
        for (key in keys) {
            val value = (this[key] as? JsonPrimitive)?.contentOrNull
            if (!value.isNullOrBlank()) return value
        }
        return null
    }

    private fun JsonObject.firstLong(vararg keys: String): Long? {
        for (key in keys) {
            val prim = this[key] as? JsonPrimitive ?: continue
            val v = prim.longOrNull ?: prim.contentOrNull?.toLongOrNull()
            if (v != null && v > 0L) return v
        }
        return null
    }

    private fun JsonObject.firstInt(vararg keys: String): Int? {
        for (key in keys) {
            val prim = this[key] as? JsonPrimitive ?: continue
            val v = prim.intOrNull ?: prim.contentOrNull?.toIntOrNull()
            if (v != null) return v
        }
        return null
    }

    private data class MihonProtoCategory(
        val name: String,
        val order: Long,
    )

    private data class MihonProtoManga(
        val url: String,
        val title: String,
        val artist: String,
        val author: String,
        val thumbnailUrl: String,
        val categories: List<Long>,
    )

    private class ProtoWireReader(private val data: ByteArray) {
        private var pos = 0

        fun hasRemaining(): Boolean = pos < data.size

        fun readVarint(): Long? {
            var result = 0L
            var shift = 0
            while (pos < data.size && shift < 64) {
                val b = data[pos++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) return result
                shift += 7
            }
            return null
        }

        fun readBytes(): ByteArray? {
            val len = readVarint()?.toInt() ?: return null
            if (len < 0 || pos + len > data.size) return null
            val slice = data.copyOfRange(pos, pos + len)
            pos += len
            return slice
        }

        fun readString(): String? = readBytes()?.toString(Charsets.UTF_8)

        fun skipField(wireType: Int): Boolean {
            return when (wireType) {
                0 -> readVarint() != null
                1 -> {
                    if (pos + 8 > data.size) return false
                    pos += 8
                    true
                }
                2 -> {
                    val len = readVarint()?.toInt() ?: return false
                    if (len < 0 || pos + len > data.size) return false
                    pos += len
                    true
                }
                5 -> {
                    if (pos + 4 > data.size) return false
                    pos += 4
                    true
                }
                else -> false
            }
        }
    }
}
