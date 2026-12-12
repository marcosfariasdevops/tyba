package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.installUnsigned
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** docs/library.md: a series' tags are chips that open the source's works under them; plain genres only name themselves. */
@OptIn(ExperimentalTestApi::class)
class TagChipsTest {
    // why: no artwork URLs, so no test outside the App creates Coil's singleton loader before the App's tests set theirs
    private val tagged = """
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://t.test/m", type: "comic", genres: ["Action"], tags: [{ id: "t1", name: "Action" }], sections: [] }; },
  async tagged(tagId, cursor) { return cursor ? { items: [{ id: "w2", type: "comic", title: "Second work", url: "https://t.test/w2", kind: "series" }] }
    : { items: [{ id: "w1", type: "comic", title: "First work", url: "https://t.test/w1", kind: "series" }], nextCursor: "p2" }; } };"""
    private val plain = """
globalThis.extension = { async series(id) { return { id, title: "Manga", url: "https://t.test/m", type: "comic", genres: ["Drama"], sections: [] }; } };"""

    private fun library(code: String): Library {
        val lib = testLibrary()
        val mb = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["detail"]}"""
        runBlocking { lib.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test")) }
        return lib
    }

    @Test fun aSourceThatListsTagsMakesTheirChipsOpenable() = runDesktopComposeUiTest(420, 900) {
        val lib = library(tagged)
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(lib, SeriesRoute("t.ext", "m"), onBack = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Works tagged Action"), 5_000)
        onNodeWithContentDescription("Works tagged Action").assertHasClickAction()
    }

    @Test fun plainGenresAreChipsThatOpenNothing() = runDesktopComposeUiTest(420, 900) {
        val lib = library(plain)
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(lib, SeriesRoute("t.ext", "m"), onBack = {}) } }
        waitUntilAtLeastOneExists(hasText("Drama"), 5_000)
        onNodeWithText("Drama").assertHasNoClickAction()
    }

    @Test fun theTagPageListsTheWorksAndPullsTheNextPage() = runDesktopComposeUiTest(420, 900) {
        val lib = library(tagged)
        setContent { TestHost(lib, shell = testShell()) { TagScreen(lib, TagRoute("t.ext", "t1", "Action"), onBack = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("First work", substring = true), 5_000)
        waitUntilAtLeastOneExists(hasContentDescription("Second work", substring = true), 5_000)
    }
}
