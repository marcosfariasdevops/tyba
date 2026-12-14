package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.EntryTranslations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.byEntry
import kotlin.test.Test
import kotlin.test.assertEquals

class EntryTranslationsTest {
    private fun row(id: String, language: String?, number: Double? = 1.0, section: String = "v1", withEntry: Boolean = true) = Item(
        id,
        ContentType.COMIC,
        id,
        "https://example.org/$id",
        language = language,
        entry = if (withEntry) number?.let { EntryRef("s", "S", section, 1, it) } else null,
    )

    private fun List<EntryTranslations>.ids() = map { e -> e.translations.map { it.id } }

    @Test fun translationsOfAChapterAreOneEntryShownInTheOrder() {
        val items = listOf(
            row("1ja", "ja"),
            row("1en", "en"),
            row("1pt", "pt-br"),
            row("2ja", "ja", 2.0),
            row("2en", "en", 2.0),
            row("2pt", "pt-br", 2.0),
        )
        val entries = items.byEntry(listOf("pt", "en", "ja"))
        assertEquals(listOf(listOf("1pt", "1en", "1ja"), listOf("2pt", "2en", "2ja")), entries.ids())
        assertEquals("1pt", entries[0].shown.id)
    }

    @Test fun translationsNotAdjacentJoinTheFirstPlace() {
        val entries = listOf(row("1ja", "ja"), row("2ja", "ja", 2.0), row("1en", "en")).byEntry(listOf("en", "ja"))
        assertEquals(listOf(listOf("1en", "1ja"), listOf("2ja")), entries.ids())
        assertEquals("1en", entries[0].shown.id)
    }

    @Test fun withNoLanguageInTheOrderTheSourceFirstIsShown() {
        val entries = listOf(row("1ja", "ja"), row("1en", "en")).byEntry(emptyList())
        assertEquals("1ja", entries.single().shown.id)
    }

    @Test fun twoGroupsInOneLanguageKeepTheSourceOrder() {
        val entries = listOf(row("1a", "en"), row("1b", "en"), row("1ja", "ja")).byEntry(listOf("en"))
        assertEquals(listOf("1a", "1b", "1ja"), entries.single().itemIds)
    }

    @Test fun itemsWithoutAnEntryOrNumberStayAlone() {
        val items = listOf(row("a", "en", withEntry = false), row("b", "en", number = null), row("c", "ja", withEntry = false), row("d", "en", number = null))
        assertEquals(listOf(listOf("a"), listOf("b"), listOf("c"), listOf("d")), items.byEntry(listOf("en")).ids())
    }

    @Test fun theSameNumberInTwoSectionsIsTwoEntries() {
        val entries = listOf(row("a", "en", section = "v1"), row("b", "en", section = "v2")).byEntry(listOf("en"))
        assertEquals(2, entries.size)
    }

    @Test fun languagesAreDistinctIgnoringCaseAndSkipNull() {
        val entries = listOf(row("a", "en"), row("b", "EN"), row("c", null), row("d", "ja"), row("e", " ")).byEntry(listOf("en", "ja"))
        assertEquals(listOf("en", "ja"), entries.single().languages)
    }

    @Test fun aDuplicatedIdAppearsOnce() {
        val entries = listOf(row("a", "en"), row("a", "en"), row("b", "ja")).byEntry(listOf("en"))
        assertEquals(listOf("a", "b"), entries.single().itemIds)
    }

    @Test fun keysAreUnique() {
        val entries = listOf(row("a", "en"), row("b", "ja"), row("c", "en", 2.0), row("d", "en", withEntry = false), row("e", "en", section = "v2")).byEntry(listOf("en"))
        assertEquals(entries.size, entries.map { it.key }.toSet().size)
    }
}
