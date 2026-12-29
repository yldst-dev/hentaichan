package com.hentaichan.app.domain.viewer

import com.hentaichan.app.domain.model.GalleryPage
import com.hentaichan.app.domain.model.PageMedia
import org.junit.Assert.assertEquals
import org.junit.Test

class SpreadLayoutCalculatorTest {

    @Test
    fun keepsCoverSoloPairsConsecutivePortraitsRespectsLandscapeAndExifRotation() {
        val pages = listOf(
            page(index = 0, width = 800, height = 1200, orientation = null),
            page(index = 1, width = 800, height = 1200, orientation = null),
            page(index = 2, width = 800, height = 1200, orientation = null),
            page(index = 3, width = 1600, height = 1000, orientation = null),
            page(index = 4, width = 1600, height = 1000, orientation = 6),
            page(index = 5, width = 800, height = 1200, orientation = null),
            page(index = 6, width = 800, height = 1200, orientation = null),
        )

        val slots = SpreadLayoutCalculator.buildSlots(pages, doublePageEnabled = true)

        assertEquals(
            listOf(
                listOf(0),
                listOf(1, 2),
                listOf(3),
                listOf(4, 5),
                listOf(6),
            ),
            slots.map { it.pageIndices },
        )
        assertEquals(1, SpreadLayoutCalculator.slotIndexForPage(slots, 1))
        assertEquals(1, SpreadLayoutCalculator.slotIndexForPage(slots, 2))
        assertEquals(3, SpreadLayoutCalculator.slotIndexForPage(slots, 5))
    }

    @Test
    fun singlePageModeProducesOnePagePerSlot() {
        val pages = (0..3).map { page(it, 800, 1200, null) }
        val slots = SpreadLayoutCalculator.buildSlots(pages, doublePageEnabled = false)
        assertEquals(listOf(listOf(0), listOf(1), listOf(2), listOf(3)), slots.map { it.pageIndices })
    }

    @Test
    fun shiftCoverOffsetPairsFromFirstPage() {
        val pages = (0..4).map { page(it, 800, 1200, null) }
        val shifted = SpreadLayoutCalculator.buildSlots(pages, doublePageEnabled = true, shiftCoverOffset = true)
        assertEquals(listOf(listOf(0, 1), listOf(2, 3), listOf(4)), shifted.map { it.pageIndices })
    }

    private fun page(index: Int, width: Int, height: Int, orientation: Int?): GalleryPage {
        val media = PageMedia(
            id = "p$index",
            server = 6,
            extension = "webp",
            sizeBytes = 1000L,
            width = width,
            height = height,
            orientation = orientation,
            url = "https://example.invalid/$index.webp",
            expiresAtEpochSeconds = null,
        )
        return GalleryPage(index = index, id = "p$index", name = "$index.webp", image = media, thumbnail = media)
    }
}
