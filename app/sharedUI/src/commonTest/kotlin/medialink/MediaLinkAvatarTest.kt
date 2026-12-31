package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentSet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Whose avatar a media link's page shows, and the dialog that picks it. */
@OptIn(ExperimentalTestApi::class, coil3.annotation.ExperimentalCoilApi::class, coil3.annotation.DelicateCoilApi::class)
class MediaLinkAvatarTest : UiTest() {
    private val nightArt = "https://example.org/night.png"
    private val alphaArt = "https://example.org/alpha.png"
    private val night = Subscription("adult", "night", "Night lamps", avatar = nightArt)
    private val alpha = Subscription("rss", "https://h/alpha", "Alpha", avatar = alphaArt)
    private val clips = Subscription("other", "clips", "Alpha clips", avatar = "https://example.org/clips.png")
    private val requested = concurrentSet<String>()

    // why: the fake loader is process-wide and would make every later test in this JVM fail setSingletonImageLoaderFactory
    @AfterTest fun resetLoader() {
        SingletonImageLoader.reset()
    }

    private fun ComposeUiTest.open(gate: ContentGate, first: Subscription, second: Subscription, vararg more: Subscription): Pair<TestGraph, Long> {
        SingletonImageLoader.setUnsafe { context ->
            ImageLoader.Builder(context).components {
                add(
                    Interceptor { chain ->
                        requested += chain.request.data.toString()
                        ErrorResult(null, chain.request, IllegalStateException("captured"))
                    },
                )
            }.build()
        }
        val graph = testGraph()
        val id = runBlocking {
            graph.db.subscriptions().insertIgnore(listOf(first, second) + more)
            graph.mediaLinkRepository.newMediaLink(first.asMember(), second.asMember()).also { made -> more.forEach { graph.mediaLinkRepository.addToMediaLink(made, it.asMember()) } }
        }
        val viewModel = testMediaLinkViewModel(graph, MediaLinkRoute(id))
        setContent {
            TestHost(graph) {
                CompositionLocalProvider(LocalContentGate provides gate) { MediaLinkScreen(MediaLinkRoute(id), {}, onBack = {}, viewModel = remember { viewModel }) }
            }
        }
        waitUntilAtLeastOneExists(hasTestTag("link-tab-member"), 5_000)
        return graph to id
    }

    private fun ComposeUiTest.openDialog() {
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        onNodeWithText("Avatar").performClick()
        waitUntilAtLeastOneExists(hasTestTag("link-avatar"), 5_000)
    }

    private fun shownMember(graph: TestGraph, id: Long): MemberKey? = runBlocking { graph.mediaLinkRepository.mediaLink(id).first()?.avatarMember }

    @Test fun theAvatarPickedInTheDialogIsStoredForTheLink() = runComposeUiTest(420, 1000) {
        val (graph, id) = open(ContentGate(), alpha, clips)
        openDialog()
        onAllNodesWithTag("link-avatar").assertCountEquals(2)
        onAllNodesWithTag("link-avatar")[0].assertIsSelected()
        onAllNodesWithTag("link-avatar")[1].assertIsNotSelected().performClick()
        waitUntil(timeoutMillis = 5_000) { shownMember(graph, id) == clips.memberKey }
        waitForIdle()
        onAllNodesWithTag("link-avatar").assertCountEquals(0)
    }

    @Test fun aHiddenMembersAvatarGivesWayToTheFirstShownOne() = runComposeUiTest(420, 1000) {
        val (graph, id) = open(ContentGate(max = ContentRating.SUGGESTIVE, adultSources = setOf(night.source)), night, alpha, clips)
        assertEquals(night.memberKey, shownMember(graph, id))
        waitUntil(timeoutMillis = 5_000) { alphaArt in requested }
        openDialog()
        onAllNodesWithTag("link-avatar").assertCountEquals(2)
        onAllNodesWithTag("link-avatar")[0].assertIsSelected()
        assertFalse(nightArt in requested)
    }
}
