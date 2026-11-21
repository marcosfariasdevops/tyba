package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.searchKeysWithFeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals

class FeedSearchKeyTest {
    private val keys = searchKeysWithFeed(mapOf("yt.ext" to "YouTube"), emptyMap())
    private val session = BrowseSession(testLibrary(), CoroutineScope(Dispatchers.Unconfined))
    private var feedOpened = 0
    private val searched = mutableListOf<String>()

    private fun submit(text: String) = session.submitText(text, "!", keys, { feedOpened++ }, { searched += it })

    @Test fun locSubmitOpensTheFeedWithTheTerm() {
        submit("!loc gta 5")
        assertEquals(1, feedOpened)
        assertEquals("gta 5", session.feedQuery)
        assertEquals(emptyList(), searched)
        assertEquals("!loc gta 5", session.query)
    }

    @Test fun anotherSubmitIsABrowseSearch() {
        submit("!yt gta")
        submit("gta")
        assertEquals(0, feedOpened)
        assertEquals("", session.feedQuery)
        assertEquals(listOf("!yt gta", "gta"), searched)
    }

    @Test fun clearingDropsTheTermAndTheFieldText() {
        submit("!loc gta")
        session.clearFeedSearch()
        assertEquals("", session.feedQuery)
        assertEquals("", session.query)
    }

    @Test fun theFeedButtonPrefillsTheKeyAndAsksForFocus() {
        session.startFeedSearch("!", keys, focus = true)
        assertEquals("!loc ", session.query)
        assertEquals(1, session.focusTick)
        session.startFeedSearch(":", keys, focus = false)
        assertEquals(":loc ", session.query)
        assertEquals(1, session.focusTick)
    }

    @Test fun typingTheFeedKeyKeepsTheText() {
        assertEquals("!loc gta", session.onType("!loc gta", "!", keys, listOf("yt.ext", "b.ext")))
        assertEquals("!loc gta", session.query)
    }
}
