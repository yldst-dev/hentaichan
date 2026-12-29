package com.hentaichan.app.data.repository

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PendingDeletionCoordinatorTest {

    @Test
    fun bookmarkDeletionCanBeUndoneWithinFiveSecondsAndCommitsAfterFiveSeconds() = runTest {
        val deletedBookmarks = mutableListOf<Set<Long>>()
        val coordinator = PendingDeletionCoordinator(
            scope = backgroundScope,
            deleteBookmarks = { deletedBookmarks.add(it) },
            pauseDownloadWork = {},
            deleteDownload = {},
            resumeDownload = {},
        )

        coordinator.scheduleBookmarkDeletion(setOf(10L, 20L))
        assertEquals(setOf(10L, 20L), coordinator.pendingBookmarkIds.value)
        assertNotNull(coordinator.undoBanner.value)

        advanceTimeBy(4_900L)
        runCurrent()
        assertTrue(deletedBookmarks.isEmpty())
        assertTrue(coordinator.undo())
        assertTrue(coordinator.pendingBookmarkIds.value.isEmpty())
        assertNull(coordinator.undoBanner.value)

        advanceTimeBy(2_000L)
        runCurrent()
        assertTrue(deletedBookmarks.isEmpty())

        coordinator.scheduleBookmarkDeletion(setOf(30L))
        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(listOf(setOf(30L)), deletedBookmarks)
        assertTrue(coordinator.pendingBookmarkIds.value.isEmpty())
        assertNull(coordinator.undoBanner.value)
    }

    @Test
    fun downloadDeletionPausesImmediatelyResumesOnUndoAndCommitsPreviousOnNewDelete() = runTest {
        val paused = mutableListOf<Long>()
        val deletedDownloads = mutableListOf<Long>()
        val resumed = mutableListOf<Long>()
        val coordinator = PendingDeletionCoordinator(
            scope = backgroundScope,
            deleteBookmarks = {},
            pauseDownloadWork = { paused.add(it) },
            deleteDownload = { deletedDownloads.add(it) },
            resumeDownload = { resumed.add(it) },
        )

        coordinator.scheduleDownloadDeletion(galleryIds = setOf(100L), activeDownloadIds = setOf(100L))
        assertEquals(listOf(100L), paused)
        assertEquals(setOf(100L), coordinator.pendingDownloadIds.value)

        advanceTimeBy(2_500L)
        runCurrent()
        assertTrue(deletedDownloads.isEmpty())
        assertTrue(coordinator.undo())
        assertEquals(listOf(100L), resumed)
        assertTrue(deletedDownloads.isEmpty())

        coordinator.scheduleDownloadDeletion(galleryIds = setOf(200L))
        advanceTimeBy(1_000L)
        runCurrent()
        coordinator.scheduleDownloadDeletion(galleryIds = setOf(300L))
        runCurrent()
        assertEquals(listOf(200L), deletedDownloads)

        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(listOf(200L, 300L), deletedDownloads)
    }
}
