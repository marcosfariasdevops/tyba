package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a volume's list shows of its entries once searched, filtered and ordered (docs/library.md). */
class EntryViewTest {
    private fun item(id: String, number: Double?, title: String, language: String? = null, group: String? = null) = Item(id, ContentType.COMIC, title, "https://c.test/$id", entry = EntryRef("m", "Manga", "v1", 1, number), language = language, group = group)

    private val entries = listOf(
        EntryTranslations("1", listOf(item("c1", 1.0, "The Pier", "en", "Night Scans"), item("c1-pt", 1.0, "O Cais", "pt-BR"))),
        EntryTranslations("2", listOf(item("c2", 2.0, "The Lamp", "en"))),
        EntryTranslations("extra", listOf(item("x", null, "Colour pages", "en"))),
        EntryTranslations("10.5", listOf(item("c10", 10.5, "Storm", "ja"))),
    )

    private fun shown(view: EntryView, finished: Set<String> = emptySet(), downloaded: Set<String> = emptySet(), pending: Set<String> = emptySet()) = entries.viewed(view, finished::contains, downloaded::contains, pending::contains)

    private fun keys(view: EntryView, finished: Set<String> = emptySet(), downloaded: Set<String> = emptySet(), pending: Set<String> = emptySet()) = shown(view, finished, downloaded, pending).map { it.key }

    @Test fun nothingAskedShowsEveryEntryAsListed() {
        assertEquals(entries, shown(EntryView()))
        assertFalse(EntryView().changes)
        assertFalse(EntryView(query = "  ").filters)
    }

    @Test fun newestFirstTurnsTheListAroundAndHidesNothing() {
        val view = EntryView(order = EntryOrder.NEWEST_FIRST)
        assertEquals(listOf("10.5", "extra", "2", "1"), keys(view))
        assertTrue(view.changes)
        assertFalse(view.filters)
    }

    @Test fun aSearchFindsATitleInAnyLanguageANumberOrAGroup() {
        assertEquals(listOf("1"), keys(EntryView("cais")))
        assertEquals(listOf("1", "2"), keys(EntryView("the")))
        assertEquals(listOf("10.5"), keys(EntryView("10.5")))
        assertEquals(listOf("1", "10.5"), keys(EntryView("1")))
        assertEquals(listOf("1"), keys(EntryView("night scans")))
        assertEquals(listOf("2"), keys(EntryView(" the  lamp ")))
        assertEquals(emptyList(), keys(EntryView("the storm")))
    }

    @Test fun oneReleaseReadDownloadedOrNewIsEnoughForItsEntry() {
        assertEquals(listOf("2", "extra", "10.5"), keys(EntryView(unfinished = true), finished = setOf("c1-pt")))
        assertEquals(listOf("1"), keys(EntryView(downloaded = true), downloaded = setOf("c1-pt")))
        assertEquals(listOf("1", "2"), keys(EntryView(pending = true), pending = setOf("c1-pt", "c2")))
    }

    @Test fun aLanguageKeepsTheEntriesInItAndOpensThatRelease() {
        val shown = shown(EntryView(language = "pt-br"))
        assertEquals(listOf("1"), shown.map { it.key })
        assertEquals("c1-pt", shown.single().shown.id)
        assertEquals(listOf("c1-pt", "c1"), shown.single().itemIds)
    }

    @Test fun filtersNarrowTogether() {
        assertEquals(listOf("2"), keys(EntryView("the", unfinished = true, language = "en"), finished = setOf("c1")))
    }
}
