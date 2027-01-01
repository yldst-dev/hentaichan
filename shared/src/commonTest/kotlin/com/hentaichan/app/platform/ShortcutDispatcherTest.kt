package com.hentaichan.app.platform

import com.hentaichan.app.presentation.viewer.VolumeKeyDispatcher
import com.hentaichan.app.presentation.viewer.VolumeKeyEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShortcutDispatcherTest {

    @Test
    fun shortcutBurstWithStalledCollectorNeverDropsDispatchOrBlocksFastCollector() = runTest {
        val dispatcher = ShortcutDispatcher()
        val gate = CompletableDeferred<Unit>()
        val slowReceived = mutableListOf<AppShortcutEvent>()
        val fastReceived = mutableListOf<AppShortcutEvent>()

        val slowJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            dispatcher.events.collect { event ->
                slowReceived.add(event)
                if (slowReceived.size == 1) {
                    gate.await()
                }
            }
        }
        val fastJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            dispatcher.events.collect { event ->
                fastReceived.add(event)
            }
        }

        val events = buildList {
            repeat(77) { add(AppShortcutEvent.ViewerStep(forward = true)) }
            add(AppShortcutEvent.SelectTab(1))
            add(AppShortcutEvent.ViewerStep(forward = false))
            add(AppShortcutEvent.NavigateBack)
        }

        events.forEach { event ->
            assertTrue(dispatcher.dispatch(event))
        }

        assertEquals(events, fastReceived)
        assertEquals(1, slowReceived.size)

        gate.complete(Unit)
        assertEquals(
            listOf(
                AppShortcutEvent.SelectTab(1),
                AppShortcutEvent.ViewerStep(forward = false),
                AppShortcutEvent.NavigateBack,
            ),
            slowReceived.takeLast(3),
        )

        slowJob.cancel()
        fastJob.cancel()
    }

    @Test
    fun shortcutViewerActiveCountHandlesOverlappingTransitionsAndUnderflow() {
        val dispatcher = ShortcutDispatcher()
        assertFalse(dispatcher.isViewerActive)
        assertFalse(dispatcher.viewerActiveState.value)

        dispatcher.enterViewer()
        assertTrue(dispatcher.isViewerActive)
        assertTrue(dispatcher.viewerActiveState.value)

        dispatcher.enterViewer()
        dispatcher.exitViewer()
        assertTrue(dispatcher.isViewerActive)
        assertTrue(dispatcher.viewerActiveState.value)

        dispatcher.exitViewer()
        assertFalse(dispatcher.isViewerActive)
        assertFalse(dispatcher.viewerActiveState.value)

        dispatcher.exitViewer()
        dispatcher.enterViewer()
        assertTrue(dispatcher.isViewerActive)
        assertTrue(dispatcher.viewerActiveState.value)
    }

    @Test
    fun volumeKeyDispatcherBurstAndRefCountWorkCorrectly() = runTest {
        val dispatcher = VolumeKeyDispatcher()
        assertFalse(dispatcher.isViewerActive)
        assertFalse(dispatcher.dispatchHardwareStep(isNext = true))

        dispatcher.enterViewer()
        dispatcher.enterViewer()
        dispatcher.exitViewer()
        assertTrue(dispatcher.isViewerActive)

        val gate = CompletableDeferred<Unit>()
        val slowReceived = mutableListOf<VolumeKeyEvent>()
        val fastReceived = mutableListOf<VolumeKeyEvent>()

        val slowJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            dispatcher.events.collect { event ->
                slowReceived.add(event)
                if (slowReceived.size == 1) {
                    gate.await()
                }
            }
        }
        val fastJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            dispatcher.events.collect { event ->
                fastReceived.add(event)
            }
        }

        val steps = List(24) { index -> index % 2 == 0 }
        steps.forEach { isNext ->
            assertTrue(dispatcher.dispatchHardwareStep(isNext))
        }

        assertEquals(24, fastReceived.size)
        assertEquals(VolumeKeyEvent.VOLUME_UP, fastReceived.last())

        gate.complete(Unit)
        assertEquals(VolumeKeyEvent.VOLUME_UP, slowReceived.last())

        slowJob.cancel()
        fastJob.cancel()

        dispatcher.exitViewer()
        assertFalse(dispatcher.isViewerActive)
        dispatcher.exitViewer()
        dispatcher.enterViewer()
        assertTrue(dispatcher.isViewerActive)
    }
}
