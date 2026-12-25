package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class OffScreenDownloadsTest {
    private class Queue : DownloadQueue {
        val pending = MutableStateFlow(true)
        var held = false
        override fun pending(): Flow<Boolean> = pending
        override suspend fun hold() {
            held = true
        }

        override suspend fun goOn() {
            held = false
        }
    }

    /** iOS gives an app 30 s off the screen, counted from when it left. */
    private class Time(private val now: () -> Long) : OffScreenTime {
        var awake = 0
        var until = 0L
        override fun stayAwake(): () -> Unit {
            awake++
            until = now() + 30_000
            return { awake-- }
        }

        override fun leftMillis(): Long = until - now()
    }

    private val queue = Queue()
    private val needed = MutableStateFlow(true)
    private var heldBack = 0

    private fun app(block: TestScope.(OffScreenDownloads, Time) -> Unit) = runTest {
        val time = Time { currentTime }
        val downloads = OffScreenDownloads(queue, time)
        backgroundScope.launch { downloads.run(needed) { heldBack++ } }
        runCurrent()
        block(downloads, time)
    }

    @Test fun itStopsBeforeTheTimeIsOver() = app { _, time ->
        needed.value = false
        advanceTimeBy(22_000)
        runCurrent()
        assertFalse(queue.held)
        assertEquals(1, time.awake)
        advanceTimeBy(2_000)
        assertTrue(queue.held)
        assertEquals(1, heldBack)
        assertEquals(0, time.awake)
    }

    @Test fun theSystemGetsAMomentToTakeOverBeforeItStops() = app { downloads, _ ->
        needed.value = false
        advanceTimeBy(21_000)
        runCurrent()
        assertFalse(downloads.ending.value)
        advanceTimeBy(1_500)
        assertTrue(downloads.ending.value)
        assertFalse(queue.held)
        advanceTimeBy(1_000)
        assertTrue(queue.held)
        needed.value = true
        runCurrent()
        assertFalse(downloads.ending.value)
    }

    @Test fun itLetsTheAppSleepOnceAllIsDone() = app { _, time ->
        needed.value = false
        advanceTimeBy(5_000)
        queue.pending.value = false
        advanceTimeBy(1_500)
        assertEquals(0, time.awake)
        assertEquals(0, heldBack)
    }

    @Test fun comingBackGoesOn() = app { _, time ->
        needed.value = false
        advanceTimeBy(60_000)
        needed.value = true
        runCurrent()
        assertFalse(queue.held)
        assertEquals(0, time.awake)
    }

    @Test fun aShortLookAtAnotherAppStopsNothing() = app { _, time ->
        needed.value = false
        advanceTimeBy(5_000)
        needed.value = true
        advanceTimeBy(60_000)
        assertFalse(queue.held)
        assertEquals(0, time.awake)
        assertEquals(0, heldBack)
    }

    @Test fun aTaskOfTheSystemRunsTheQueueToItsEnd() = app { downloads, time ->
        needed.value = false
        advanceTimeBy(60_000)
        val task = launch { downloads.work() }
        advanceTimeBy(120_000)
        assertFalse(queue.held)
        assertTrue(task.isActive)
        queue.pending.value = false
        runCurrent()
        assertTrue(task.isCompleted)
        assertEquals(0, time.awake)
        assertEquals(1, heldBack)
    }

    @Test fun aTaskWhoseTimeIsOverEndsOnceTheQueueStopped() = app { downloads, _ ->
        needed.value = false
        advanceTimeBy(60_000)
        val task = launch { downloads.work() }
        runCurrent()
        task.cancel()
        advanceTimeBy(1_100)
        assertTrue(queue.held)
        assertTrue(task.isCompleted)
        assertEquals(2, heldBack)
    }

    @Test fun aTaskGivesWayToTheScreen() = app { downloads, _ ->
        needed.value = false
        advanceTimeBy(60_000)
        val task = launch { downloads.work() }
        runCurrent()
        needed.value = true
        runCurrent()
        task.cancel()
        runCurrent()
        assertTrue(task.isCompleted)
        assertFalse(queue.held)
    }

    @Test fun onlyWhatThePersonAskedForIsToldOnceItIsThere() = runTest {
        fun row(id: String, status: DownloadStatus, kind: DownloadKind = DownloadKind.MANUAL) = DownloadEntry("s", id, ContentType.VIDEO, id, "u", kind = kind, status = status, createdAtMillis = 0)
        val rows = flowOf(
            listOf(row("old", DownloadStatus.DONE), row("a", DownloadStatus.RUNNING), row("b", DownloadStatus.QUEUED, DownloadKind.ARCHIVE)),
            listOf(row("old", DownloadStatus.DONE), row("a", DownloadStatus.DONE), row("b", DownloadStatus.DONE, DownloadKind.ARCHIVE)),
            listOf(row("a", DownloadStatus.DONE)),
        )
        assertEquals(listOf("a"), rows.finished().toList().map { it.itemId })
    }

    @Test fun aWakeOffTheScreenRunsTheQueueForItsTime() = app { downloads, _ ->
        needed.value = false
        advanceTimeBy(60_000)
        downloads.woken()
        runCurrent()
        assertFalse(queue.held)
        advanceTimeBy(30_000)
        assertTrue(queue.held)
    }
}
