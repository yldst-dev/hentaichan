package com.hentaichan.app.presentation.library

import com.hentaichan.app.domain.model.BookmarkItem
import com.hentaichan.app.domain.model.BookmarkType
import com.hentaichan.app.domain.model.GalleryCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySelectionTest {

    private val sampleBookmarks = listOf(
        BookmarkItem(
            id = 1L,
            folderId = 10L,
            type = BookmarkType.GALLERY,
            targetKey = "1001",
            galleryId = 1001L,
            title = "Sample One",
            thumbUrl = "",
            category = GalleryCategory.DOUJINSHI,
            fileCount = 24,
            createdAtMillis = 1L,
        ),
        BookmarkItem(
            id = 2L,
            folderId = 10L,
            type = BookmarkType.GALLERY,
            targetKey = "1002",
            galleryId = 1002L,
            title = "Sample Two",
            thumbUrl = "",
            category = GalleryCategory.MANGA,
            fileCount = 32,
            createdAtMillis = 2L,
        ),
        BookmarkItem(
            id = 3L,
            folderId = 20L,
            type = BookmarkType.TAG,
            targetKey = "language:korean",
            galleryId = null,
            title = "한국어",
            thumbUrl = "",
            category = GalleryCategory.MISC,
            fileCount = 0,
            createdAtMillis = 3L,
        ),
    )

    @Test
    fun selectToggleSelectAllAndPruneRespectActiveFolder() {
        val initial = LibraryUiState(
            selectedTab = LibraryTab.BOOKMARKS,
            selectedFolderId = 10L,
            bookmarks = sampleBookmarks,
        )

        val single = initial.toggleSelection(1L)
        assertTrue(single.isSelectionMode)
        assertFalse(single.isAllVisibleSelected)
        assertEquals(setOf(1L), single.selectedIds)

        val allInFolder = single.toggleSelectAllVisible()
        assertTrue(allInFolder.isAllVisibleSelected)
        assertEquals(setOf(1L, 2L), allInFolder.selectedIds)

        val cleared = allInFolder.toggleSelectAllVisible()
        assertFalse(cleared.isSelectionMode)
        assertTrue(cleared.selectedIds.isEmpty())

        val prunedAfterDeletion = allInFolder.copy(
            bookmarks = sampleBookmarks.filterNot { it.id == 2L },
        ).pruneSelection()
        assertEquals(setOf(1L), prunedAfterDeletion.selectedIds)
    }
}
