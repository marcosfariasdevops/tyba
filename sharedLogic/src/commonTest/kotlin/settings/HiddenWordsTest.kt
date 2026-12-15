package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenMatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SmartRules
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HiddenWordsTest {
    private fun hides(vararg words: HiddenWord, title: String, channel: String? = null) = HiddenMatcher(words.toList()).matches(title, channel)

    @Test fun aPlainWordMatchesWholeWordsOnly() {
        val w = HiddenWord("cat")
        assertTrue(hides(w, title = "My Cat Video"))
        assertTrue(hides(w, title = "cat, again"))
        assertTrue(hides(w, title = "(CAT)"))
        assertFalse(hides(w, title = "Category five"))
        assertFalse(hides(w, title = "Concatenate"))
        assertFalse(hides(w, title = "cat2"))
    }

    @Test fun aPhraseMatchesAsAWholeAndIgnoresCase() {
        val w = HiddenWord("Big News")
        assertTrue(hides(w, title = "the BIG news today"))
        assertFalse(hides(w, title = "big newsletter"))
        assertFalse(hides(w, title = "big  news"))
    }

    @Test fun diacriticsDoNotMatter() {
        assertTrue(hides(HiddenWord("cafe"), title = "Um Café Bonito"))
        assertTrue(hides(HiddenWord("café"), title = "CAFE"))
        assertTrue(hides(HiddenWord("acao"), title = "Ação!"))
        assertTrue(hides(HiddenWord("cafe"), title = "café decomposed"))
        assertFalse(hides(HiddenWord("cafe"), title = "cafeteria"))
    }

    @Test fun theChannelNameCountsOnlyWhenAsked() {
        assertFalse(hides(HiddenWord("noisy"), title = "A video", channel = "Noisy Channel"))
        assertTrue(hides(HiddenWord("noisy", inChannel = true), title = "A video", channel = "Noisy Channel"))
        assertFalse(hides(HiddenWord("noisy", inChannel = true), title = "A video", channel = null))
    }

    @Test fun aRegexIsSearchedAnywhereAndIgnoresCase() {
        val w = HiddenWord("^\\d+ (reasons|ways)", regex = true)
        assertTrue(hides(w, title = "10 Reasons to hide"))
        assertTrue(hides(w, title = "5 ways"))
        assertFalse(hides(w, title = "Top 10 reasons"))
        assertTrue(hides(HiddenWord("ep\\.?\\s?\\d", regex = true), title = "Show EP 4"))
    }

    @Test fun anInvalidRegexIsRejectedAtEntryTime() = runBlocking {
        val l = testGraph()
        assertFailsWith<IllegalArgumentException> { l.channels.addHiddenWord(HiddenWord("(unclosed", regex = true)) }
        assertFailsWith<IllegalArgumentException> { l.channels.addHiddenWord(HiddenWord("   ")) }
        assertEquals(emptyList(), l.prefs.prefValue(HiddenWordsPref))
        assertFalse(hides(HiddenWord("(unclosed", regex = true), title = "(unclosed"))
    }

    @Test fun entriesAreTrimmedAndDeduplicated() = runBlocking {
        val l = testGraph()
        l.channels.addHiddenWord(HiddenWord("  spoiler "))
        l.channels.addHiddenWord(HiddenWord("spoiler"))
        l.channels.addHiddenWord(HiddenWord("spoiler", inChannel = true))
        assertEquals(listOf(HiddenWord("spoiler"), HiddenWord("spoiler", inChannel = true)), l.prefs.prefValue(HiddenWordsPref))
        l.channels.removeHiddenWord(HiddenWord("spoiler"))
        assertEquals(listOf(HiddenWord("spoiler", inChannel = true)), l.prefs.prefValue(HiddenWordsPref))
    }

    private val items = (1..30).map { i ->
        FeedItem("a", "v$i", "c", "Chan", ContentType.VIDEO, if (i % 3 == 0) "Spoiler $i" else "Plain $i", "u", publishedAtMillis = (100 - i).toLong())
    }

    private suspend fun feedLibrary(): TestGraph = testGraph().also {
        it.db.subscriptions().insertIgnore(listOf(Subscription("a", "c", "Chan")))
        it.db.feed().upsertAll(items)
    }

    @Test fun theFeedLeavesOutHiddenWordsAndStillFillsThePage() = runBlocking {
        val l = feedLibrary()
        l.channels.addHiddenWord(HiddenWord("spoiler"))
        val page = l.feed.items(FeedFilter(), limit = 10).first()
        assertEquals(10, page.size)
        assertTrue(page.none { it.title.startsWith("Spoiler") })
        assertEquals((1..14).filter { it % 3 != 0 }.map { "v$it" }, page.map { it.itemId })
        assertEquals(20, l.feed.items(FeedFilter(), limit = 50).first().size)
    }

    @Test fun theFeedMatchesTheChannelNameOnlyWhenAsked() = runBlocking {
        val l = feedLibrary()
        l.channels.addHiddenWord(HiddenWord("chan"))
        assertEquals(30, l.feed.items(FeedFilter(), limit = 50).first().size)
        l.channels.addHiddenWord(HiddenWord("chan", inChannel = true))
        assertEquals(0, l.feed.items(FeedFilter(), limit = 50).first().size)
    }

    @Test fun removingAWordBringsTheItemsBack() = runBlocking {
        val l = feedLibrary()
        l.channels.addHiddenWord(HiddenWord("spoiler"))
        l.channels.removeHiddenWord(HiddenWord("spoiler"))
        assertEquals(30, l.feed.items(FeedFilter(), limit = 50).first().size)
    }

    @Test fun smartPlaylistsDoNotCollectHiddenItems() = runBlocking {
        val l = feedLibrary()
        l.channels.addHiddenWord(HiddenWord("spoiler"))
        val id = l.playlistRepository.createSmartPlaylist("All", SmartRules())
        l.feedWrites.collectSmart(items)
        assertEquals(20, l.db.playlists().listEntries().count { it.playlistId == id })
    }

    private val related = Detail(
        Item("m", ContentType.VIDEO, "t", "u"),
        related = listOf(
            Item("v", ContentType.VIDEO, "fine", "u", creator = CreatorRef("good", "Good")),
            Item("w", ContentType.VIDEO, "Spoiler inside", "u", creator = CreatorRef("good", "Good")),
            Item("c", ContentType.VIDEO, "other", "u", creator = CreatorRef("noisy", "Noisy")),
        ),
    )

    @Test fun upNextDropsHiddenWordsAndChannels() {
        val d = Distractions(words = listOf(HiddenWord("spoiler")), channels = setOf(SubKey("src", "noisy")))
        assertEquals(listOf("v"), d.upNext(related, "src").items.map { it.id })
        assertEquals(listOf("v", "c"), d.upNext(related, "other").items.map { it.id })
    }

    @Test fun aSubscriptionLiftsAChannelHiding() = runBlocking {
        val l = testGraph()
        l.channels.hide(HiddenChannel("src", "noisy", "Noisy"))
        l.channels.hide(HiddenChannel("src", "noisy", "Noisy again"))
        assertEquals(setOf(SubKey("src", "noisy")), l.channels.distractions().first().channels)
        assertEquals(1, l.prefs.prefValue(HiddenChannelsPref).size)
        l.db.subscriptions().insertIgnore(listOf(Subscription("src", "noisy", "Noisy")))
        assertEquals(emptySet(), l.channels.distractions().first().channels)
        l.channels.unhide(SubKey("src", "noisy"))
        assertEquals(emptyList(), l.prefs.prefValue(HiddenChannelsPref))
    }

    @Test fun browsedItemsFollowTheChannelAndTheWords() {
        val d = Distractions(words = listOf(HiddenWord("x")), channels = setOf(SubKey("src", "noisy")))
        assertTrue(d.hides(Surface.SEARCH, Item("1", ContentType.VIDEO, "fine", "u", creator = CreatorRef("noisy", "N")).candidate("src")))
        assertFalse(d.hides(Surface.SEARCH, Item("1", ContentType.VIDEO, "fine", "u", creator = CreatorRef("noisy", "N")).candidate("elsewhere")))
        assertTrue(d.hides(Surface.SEARCH, Item("1", ContentType.VIDEO, "an x here", "u").candidate("src")))
        assertFalse(d.hides(Surface.SEARCH, Item("1", ContentType.VIDEO, "fine", "u").candidate("src")))
    }

    @Test fun aCatastrophicRegexIsRefusedAndMatchesQuickly() {
        val word = HiddenWord("(a+)+$", regex = true)
        assertFailsWith<IllegalArgumentException> { word.validate() }
        val took = kotlin.time.measureTime { assertFalse(HiddenMatcher(listOf(word)).matches("a".repeat(40) + "!", null)) }
        assertTrue(took.inWholeSeconds < 2)
    }
}
