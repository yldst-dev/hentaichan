package com.hentaichan.app.presentation.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ViewerShareHelperTest {

    @Test
    fun buildsGalleryAndPageUrlsOnlyForPositiveGalleryIds() {
        assertNull(ViewerShareHelper.galleryUrl(0L))
        assertNull(ViewerShareHelper.galleryUrl(-12L))
        assertNull(ViewerShareHelper.galleryPageUrl(-5L, 3))

        assertEquals("https://k-hentai.org/r/4431894", ViewerShareHelper.galleryUrl(4431894L))
        assertEquals("https://k-hentai.org/r/4431894#1", ViewerShareHelper.galleryPageUrl(4431894L, 0))
        assertEquals("https://k-hentai.org/r/4431894#15", ViewerShareHelper.galleryPageUrl(4431894L, 14))
        assertEquals("https://k-hentai.org/r/4431894#1", ViewerShareHelper.galleryPageUrl(4431894L, -2))
    }

    @Test
    fun trimsOuterLetterboxBarsWhilePreservingVisibleArtwork() {
        val w = 200
        val h = 120
        val bg = 0xFF181A1F.toInt()
        val art = 0xFFEEEEEE.toInt()
        val pixels = IntArray(w * h) { bg }

        for (y in 10 until 110) {
            for (x in 40 until 160) {
                pixels[y * w + x] = art
            }
        }

        val cropped = ViewerShareHelper.trimLetterboxBounds(pixels, w, h, bg)
        assertEquals(ViewportCropRect(left = 40, top = 10, width = 120, height = 100), cropped)
    }

    @Test
    fun preservesFullBoundsWhenArtworkFillsViewportOrAllBackground() {
        val w = 160
        val h = 120
        val bg = 0xFF000000.toInt()
        val art = 0xFFAA5533.toInt()

        val fullArt = IntArray(w * h) { art }
        assertEquals(
            ViewportCropRect(0, 0, w, h),
            ViewerShareHelper.trimLetterboxBounds(fullArt, w, h, bg),
        )

        val allBg = IntArray(w * h) { bg }
        val result = ViewerShareHelper.trimLetterboxBounds(allBg, w, h, bg)
        assertEquals(64, result.width)
        assertEquals(64, result.height)
    }
}
