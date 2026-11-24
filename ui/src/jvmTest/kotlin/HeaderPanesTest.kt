package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.asMember
import io.gitlab.marcosfariasdev.tyba.core.library.newMediaLink
import io.gitlab.marcosfariasdev.tyba.core.library.testDatabase
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** ADR 0059: a page's header is a supporting pane beside its grid from an expanded page width, and the grid's first row below it. */
@OptIn(ExperimentalTestApi::class)
class HeaderPanesTest {
    private fun creator(): Pair<io.gitlab.marcosfariasdev.tyba.core.library.Library, Long> {
        val db = testDatabase()
        val library = testLibrary(db)
        val id = runBlocking {
            val a = Subscription("rss", "https://h/a", "Alpha")
            val b = Subscription("other", "b", "Alpha too")
            db.subscriptions().upsert(a)
            db.subscriptions().upsert(b)
            library.newMediaLink(a.asMember(), b.asMember())
        }
        return library to id
    }

    @Test fun onAWideWindowTheCreatorHeaderIsASupportingPane() = runDesktopComposeUiTest(1300, 900) {
        val (library, id) = creator()
        setContent { TestHost(library, shell = testShell(rail = true, large = true)) { CreatorScreen(library, CreatorRoute(id), onBack = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("creator-preference"))
        onNodeWithTag("creator-header-pane").assertExists()
        onNodeWithTag("creator-main-pane").assertExists()
        onNodeWithTag("creator-pane-handle").assertExists()
    }

    @Test fun onACompactWindowTheCreatorHeaderIsTheGridsFirstRow() = runDesktopComposeUiTest(400, 800) {
        val (library, id) = creator()
        setContent { TestHost(library, shell = testShell()) { CreatorScreen(library, CreatorRoute(id), onBack = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("creator-preference"))
        onNodeWithTag("creator-header-pane").assertDoesNotExist()
    }
}
