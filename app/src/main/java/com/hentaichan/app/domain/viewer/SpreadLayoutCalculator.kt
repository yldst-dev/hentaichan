package com.hentaichan.app.domain.viewer

import com.hentaichan.app.domain.model.GalleryPage

data class PageSlot(
    val pageIndices: List<Int>,
) {
    val primaryPageIndex: Int
        get() = pageIndices.first()
}

object SpreadLayoutCalculator {

    fun buildSlots(
        pages: List<GalleryPage>,
        doublePageEnabled: Boolean,
        shiftCoverOffset: Boolean = false,
    ): List<PageSlot> {
        if (pages.isEmpty()) return emptyList()
        if (!doublePageEnabled) {
            return pages.indices.map { PageSlot(listOf(it)) }
        }

        val slots = mutableListOf<PageSlot>()
        var index = 0
        if (!shiftCoverOffset) {
            slots.add(PageSlot(listOf(0)))
            index = 1
        }

        while (index < pages.size) {
            val current = pages[index]
            val next = pages.getOrNull(index + 1)
            if (isPortrait(current) && next != null && isPortrait(next)) {
                slots.add(PageSlot(listOf(index, index + 1)))
                index += 2
            } else {
                slots.add(PageSlot(listOf(index)))
                index += 1
            }
        }
        return slots
    }

    fun slotIndexForPage(slots: List<PageSlot>, pageIndex: Int): Int {
        if (slots.isEmpty()) return 0
        val found = slots.indexOfFirst { pageIndex in it.pageIndices }
        return if (found >= 0) found else 0
    }

    private fun isPortrait(page: GalleryPage): Boolean {
        val w = page.image.effectiveWidth
        val h = page.image.effectiveHeight
        if (w <= 0 || h <= 0) return false
        return w < h
    }
}
