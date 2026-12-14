package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkScreen
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** docs/ui.md: a page's header is a supporting pane beside its grid from an expanded page width, and the grid's first row below it. */
@OptIn(ExperimentalTestApi::class)
class HeaderPanesTest {
    private fun mediaLink(): Pair<io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library, Long> {
        val db = testDatabase()
        val library = testLibrary(db)
        val id = runBlocking {
            val a = Subscription("rss", "https://h/a", "Alpha")
            val b = Subscription("other", "b", "Alpha too")
            db.subscriptions().upsert(a)
            db.subscriptions().upsert(b)
            library.mediaLinkRepository.newMediaLink(a.asMember(), b.asMember())
        }
        return library to id
    }

    @Test fun onAWideWindowTheMediaLinkHeaderIsASupportingPane() = runDesktopComposeUiTest(1300, 900) {
        val (library, id) = mediaLink()
        setContent { TestHost(library, shell = testShell(rail = true, large = true)) { MediaLinkScreen(library, MediaLinkRoute(id), onBack = {}, viewModel = remember { testMediaLinkViewModel(library, MediaLinkRoute(id)) }) } }
        waitUntilAtLeastOneExists(hasTestTag("link-preference"))
        onNodeWithTag("link-header-pane").assertExists()
        onNodeWithTag("link-main-pane").assertExists()
        onNodeWithTag("link-pane-handle").assertExists()
    }

    @Test fun onACompactWindowTheMediaLinkHeaderIsTheGridsFirstRow() = runDesktopComposeUiTest(400, 800) {
        val (library, id) = mediaLink()
        setContent { TestHost(library, shell = testShell()) { MediaLinkScreen(library, MediaLinkRoute(id), onBack = {}, viewModel = remember { testMediaLinkViewModel(library, MediaLinkRoute(id)) }) } }
        waitUntilAtLeastOneExists(hasTestTag("link-preference"))
        onNodeWithTag("link-header-pane").assertDoesNotExist()
    }
}
