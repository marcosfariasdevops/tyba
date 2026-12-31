package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.textDialogWidth
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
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

    /** The gate over the open page: a source that answers with a rating changes what the page's own does, and so does this. */
    private var gate by mutableStateOf(ContentGate())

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

    private fun ComposeUiTest.open(followed: Boolean = false, saved: Boolean = false, gate: ContentGate = ContentGate(), emptyList: String? = null) {
        val lib = seededGraph(followed, saved)
        emptyList?.let { runBlocking { lib.tracking.createList(it) } }
        this@FollowAndSaveTest.gate = gate
        setContent {
            TestHost(lib, shell = testShell()) {
                CompositionLocalProvider(LocalContentGate provides this@FollowAndSaveTest.gate) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) }
            }
        }
        waitFor(if (gate.sfwMode) hasTestTag("detail-follow") else hasContentDescription("Ch 1", substring = true))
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

    @Test fun theEditorOffersAListWithNoWorkInItAndTypingItsNameInAnotherCasePicksIt() = runComposeUiTest(textDialogWidth, 2000) {
        open(emptyList = "Cozy")
        click("Add to library")
        waitFor(hasText("Cozy") and hasClickAction())
        onNode(hasTestTag("tag-field")).performTextInput("cozy")
        onNode(hasTestTag("tag-field")).performImeAction()
        waitFor(hasContentDescription("Remove from the list Cozy"))
        click("Save")
        waitUntilDoesNotExist(hasTestTag("tracking-dialog"), 10_000)
        waitUntil(timeoutMillis = 10_000) { saved() != null }
        assertEquals(listOf("Cozy"), saved()?.tagList)
    }

    @Test fun puttingAWorkInAListSavesItAsPlannedAndFollowsNothing() = runComposeUiTest(textDialogWidth, 2000) {
        open()
        onNode(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("detail-more"))).performClick()
        click("Add to list")
        waitFor(hasTestTag("add-to-list"))
        assertNull(saved(), "opening the dialog saves nothing")
        onNode(hasTestTag("add-to-list-name")).performTextInput("Cozy")
        onNode(hasContentDescription("Create")).performClick()
        waitFor(isToggleable() and hasText("Cozy") and isOn())
        assertEquals(TrackStatus.PLANNED, saved()?.status)
        assertEquals(listOf("Cozy"), saved()?.tagList)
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

    @Test fun theDialogsOfABlurredPageDoNotNameTheWork() = runComposeUiTest(420, 2000) {
        // why: a source for adults, so its unrated work is masked
        open(followed = true, saved = true, gate = ContentGate(sfwMode = true, style = SfwStyle.BLUR, adultSources = setOf("c.ext")))
        val named = hasText("Manga", substring = true) or hasContentDescription("Manga", substring = true)
        fun unnamed() = onAllNodes(named, useUnmergedTree = true).assertCountEquals(0)
        waitFor(hasText("Following") and hasClickAction())
        click("Following")
        waitFor(hasText("Stop following •••••?"))
        unnamed()
        click("Cancel")
        onNode(hasText("Plan to read", substring = true) and hasClickAction()).performClick()
        waitFor(hasTestTag("tracking-dialog"))
        waitFor(hasText("•••••") and hasAnyAncestor(hasTestTag("tracking-dialog")))
        unnamed()
        click("Remove from library")
        waitFor(hasText("Remove ••••• from your library?"))
        unnamed()
    }

    @Test fun aPageThatTurnsOutToBeHiddenTakesItsDialogsWithIt() = runComposeUiTest(420, 2000) {
        val blurs = ContentGate(sfwMode = true, style = SfwStyle.BLUR, adultSources = setOf("c.ext"))
        open(followed = true, saved = true, gate = blurs)
        val named = hasText("Manga", substring = true) or hasContentDescription("Manga", substring = true)
        fun hiddenTakes(dialog: SemanticsMatcher) {
            waitFor(dialog)
            gate = blurs.copy(style = SfwStyle.HIDE)
            waitUntilDoesNotExist(hasTestTag("detail-follow"), 10_000)
            waitUntilDoesNotExist(dialog, 10_000)
            onAllNodes(named, useUnmergedTree = true).assertCountEquals(0)
            gate = blurs
        }
        waitFor(hasText("Following") and hasClickAction())
        click("Following")
        hiddenTakes(hasText("Stop following", substring = true))
        waitFor(hasText("Cancel") and hasClickAction())
        click("Cancel")
        onNode(hasText("Plan to read", substring = true) and hasClickAction()).performClick()
        hiddenTakes(hasTestTag("tracking-dialog"))
    }

    @Test fun theFollowDialogOfABlurredPageDoesNotNameTheWork() = runComposeUiTest(420, 2000) {
        open(gate = ContentGate(sfwMode = true, style = SfwStyle.BLUR, adultSources = setOf("c.ext")))
        waitFor(hasText("Follow") and hasClickAction())
        click("Follow")
        waitFor(hasTestTag("subscribe-dialog"))
        onAllNodes(hasText("Manga", substring = true), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun aBlurredPageDoesNotOfferToLinkTheWork() = runComposeUiTest(420, 2000) {
        open(gate = ContentGate(sfwMode = true, style = SfwStyle.BLUR, adultSources = setOf("c.ext")))
        val more = hasContentDescription("More options") and hasAnyAncestor(hasTestTag("detail-more"))
        waitFor(more)
        onNode(more).performClick()
        waitFor(hasText("Change cover", substring = true))
        onNode(hasText("Add to media link", substring = true)).assertDoesNotExist()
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
