package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toDownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** The card that stands for several entries of one work (docs/ui.md), and what its menu does to each of them. */
@OptIn(ExperimentalTestApi::class)
class FeedWorkGroupTest : UiTest() {
    @Test fun downloadingAGroupLeavesAStoppedEntryInItsOwnFormat() = runComposeUiTest(900, 900) {
        val lib = testGraph()
        val now = System.currentTimeMillis()
        val episodes = (1..3).map { n ->
            FeedItem(
                "rss", "e$n", "show", "Tidewatch", ContentType.VIDEO, "Episode $n", "e$n", publishedAtMillis = now - (3 - n) * 1_000L, fetchedAtMillis = now,
                entry = EntryRef("show", "Tidewatch", "s1", 1, n.toDouble()),
            )
        }
        runBlocking {
            lib.db.subscriptions().upsert(Subscription("rss", "show", "Tidewatch", kind = SubscriptionKind.SERIES))
            lib.db.feed().upsertAll(episodes)
            lib.db.downloads().upsert(episodes[0].toPlayItem().toDownloadEntry(DownloadKind.MANUAL, audioOnly = true, height = null, nowMillis = 1).copy(status = DownloadStatus.FAILED))
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("3 episodes", substring = true))
        onNodeWithTag("card-thumb", useUnmergedTree = true).performTouchInput { longClick() }
        val download = hasText("Download") and hasClickAction()
        waitUntilAtLeastOneExists(download)
        onNode(download).performScrollTo().performClick()
        val video = hasText("Video") and hasClickAction()
        waitUntilAtLeastOneExists(video)
        onNode(video).performScrollTo().performClick()
        fun rows() = runBlocking { lib.db.downloads().list() }.associate { it.itemId to (it.status to it.audioOnly) }
        waitUntil { rows().size == 3 && rows()["e1"]?.first == DownloadStatus.QUEUED }
        assertEquals(mapOf("e1" to true, "e2" to false, "e3" to false), rows().mapValues { it.value.second })
    }
}
