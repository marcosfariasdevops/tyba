package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TrustedLinkDomains
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseResultsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HandleLink
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkedText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TimeLink
import io.gitlab.marcosfariasdev.tyba.sharedui.core.UrlLink
import io.gitlab.marcosfariasdev.tyba.sharedui.core.findLinks
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.host
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_add_to_queue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_open_in_browser
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_play_next
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.link_dont_ask
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.link_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.link_open_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.link_play
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

class FindLinksTest {
    private fun urls(text: String) = findLinks(text, timestamps = false).map { (it as UrlLink).url }

    @Test fun urlsLeaveTrailingPunctuationOut() {
        assertEquals(listOf("https://a.test/x?y=1"), urls("See https://a.test/x?y=1."))
        assertEquals(listOf("https://a.test/wiki/Foo_(bar)"), urls("(https://a.test/wiki/Foo_(bar))"))
        assertEquals(listOf("http://b.test/p", "https://c.test"), urls("http://b.test/p, https://c.test!"))
        assertEquals(listOf("https://a.test/x"), urls("看这里https://a.test/x，好的"))
    }

    @Test fun bareWwwGetsHttps() {
        assertEquals(listOf("https://www.a.test/x"), urls("go to www.a.test/x now"))
        assertEquals(listOf("https://www.a.test"), urls("https://www.a.test"))
        assertEquals(emptyList(), urls("mail me at me@www.a.test or www."))
    }

    @Test fun rangesCoverTheShownText() {
        val text = "Watch https://a.test/v here"
        val l = findLinks(text, false).single()
        assertEquals("https://a.test/v", text.substring(l.start, l.end))
    }

    @Test fun timestampsOnlyWhenAsked() {
        val text = "Intro 0:45, best part 12:03 and 1:02:05; not 16:9, 3:7 or https://a.test/t=1:23"
        assertEquals(emptyList(), findLinks(text, false).filterIsInstance<TimeLink>())
        val times = findLinks(text, true).filterIsInstance<TimeLink>()
        assertEquals(listOf(45L, 723L, 3725L), times.map { it.seconds })
        assertEquals("1:02:05", text.substring(times[2].start, times[2].end))
    }

    @Test fun handlesDetectedAtBoundariesAndExcludedInEmailsAndUrls() {
        fun handles(text: String) = findLinks(text, timestamps = false).filterIsInstance<HandleLink>().map { it.handle }
        assertEquals(listOf("@alice"), handles("@alice hello"))
        assertEquals(listOf("@bob", "@carol.dev"), handles("Thanks (@bob) and \"@carol.dev\"."))
        assertEquals(listOf("@dave"), handles("Check [@dave] at 1:23"))
        assertEquals(emptyList(), handles("mail user@domain.com or foo.bar@example.org"))
        assertEquals(emptyList(), handles("See https://youtube.com/@alice and https://user:pass@host.test/x"))
        assertEquals(emptyList(), handles("bare @ or @. or @a@b.test"))
        assertEquals(emptyList(), handles("https://a.test/x@alice"))
        assertEquals(emptyList(), handles("@alice@example.com"))
        val text = "Shoutout to @linus_tech!"
        val h = findLinks(text, false).filterIsInstance<HandleLink>().single()
        assertEquals("@linus_tech", text.substring(h.start, h.end))
    }
}

