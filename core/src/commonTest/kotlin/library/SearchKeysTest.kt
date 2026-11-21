package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SearchKeysTest {
    @Test fun overridesRoundTrip() = runBlocking<Unit> {
        val l = testLibrary()
        l.set(searchKeyPref("x#live"), normalizeSearchKey(" ZZ "))
        l.set(searchKeyPref("yt.ext"), "a")
        assertEquals(mapOf("x#live" to "zz", "yt.ext" to "a"), l.searchKeyOverrides().first())
        l.set(searchKeyPref("yt.ext"), normalizeSearchKey(" "))
        assertEquals(mapOf("x#live" to "zz"), l.searchKeyOverrides().first())
    }

    private val names = mapOf("yt.ext" to "YouTube", "tw.ext" to "Twitch", "ytm.ext" to "YouTube Music", "pt.ext" to "PeerTube", "pi.ext" to "Piped")

    @Test fun defaultKeys() {
        val k = searchKeys(names, emptyMap())
        assertEquals("yt", k["yt.ext"]); assertEquals("tw", k["tw.ext"]); assertEquals("pe", k["pt.ext"]); assertEquals("pi", k["pi.ext"])
        val m = k.getValue("ytm.ext")
        assertTrue(m.startsWith("yo") && m != "yt")
        assertEquals(k.size, k.values.toSet().size)
        assertNotEquals("pe", searchKeys(names, mapOf("pi.ext" to "pe")).getValue("pt.ext"))
    }

    @Test fun feedKey() {
        val keys = searchKeysWithFeed(names, emptyMap())
        assertEquals("loc", keys[FEED_SEARCH_SOURCE])
        assertEquals("zz", searchKeysWithFeed(names, mapOf(FEED_SEARCH_SOURCE to "zz"))[FEED_SEARCH_SOURCE])
        assertEquals(keys.size, keys.values.toSet().size)
        assertEquals("gta 5", parseFeedSearch("!loc gta 5", "!", keys))
        assertEquals("gta", parseFeedSearch("!LOC  gta ", "!", keys))
        assertEquals("", parseFeedSearch("!loc", "!", keys))
        assertEquals("", parseFeedSearch("!loc ", "!", keys))
        assertEquals("x", parseFeedSearch(":loc x", ":", keys))
        for (t in listOf("!yt gta", "!locgta", "loc gta", ":loc gta", "!zz gta")) assertNull(parseFeedSearch(t, "!", keys), t)
        assertEquals("yt.ext" to "gta", parseSearchKey("!yt gta", "!", keys))
    }

    @Test fun parse() {
        val keys = mapOf("yt.ext" to "yt")
        assertEquals("yt.ext" to "gta", parseSearchKey("!yt gta", "!", keys))
        assertEquals("yt.ext" to "gta", parseSearchKey("!YT gta", "!", keys))
        for (t in listOf("!yt", "!ytgta", "yt gta", ":yt gta", "!zz gta")) assertNull(parseSearchKey(t, "!", keys), t)
    }
}
