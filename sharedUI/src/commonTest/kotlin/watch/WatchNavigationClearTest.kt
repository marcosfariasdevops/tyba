package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.ExperimentalTestApi
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.FakeSessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Participant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class WatchNavigationClearTest : UiTest() {
    @Test
    fun switchingToAPlaybackItemClosesStaleReadersEvenWhenTheItemIsStillLoaded() = runComposeUiTest(1000, 800) {
        val graph = testGraph()
        val player = testPlayerUi(graph)
        val video = PlayItem(RSS_SOURCE, "video", ContentType.VIDEO, "Video", "https://example.org/video.mp4")
        runBlocking { player.controller.play(video) }
        player.reading = PlayItem("comic-source", "chapter-1", ContentType.COMIC, "Chapter", "")
        player.readingStartPage = 3
        player.readingBook = PlayItem("book-source", "book-1", ContentType.BOOK, "Book", "")
        player.readingBookStart = 5
        val session = FakeSessionControl("host") { 1_000L }
        session.state.value = SessionState(
            revision = 1,
            hostId = "host",
            item = video.toWire(),
            participants = listOf(Participant("host", "Host", Readiness.Ready)),
        )
        val notices = Notices(SnackbarHostState(), CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        setContent {
            MaterialTheme {
                WatchNavigation(player, session, notices) { true }
            }
        }
        waitForIdle()
        runOnIdle {
            assertNull(player.reading)
            assertNull(player.readingBook)
            assertTrue(player.expanded)
        }
    }
}