@OptIn(ExperimentalTestApi::class)
class LinkedTextTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource, vararg a: Any) = runBlocking { getString(r, *a) }

    private class Uris : UriHandler {
        val opened = mutableListOf<String>()
        override fun openUri(uri: String) {
            opened += uri
        }
    }

    private fun seededGraph(withResolveHandle: Boolean = true): TestGraph {
        val lib = testGraph()
        val handleFn = if (withResolveHandle) {
            """async resolveHandle(handle) { return handle.toLowerCase() === "@alice" ? { kind: "creator", id: "UC_alice" } : null; },"""
        } else {
            ""
        }
        val code = """globalThis.extension = { $handleFn async resolveUrl(url) { const m = /claims\.test\/c\/(\w+)/.exec(url); if (m) return { kind: "creator", id: m[1] }; const v = /claims\.test\/v\/(\w+)/.exec(url); return v ? { kind: "item", id: v[1] } : null; },
          async detail(id) { return { item: { id, type: "video", title: "Video " + id, url: "https://claims.test/v/" + id } }; } };"""
        val mb = """{"id":"c.ext","name":"C","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["claims.test"],"capabilities":["creator","detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("claims.test")) }
        return lib
    }

    // why: the dialog is composed only after LinkResolver answers, which on a cold JVM (the test run alone) takes up to LINK_RESOLVE_MILLIS (3 s) of wall-clock time; waitForIdle does not wait for it (#384)
    private fun ComposeUiTest.awaitText(text: String) = waitUntil(timeoutMillis = 15_000) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.show(
        lib: TestGraph,
        text: String,
        uris: Uris,
        opened: MutableList<ChannelRoute> = mutableListOf(),
        context: LinkContext = LinkContext(null),
        stack: ListStack = ListStack(),
    ) = setContent {
        TestHost(lib, shell = testShell(stack = stack, openChannel = { opened += it })) {
            CompositionLocalProvider(LocalUriHandler provides uris) { LinkedText(text, context, remember { testLinkEvents(lib) }, remember { testItemActions(lib).menuEvents() }, {}) }
        }
    }

    @Test fun aClaimedChannelOpensInTheApp() = runComposeUiTest {
        val opened = mutableListOf<ChannelRoute>()
        val uris = Uris()
        show(seededGraph(), "https://claims.test/c/me", uris, opened)
        onNodeWithText("https://claims.test/c/me").performClick()
        waitUntil(timeoutMillis = 15_000) { opened.isNotEmpty() }
        assertEquals(ChannelRoute("c.ext", "me"), opened.single())
        assertEquals(emptyList(), uris.opened)
    }

    @Test fun aClaimedVideoOpensTheChooser() = runComposeUiTest {
        val uris = Uris()
        show(seededGraph(), "https://claims.test/v/abc", uris)
        onNodeWithText("https://claims.test/v/abc").performClick()
        val play = s(Res.string.link_play, "Video abc")
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithText(play).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription(s(Res.string.feed_add_to_queue)).assertExists()
        onNodeWithContentDescription(s(Res.string.feed_play_next)).assertExists()
        onNodeWithText(s(Res.string.feed_open_in_browser)).assertExists()
        onNodeWithText(play).performClick()
        onNodeWithText(play).assertDoesNotExist()
        assertEquals(emptyList(), uris.opened)
    }

    @Test fun anUnclaimedLinkAsksAndCanTrustTheDomain() = runComposeUiTest {
        val lib = seededGraph()
        val uris = Uris()
        show(lib, "https://www.elsewhere.test/page", uris)
        onNodeWithText("https://www.elsewhere.test/page").performClick()
        awaitText(s(Res.string.link_dont_ask, "elsewhere.test"))
        onNodeWithText(s(Res.string.link_dont_ask, "elsewhere.test")).performClick()
        onNodeWithText(s(Res.string.link_open)).performClick()
        assertEquals(listOf("https://www.elsewhere.test/page"), uris.opened)
        onNodeWithText("https://www.elsewhere.test/page").performClick()
        waitUntil(timeoutMillis = 15_000) { uris.opened.size == 2 }
        onNodeWithText(s(Res.string.link_open_title)).assertDoesNotExist()
    }

    @Test fun cancelOpensNothing() = runComposeUiTest {
        val lib = seededGraph()
        runBlocking { lib.gatekeeper.setLinkDomainTrusted("other.test", true) }
        val uris = Uris()
        show(lib, "https://elsewhere.test/page", uris)
        onNodeWithText("https://elsewhere.test/page").performClick()
        awaitText(s(Res.string.common_cancel))
        onNodeWithText(s(Res.string.common_cancel)).performClick()
        onNodeWithText(s(Res.string.link_open_title)).assertDoesNotExist()
        assertEquals(emptyList(), uris.opened)
    }

    @Test fun aClaimedHandleOpensTheChannel() = runComposeUiTest {
        val opened = mutableListOf<ChannelRoute>()
        val uris = Uris()
        show(seededGraph(), "@alice", uris, opened, context = LinkContext("c.ext"))
        onNodeWithText("@alice").performClick()
        waitUntil(timeoutMillis = 15_000) { opened.isNotEmpty() }
        assertEquals(ChannelRoute("c.ext", "UC_alice"), opened.single())
        assertEquals(emptyList(), uris.opened)
    }

    @Test fun anUnclaimedHandleFallsBackToSourceBrowseSearch() = runComposeUiTest {
        val stack = ListStack()
        val uris = Uris()
        show(seededGraph(), "@unknown", uris, context = LinkContext("c.ext"), stack = stack)
        onNodeWithText("@unknown").performClick()
        waitUntil(timeoutMillis = 15_000) { stack.top is BrowseResultsRoute }
        assertEquals(BrowseResultsRoute("c.ext", "@unknown"), stack.top)
        assertEquals(emptyList(), uris.opened)
    }

    @Test fun aSourceWithoutResolveHandleFallsBackToBrowseSearch() = runComposeUiTest {
        val stack = ListStack()
        val uris = Uris()
        show(seededGraph(withResolveHandle = false), "@alice", uris, context = LinkContext("c.ext"), stack = stack)
        onNodeWithText("@alice").performClick()
        waitUntil(timeoutMillis = 15_000) { stack.top is BrowseResultsRoute }
        assertEquals(BrowseResultsRoute("c.ext", "@alice"), stack.top)
        assertEquals(emptyList(), uris.opened)
    }
}
