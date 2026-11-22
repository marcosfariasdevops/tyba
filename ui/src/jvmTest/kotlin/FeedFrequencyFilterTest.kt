package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.library.FeedViewPanePref
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.refresh
import io.gitlab.marcosfariasdev.tyba.core.library.setDensity
import io.gitlab.marcosfariasdev.tyba.core.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class FeedFrequencyFilterTest {
    @Test fun rarelyChipKeepsOnlyRareChannels() = runComposeUiTest {
        val db = testDatabase()
        val lib = testLibrary(db)
        val now = System.currentTimeMillis()
        val day = 24 * 60 * 60 * 1000L
        runBlocking {
            lib.setDensity(LayoutScreen.FEED, FeedDensity.LIST)
            // why: the test window is two-pane wide; with the View pane beside it the feed bar folds the frequency chips into "+N"
            lib.set(FeedViewPanePref, false)
            db.subscriptions().upsert(Subscription("rss", "daily", "Daily"))
            db.subscriptions().upsert(Subscription("rss", "rare", "Rare"))
            // why: a refresh round stores every gap from the feed, so the daily channel needs real uploads
            db.feed().upsertAll((0 until 4).map {
                FeedItem("rss", "d$it", "daily", "Daily", ContentType.VIDEO, "Daily upload $it", "d$it", publishedAtMillis = now - it * day, fetchedAtMillis = now)
            } + FeedItem("rss", "r1", "rare", "Rare", ContentType.VIDEO, "Rare upload", "r1", publishedAtMillis = now - day / 2, fetchedAtMillis = now))
            lib.refresh()
        }
        setContent { TestHost(lib) { FeedScreen(lib, onOpenSubscriptions = {}) } }
        waitForIdle()
        onNode(hasContentDescription("Daily upload 0", substring = true)).assertExists()
        onNode(hasText("Rarely")).performClick()

        // why: the feed query reruns on Room's IO dispatcher, which waitForIdle does not track
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasContentDescription("Daily upload 0", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Rare upload", substring = true)).assertExists()
    }
}
