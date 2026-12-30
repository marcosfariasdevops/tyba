package io.gitlab.marcosfariasdev.tyba.sharedlogic.updates

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.deviceOnly
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What asks for the notification permission (docs/ui.md): only what the person does while the app watches, never what was so already. */
class NotificationNeedsTest {
    private val newUploads = MutableStateFlow(false)
    private val follows = MutableStateFlow(listOf<Subscription>())
    private val downloading = MutableStateFlow(false)
    private val keepsSyncing = MutableStateFlow(false)

    private fun TestScope.needs(): List<NotificationNeed> {
        val seen = mutableListOf<NotificationNeed>()
        val flow: Flow<NotificationNeed> = notificationNeeds(newUploads, follows, downloading, keepsSyncing)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { flow.collect { seen += it } }
        return seen
    }

    private fun follow(id: String, mode: NotifyMode = NotifyMode.DEFAULT) = Subscription("yt", id, id, notify = mode)

    @Test fun whatWasAlreadySoAsksForNothing() = runTest {
        newUploads.value = true
        follows.value = listOf(follow("a", NotifyMode.ALWAYS))
        keepsSyncing.value = true
        assertEquals(emptyList(), needs())
    }

    @Test fun turningNewUploadsOnAsks() = runTest {
        val seen = needs()
        newUploads.value = true
        assertEquals(listOf(NotificationNeed.NEW_UPLOADS), seen)
    }

    @Test fun aFollowAsksWhileNewUploadsAreOn() = runTest {
        newUploads.value = true
        val seen = needs()
        follows.value = listOf(follow("a"))
        assertEquals(listOf(NotificationNeed.NEW_UPLOADS), seen)
    }

    @Test fun aFollowWithNewUploadsOffDoesNot() = runTest {
        val seen = needs()
        follows.value = listOf(follow("a"))
        assertEquals(emptyList(), seen)
    }

    @Test fun turningABellToAlwaysAsks() = runTest {
        newUploads.value = true
        follows.value = listOf(follow("a", NotifyMode.NEVER))
        val seen = needs()
        follows.value = listOf(follow("a", NotifyMode.ALWAYS))
        assertEquals(listOf(NotificationNeed.NEW_UPLOADS), seen)
    }

    @Test fun aMutedFollowOrAnUnfollowDoesNot() = runTest {
        newUploads.value = true
        follows.value = listOf(follow("a"))
        val seen = needs()
        follows.value = listOf(follow("a"), follow("b", NotifyMode.NEVER))
        follows.value = emptyList()
        assertEquals(emptyList(), seen)
    }

    @Test fun aDownloadAsks() = runTest {
        val seen = needs()
        downloading.value = true
        assertEquals(listOf(NotificationNeed.DOWNLOAD), seen)
    }

    @Test fun keepingTheDeviceSyncingAsks() = runTest {
        val seen = needs()
        keepsSyncing.value = true
        assertEquals(listOf(NotificationNeed.SYNC), seen)
    }

    @Test fun whatWasAskedStaysOnThisDevice() = assertTrue(NotificationAskedPref.deviceOnly)
}
