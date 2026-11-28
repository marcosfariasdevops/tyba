package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.refresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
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
            db.subscriptions().upsert(Subscription("rss", "daily", "Daily"))
            db.subscriptions().upsert(Subscription("rss", "rare", "Rare"))
            // why: a refresh round stores every gap from the feed, so the daily channel needs real uploads
            db.feed().upsertAll(
                (0 until 4).map {
                    FeedItem("rss", "d$it", "daily", "Daily", ContentType.VIDEO, "Daily upload $it", "d$it", publishedAtMillis = now - it * day, fetchedAtMillis = now)
                } + FeedItem("rss", "r1", "rare", "Rare", ContentType.VIDEO, "Rare upload", "r1", publishedAtMillis = now - day / 2, fetchedAtMillis = now),
            )
            lib.refresh()
        }
        setContent { TestHost(lib) { FeedScreen(lib, onOpenSubscriptions = {}) } }
        // why: the seeded rows arrive from Room's IO dispatcher, which waitForIdle does not track
        waitUntilAtLeastOneExists(hasContentDescription("Daily upload 0", substring = true), 15_000)
        onNode(hasText("Rarely")).performClick()

        // why: the feed query reruns on Room's IO dispatcher, which waitForIdle does not track
        waitUntil(timeoutMillis = 15_000) { onAllNodes(hasContentDescription("Daily upload 0", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Rare upload", substring = true)).assertExists()
    }
}
