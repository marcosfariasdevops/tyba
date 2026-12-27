package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/library.md's table: which rule applies on which surface. */
class VisibilityTest {
    private fun item(
        title: String = "fine",
        creatorId: String = "good",
        creatorName: String = "Good",
        type: ContentType = ContentType.VIDEO,
        short: Boolean = false,
    ) = Candidate("src", creatorId, creatorName, title, type, short)

    private enum class Case { TITLE_WORD, CHANNEL_NAME_WORD, CHANNEL_NAME_WORD_NOT_MATCHED, HIDDEN_CHANNEL, HIDDEN_SUBSCRIBED_CHANNEL, SHORT, LIVE }

    private fun candidate(c: Case): Candidate = when (c) {
        Case.TITLE_WORD -> item(title = "A Spoiler here")
        Case.CHANNEL_NAME_WORD -> item(creatorName = "Loud Channel")
        Case.CHANNEL_NAME_WORD_NOT_MATCHED -> item(creatorName = "Quiet Channel")
        Case.HIDDEN_CHANNEL -> item(creatorId = "noisy")
        Case.HIDDEN_SUBSCRIBED_CHANNEL -> item(creatorId = "followed")
        Case.SHORT -> item(short = true)
        Case.LIVE -> item(type = ContentType.LIVE)
    }

    private fun expected(s: Surface, c: Case): Boolean = when (c) {
        Case.TITLE_WORD, Case.CHANNEL_NAME_WORD -> s != Surface.CHANNEL_PAGE && s != Surface.MEDIA_LINK_PAGE
        Case.CHANNEL_NAME_WORD_NOT_MATCHED, Case.HIDDEN_SUBSCRIBED_CHANNEL -> false
        Case.HIDDEN_CHANNEL -> s == Surface.SEARCH || s == Surface.EXPLORE || s == Surface.UP_NEXT
        Case.SHORT, Case.LIVE -> s != Surface.SMART_PLAYLIST && s != Surface.READER
    }

    @Test fun everySurfaceAppliesItsRows() = runBlocking {
        val l = testGraph()
        l.channels.addHiddenWord(HiddenWord("spoiler"))
        l.channels.addHiddenWord(HiddenWord("loud", inChannel = true))
        l.channels.addHiddenWord(HiddenWord("quiet"))
        l.channels.hide(HiddenChannel("src", "noisy", "Noisy"))
        l.channels.hide(HiddenChannel("src", "followed", "Followed"))
        l.db.subscriptions().insertIgnore(listOf(Subscription("src", "followed", "Followed")))
        val d = l.channels.distractions().first()
        val noSwitches = Distractions(words = d.words, channels = d.channels)
        for (s in Surface.entries) {
            for (c in Case.entries) {
                val switches = if (c == Case.SHORT || c == Case.LIVE) d.copy(hideShorts = true, hideLives = true) else noSwitches
                assertEquals(expected(s, c), switches.hides(s, candidate(c)), "$s / $c")
            }
        }
    }

    @Test fun switchesApplyAloneToo() {
        val d = Distractions(hideShorts = true)
        for (s in Surface.entries) {
            assertEquals(s != Surface.SMART_PLAYLIST && s != Surface.READER, d.hides(s, item(short = true)), "$s short")
            assertEquals(false, d.hides(s, item(type = ContentType.LIVE)), "$s live")
        }
    }

    @Test fun onlyWordSurfacesNeedPostSqlFiltering() {
        val none = Distractions(hideShorts = true, channels = setOf(SubKey("src", "noisy")))
        val words = Distractions(words = listOf(HiddenWord("x")))
        for (s in Surface.entries) assertEquals(false, none.filtersAfterSql(s), "$s without words")
        assertEquals(true, words.filtersAfterSql(Surface.FEED))
        assertEquals(false, words.filtersAfterSql(Surface.CHANNEL_PAGE))
    }
}
