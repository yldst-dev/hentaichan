package com.hentaichan.app.domain.importer

import com.hentaichan.app.domain.model.BookmarkType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class ExternalBookmarkParserTest {

    @Test
    fun parsesGzippedMihonProtobufBackupWithCategoriesAndFallbackArtist() {
        val categoryMsg = protoBytes {
            writeString(1, "즐겨찾기")
            writeVarint(2, 0L)
        }
        val mangaWithGid = protoBytes {
            writeVarint(1, 999L)
            writeString(2, "/g/4431622/abcdef1234/")
            writeString(3, "Sample Doujinshi")
            writeString(4, "sample_artist")
            writeString(9, "https://cdn.example.com/thumb.webp")
            writeVarint(17, 0L)
        }
        val mangaArtistOnly = protoBytes {
            writeVarint(1, 999L)
            writeString(2, "/manga/non-numeric-slug")
            writeString(3, "Another Work")
            writeString(4, "Artist Alpha")
        }
        val backupProto = protoBytes {
            writeLengthDelimited(1, mangaWithGid)
            writeLengthDelimited(1, mangaArtistOnly)
            writeLengthDelimited(2, categoryMsg)
        }
        val gzipped = ByteArrayOutputStream().use { raw ->
            GZIPOutputStream(raw).use { it.write(backupProto) }
            raw.toByteArray()
        }

        val result = ExternalBookmarkParser.parseBytes(gzipped, "backup.tachibk")
        assertEquals("Mihon / Tachiyomi 백업", result.sourceFormat)
        assertEquals(2, result.bookmarks.size)

        val first = result.bookmarks[0]
        assertEquals("즐겨찾기", first.folderName)
        assertEquals(BookmarkType.GALLERY, first.type)
        assertEquals(4431622L, first.galleryId)
        assertEquals("Sample Doujinshi", first.title)

        val second = result.bookmarks[1]
        assertEquals(BookmarkType.ARTIST, second.type)
        assertEquals("artist:artist_alpha", second.targetKey)
    }

    @Test
    fun parsesGenericJsonAndHtmlAndPlainTextUrls() {
        val json = """
            {
              "bookmarks": [
                {"gid": 123456, "title": "First", "folder": "읽을 목록"},
                {"url": "https://hitomi.la/doujinshi/sample-789012.html", "title": "Second"}
              ]
            }
        """.trimIndent()
        val jsonResult = ExternalBookmarkParser.parseBytes(json.toByteArray(), "violet.json")
        assertEquals(2, jsonResult.bookmarks.size)
        assertEquals(123456L, jsonResult.bookmarks[0].galleryId)
        assertEquals("읽을 목록", jsonResult.bookmarks[0].folderName)
        assertEquals(789012L, jsonResult.bookmarks[1].galleryId)

        val html = """
            <DT><A HREF="https://k-hentai.org/r/555111">Korean Title</A>
            <DT><A HREF="https://e-hentai.org/g/666222/deadbeef/">EH Title</A>
        """.trimIndent()
        val htmlResult = ExternalBookmarkParser.parseBytes(html.toByteArray(), "bookmarks.html")
        assertEquals(2, htmlResult.bookmarks.size)
        assertEquals(555111L, htmlResult.bookmarks[0].galleryId)
        assertEquals("Korean Title", htmlResult.bookmarks[0].title)
        assertEquals(666222L, htmlResult.bookmarks[1].galleryId)

        val text = "https://k-hentai.org/r/333444\n999888\nnot_an_id\n"
        val textResult = ExternalBookmarkParser.parseBytes(text.toByteArray(), "list.txt")
        assertEquals(2, textResult.bookmarks.size)
        assertEquals(1, textResult.skippedCount)
    }

    @Test
    fun naturalOrderAndFilenameExtractionWorkAccurately() {
        val sorted = listOf("10.jpg", "2.jpg", "1.jpg", "100.jpg", "03.jpg")
            .sortedWith(NaturalOrderComparator)
        assertEquals(listOf("1.jpg", "2.jpg", "03.jpg", "10.jpg", "100.jpg"), sorted)

        val (gid1, title1) = ExternalBookmarkParser.extractGalleryIdAndCleanTitle("[4431622] Sample Comic.cbz")
        assertEquals(4431622L, gid1)
        assertEquals("Sample Comic", title1)

        val (gid2, title2) = ExternalBookmarkParser.extractGalleryIdAndCleanTitle("My Local Manga (123456).zip")
        assertEquals(123456L, gid2)
        assertEquals("My Local Manga", title2)

        assertTrue(ExternalBookmarkParser.isSupportedImageName("page_01.webp"))
        assertFalse(ExternalBookmarkParser.isSupportedImageName("__MACOSX/._01.jpg"))
        assertFalse(ExternalBookmarkParser.isSupportedImageName(".nomedia"))
    }

    private fun protoBytes(block: ProtoWriter.() -> Unit): ByteArray {
        val writer = ProtoWriter()
        writer.block()
        return writer.toByteArray()
    }

    private class ProtoWriter {
        private val out = ByteArrayOutputStream()

        fun writeVarint(fieldNumber: Int, value: Long) {
            writeRawVarint(((fieldNumber shl 3) or 0).toLong())
            writeRawVarint(value)
        }

        fun writeString(fieldNumber: Int, value: String) {
            writeLengthDelimited(fieldNumber, value.toByteArray(Charsets.UTF_8))
        }

        fun writeLengthDelimited(fieldNumber: Int, payload: ByteArray) {
            writeRawVarint(((fieldNumber shl 3) or 2).toLong())
            writeRawVarint(payload.size.toLong())
            out.write(payload)
        }

        fun toByteArray(): ByteArray = out.toByteArray()

        private fun writeRawVarint(initial: Long) {
            var v = initial
            while ((v and 0x7FL.inv()) != 0L) {
                out.write(((v.toInt() and 0x7F) or 0x80))
                v = v ushr 7
            }
            out.write(v.toInt() and 0x7F)
        }
    }
}
