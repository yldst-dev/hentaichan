package com.hentaichan.app.data.remote.adapter

import com.hentaichan.app.domain.model.ArchiveSource
import com.hentaichan.app.domain.model.GalleryCategory
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderParserTest {

    private val parser = ReaderParser(
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        },
    )

    @Test
    fun parseGalleryDetailHandlesBracesAndEscapedQuotesInStrings() {
        val html = readFixture("fixtures/reader_sample.html")
        val detail = parser.parseGalleryDetail(html)

        assertEquals(4431894L, detail.gallery.id)
        assertEquals("""[Sample Circle] Adventure {Special "Remix"} \ Edition""", detail.gallery.title)
        assertEquals("アドベンチャー {特別版}", detail.gallery.titleJapanese)
        assertEquals(GalleryCategory.NON_H, detail.gallery.category)
        assertEquals(ArchiveSource.EXHENTAI, detail.gallery.archiveSource)
        assertEquals(1798239884000L, detail.gallery.postedAtMillis)
        assertEquals(1798240086401L, detail.gallery.updatedAtMillis)
        assertEquals(4.5, detail.gallery.ratingScore, 0.001)
        assertEquals(2, detail.pages.size)

        val firstPage = detail.pages[0]
        assertEquals(768, firstPage.image.effectiveWidth)
        assertEquals(1280, firstPage.image.effectiveHeight)
        assertEquals(1798415999L, firstPage.image.expiresAtEpochSeconds)

        val secondPage = detail.pages[1]
        assertTrue(secondPage.image.isRotatedDimensions)
        assertEquals(1000, secondPage.image.effectiveWidth)
        assertEquals(1600, secondPage.image.effectiveHeight)
        assertEquals(1798415000L, secondPage.image.expiresAtEpochSeconds)

        assertEquals(1798415000L, detail.minExpiresAtEpochSeconds)
    }

    @Test(expected = ReaderParseException::class)
    fun parseGalleryDetailThrowsWhenMarkerMissing() {
        parser.parseGalleryDetail("<html><script>const other = {};</script></html>")
    }

    @Test(expected = ReaderParseException::class)
    fun parseGalleryDetailThrowsWhenBracesUnbalanced() {
        parser.parseGalleryDetail("<script>const gallery = {\"id\": 1, \"title\": \"broken\";</script>")
    }

    private fun readFixture(path: String): String {
        return requireNotNull(javaClass.classLoader?.getResource(path)).readText()
    }
}
