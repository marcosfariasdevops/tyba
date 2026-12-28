package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import kotlin.test.Test
import kotlin.test.assertEquals

private const val SERVER = "server"
private const val SHOWS = "shows"

private fun entry(id: String, number: Double?, section: Int? = null) = WorkEntry(id, section, number)

/** The rows as their place and the item ids of each source, which is all a row is compared by. */
private fun List<EntryRow>.ids(): List<Pair<EntryPlace?, Map<String, List<String>>>> = map { it.place to it.items }

private fun at(number: Double, section: Int? = null) = EntryPlace(section, number)

class MatchEntriesTest {
    @Test
    fun `the same section and number is one row`() {
        val rows = matchEntries(listOf(SourceEntries(SERVER, listOf(entry("a1", 1.0, 1))), SourceEntries(SHOWS, listOf(entry("b1", 1.0, 1)))))

        assertEquals(listOf(at(1.0, 1) to mapOf(SERVER to listOf("a1"), SHOWS to listOf("b1"))), rows.ids())
    }

    @Test
    fun `the same number in another section is another row`() {
        val rows = matchEntries(listOf(SourceEntries(SERVER, listOf(entry("a1", 1.0, 1))), SourceEntries(SHOWS, listOf(entry("b1", 1.0, 2)))))

        assertEquals(listOf(at(1.0, 1) to mapOf(SERVER to listOf("a1")), at(1.0, 2) to mapOf(SHOWS to listOf("b1"))), rows.ids())
    }

    @Test
    fun `rows go by section then number with unnumbered entries last in the order they came`() {
        val server = SourceEntries(SERVER, listOf(entry("x", null), entry("a2", 2.0, 1), entry("y", null, 1)))
        val shows = SourceEntries(SHOWS, listOf(entry("b25", 2.5, 1), entry("b1", 1.0, 1), entry("z", null)))

        val rows = matchEntries(listOf(server, shows))

        assertEquals(
            listOf(
                at(1.0, 1) to mapOf(SHOWS to listOf("b1")),
                at(2.0, 1) to mapOf(SERVER to listOf("a2")),
                at(2.5, 1) to mapOf(SHOWS to listOf("b25")),
                null to mapOf(SERVER to listOf("x")),
                null to mapOf(SERVER to listOf("y")),
                null to mapOf(SHOWS to listOf("z")),
            ),
            rows.ids(),
        )
    }

    @Test
    fun `the releases of one number in a source share its row`() {
        val rows = matchEntries(listOf(SourceEntries(SERVER, listOf(entry("en", 3.0), entry("pt", 3.0)))))

        assertEquals(listOf(at(3.0) to mapOf(SERVER to listOf("en", "pt"))), rows.ids())
    }

    @Test
    fun `an entry with no section joins the only row of its number`() {
        val server = SourceEntries(SERVER, listOf(entry("a11", 11.0, 3)))
        val shows = SourceEntries(SHOWS, listOf(entry("b11", 11.0)))

        val rows = matchEntries(listOf(shows, server))

        assertEquals(listOf(at(11.0, 3) to mapOf(SERVER to listOf("a11"), SHOWS to listOf("b11"))), rows.ids())
    }

    @Test
    fun `an entry with no section stays apart when two sections have its number`() {
        val server = SourceEntries(SERVER, listOf(entry("a1", 1.0, 1), entry("a2", 1.0, 2)))
        val shows = SourceEntries(SHOWS, listOf(entry("b1", 1.0)))

        val rows = matchEntries(listOf(server, shows))

        assertEquals(
            listOf(
                at(1.0, 1) to mapOf(SERVER to listOf("a1")),
                at(1.0, 2) to mapOf(SERVER to listOf("a2")),
                at(1.0) to mapOf(SHOWS to listOf("b1")),
            ),
            rows.ids(),
        )
    }

    @Test
    fun `a chapter with no volume comes after the volumes`() {
        val rows = matchEntries(listOf(SourceEntries(SERVER, listOf(entry("new", 100.0), entry("first", 1.0, 1)))))

        assertEquals(listOf(at(1.0, 1) to mapOf(SERVER to listOf("first")), at(100.0) to mapOf(SERVER to listOf("new"))), rows.ids())
    }

    @Test
    fun `a place set by hand wins over what the source says`() {
        val server = SourceEntries(SERVER, listOf(entry("a", 1.0, 1)))
        val shows = SourceEntries(SHOWS, listOf(entry("special", 7.0)))

        val rows = matchEntries(listOf(server, shows), mapOf(EntryKey(SHOWS, "special") to at(1.0, 1)))

        assertEquals(listOf(at(1.0, 1) to mapOf(SERVER to listOf("a"), SHOWS to listOf("special"))), rows.ids())
    }

    @Test
    fun `an entry set apart by hand has a row of its own`() {
        val server = SourceEntries(SERVER, listOf(entry("a", 1.0, 1)))
        val shows = SourceEntries(SHOWS, listOf(entry("b", 1.0, 1)))

        val rows = matchEntries(listOf(server, shows), mapOf(EntryKey(SHOWS, "b") to EntryPlace(null, null)))

        assertEquals(listOf(at(1.0, 1) to mapOf(SERVER to listOf("a")), null to mapOf(SHOWS to listOf("b"))), rows.ids())
    }
}
