package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import androidx.room.useReaderConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val NUL = "\u0000"

// why: both cases of ASCII, accents, the capitals and small letters that fold or upper case into ASCII (İ, ı, ſ, the Kelvin sign), a combining mark,
// other scripts, the GLOB and JSON specials, control characters and NUL, where SQLite's GLOB stops reading a text
private val ATOMS = listOf(
    "a", "b", "e", "i", "k", "o", "s", "A", "E", "I", "K", "S", "1", "2", " ", " ", "é", "É", "ã", "ç", "İ", "ı", "ſ", "\u212A", "ø", "Ω", "ω", "ж", "Ж",
    "\u0301", "—", "🔥", "*", "?", "[", "]", "^", "-", "%", "_", "\"", "\\", "'", ":", "$", ".", "{", "}", "\u0001", "\r", NUL,
)

/** The Feed's text search must find what one GLOB over a row's title, channel and series title, joined, finds. */
class FeedTextSearchTest {
    private fun Random.text(atoms: List<String>, max: Int = 12): String = List(nextInt(max)) { atoms.random(this) }.joinToString("")

    private fun Random.item(n: Int, atoms: List<String>) = FeedItem(
        "a", "i$n", "c", text(atoms), ContentType.VIDEO, text(atoms), "https://x/$n", publishedAtMillis = n.toLong(),
        entry = when (nextInt(3)) {
            0 -> null
            1 -> EntryRef("s", "", number = 1.0)
            else -> EntryRef("s", text(atoms), number = 1.0)
        },
    )

    /** A word to search for: part of a stored text, as written or in another case, or made up. */
    private fun Random.word(items: List<FeedItem>): String {
        val item = items.random(this)
        val text = listOfNotNull(item.title, item.creatorName, item.entry?.seriesTitle).random(this)
        if (text.isEmpty() || nextInt(4) == 0) return text(ATOMS, 4)
        val from = nextInt(text.length)
        val part = text.substring(from, from + 1 + nextInt(minOf(4, text.length - from)))
        return when (nextInt(3)) {
            0 -> part.uppercase()
            1 -> part.lowercase()
            else -> part
        }
    }

    private suspend fun library(): TestGraph = testGraph().also { it.db.subscriptions().insertIgnore(listOf(Subscription("a", "c", "Chan"))) }

    private suspend fun TestGraph.reference(text: String): List<String> = db.useReaderConnection { c ->
        c.usePrepared(
            "SELECT f.itemId FROM feed_items f WHERE NOT EXISTS (SELECT 1 FROM json_each(?1) w WHERE " +
                "(f.title || char(10) || f.creatorName || char(10) || COALESCE(json_extract(f.episode, '$.seriesTitle'), '')) NOT GLOB w.key) " +
                "ORDER BY f.publishedAtMillis DESC, f.source, f.itemId",
        ) { st ->
            st.bindText(1, TextSearch(text).globs())
            buildList { while (st.step()) add(st.getText(0)) }
        }
    }

    private suspend fun TestGraph.assertSame(text: String): Int {
        val expected = reference(text)
        val found = feed.items(FeedFilter(), 1_000, text).first().map { it.itemId }
        assertEquals(expected, found, "text=${text.map { it.code }}")
        return found.size
    }

    @Test fun randomTitlesAndWordsFindWhatOneGlobOverTheJoinedTextsFinds() = runTest {
        val random = Random(2129)
        // why: rows of ASCII alone are matched unlike the others, so both kinds of library are needed
        for (atoms in listOf(ATOMS, ATOMS.filter { atom -> atom.all { it.code in 1..127 } }, ATOMS)) {
            val lib = library()
            val items = List(120) { random.item(it, atoms) }
            lib.db.feed().upsertAll(items)
            var found = 0
            repeat(250) {
                // why: no NUL in a word, where GLOB would end the pattern; nothing types one
                val text = List(1 + random.nextInt(3) / 2) { random.word(items) }.joinToString(" ").replace(NUL, "")
                found += lib.assertSame(text)
            }
            assertTrue(found > 250, "$found")
        }
    }

    @Test fun theTextAfterANulAndEveryLetterOfOtherScriptsMatchAsBefore() = runTest {
        val lib = library()
        fun item(id: String, title: String, channel: String = "Chan", series: String? = null) = FeedItem(
            "a", id, "c", channel, ContentType.VIDEO, title, "https://x/$id", publishedAtMillis = 1, entry = series?.let { EntryRef("s", it, number = 1.0) },
        )
        lib.db.feed().upsertAll(
            listOf(
                item("nul-title", "Moon${NUL}Night", "Daily", "Saga"),
                item("nul-channel", "Sun", "Da${NUL}ily", "Saga"),
                item("ascii", "Engine S Fire", series = "Saga"),
                item("accented", "Ação Mundial"),
                item("russian", "Привет Мир"),
            ),
        )
        for (text in listOf("moon", "night", "daily", "saga", "moon saga", "sun saga", "sun da", "ſ", "ı", "engine", "acao", "привет", "ПРИВЕТ fire", "chan")) lib.assertSame(text)
    }
}
