package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** docs/library.md: following a work, saving it and its notifications are three actions of its page, and none of them changes another. */
@OptIn(ExperimentalTestApi::class)
class FollowAndSaveTest : UiTest() {
    // why: no artwork URLs, so no test outside the App creates Coil's singleton loader before the App's tests set theirs
    private val code = """
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sections: [ { id: "v1", title: "Volume 1", number: 1, entryCount: 1 } ] }; },
  async section() { return { items: [ { id: "c1", type: "comic", title: "Ch 1", url: "https://c.test/1", entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v1", section: 1, number: 1 } } ] }; } };"""

    private val db = testDatabase()

    private fun seededGraph(followed: Boolean, saved: Boolean): TestGraph {
        val lib = testGraph(db)
        val mb = """{"id":"c.ext","name":"C","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["c.test"],"capabilities":["detail"]}"""
        runBlocking {
            lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("c.test"))
            if (followed) db.subscriptions().insertIgnore(listOf(Subscription("c.ext", "m", "Manga", kind = SubscriptionKind.SERIES)))
            if (saved) db.tracked().upsert(TrackedWork("c.ext", "m", ContentType.COMIC, "Manga", status = TrackStatus.PLANNED, addedAtMillis = 1, updatedAtMillis = 1))
        }
        return lib
    }

    private fun ComposeUiTest.open(followed: Boolean = false, saved: Boolean = false) {
        val lib = seededGraph(followed, saved)
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) } }
        waitFor(hasContentDescription("Ch 1", substring = true))
    }

    private fun ComposeUiTest.waitFor(m: SemanticsMatcher) = waitUntilAtLeastOneExists(m, 10_000)
    private fun ComposeUiTest.click(text: String) = onNode(hasText(text) and hasClickAction()).performClick()
    private fun saved() = runBlocking { db.tracked().get("c.ext", "m") }
    private fun followed() = runBlocking { db.subscriptions().get("c.ext", "m") }

    @Test fun savingShowsTheListAndLeavesFollowOffered() = runComposeUiTest(420, 2000) {
        open()
        click("Add to library")
        waitFor(hasTestTag("tracking-dialog"))
        click("Save")
        waitFor(hasText("Plan to read", substring = true) and hasClickAction())
        waitUntilDoesNotExist(hasTestTag("tracking-dialog"), 10_000)
        onNode(hasText("Follow") and hasClickAction()).assertExists()
        assertNull(followed())
    }

    @Test fun followingShowsItAndTheBellAndLeavesAddToLibraryOffered() = runComposeUiTest(420, 2000) {
        open()
        click("Follow")
        waitFor(hasTestTag("subscribe-dialog"))
        onAllNodes(hasText("Follow") and hasClickAction()).onLast().performClick()
        waitFor(hasText("Following") and hasClickAction())
        waitFor(hasContentDescription("Notify about uploads"))
        onNode(hasText("Add to library") and hasClickAction()).assertExists()
        assertNull(saved())
    }

    @Test fun unfollowingAsksAndKeepsTheWorkInTheLibrary() = runComposeUiTest(420, 2000) {
        open(followed = true, saved = true)
        waitFor(hasText("Following") and hasClickAction())
        click("Following")
        waitFor(hasText("Unfollow") and hasClickAction())
        assertNotNull(followed(), "nothing changes before the user confirms")
        click("Unfollow")
        waitFor(hasText("Follow") and hasClickAction())
        assertNotNull(saved())
        onNode(hasText("Plan to read", substring = true) and hasClickAction()).assertExists()
    }

    @Test fun removingFromTheLibraryKeepsFollowing() = runComposeUiTest(420, 2000) {
        open(followed = true, saved = true)
        waitFor(hasText("Plan to read", substring = true) and hasClickAction())
        onNode(hasText("Plan to read", substring = true) and hasClickAction()).performClick()
        waitFor(hasText("Remove from library") and hasClickAction())
        click("Remove from library")
        waitFor(hasText("Remove Manga from your library?"))
        onAllNodes(hasText("Remove from library") and hasClickAction()).onLast().performClick()
        waitFor(hasText("Add to library") and hasClickAction())
        assertNotNull(followed())
        onNode(hasText("Following") and hasClickAction()).assertExists()
    }
}
