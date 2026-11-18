package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SearchKeysTest {
    @Test fun triggerDefaultsAndRoundTrips() = runBlocking<Unit> {
        val l = testLibrary()
        assertEquals("!", l.searchTrigger().first())
        l.setSearchTrigger(":")
        assertEquals(":", l.searchTrigger().first())
        l.setSearchTrigger("!")
        assertNull(l.db.settings().get(SEARCH_TRIGGER_SETTING))
        assertFailsWith<IllegalArgumentException> { l.setSearchTrigger("#") }
    }

    @Test fun overridesRoundTrip() = runBlocking<Unit> {
        val l = testLibrary()
        l.setSearchKey("x#live", " ZZ ")
        l.setSearchKey("yt.ext", "a")
        assertEquals(mapOf("x#live" to "zz", "yt.ext" to "a"), l.searchKeyOverrides().first())
        l.setSearchKey("yt.ext", " ")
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

    @Test fun parse() {
        val keys = mapOf("yt.ext" to "yt")
        assertEquals("yt.ext" to "gta", parseSearchKey("!yt gta", "!", keys))
        assertEquals("yt.ext" to "gta", parseSearchKey("!YT gta", "!", keys))
        for (t in listOf("!yt", "!ytgta", "yt gta", ":yt gta", "!zz gta")) assertNull(parseSearchKey(t, "!", keys), t)
    }
}
