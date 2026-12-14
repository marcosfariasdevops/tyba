package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.inLanguageOrder
import kotlin.test.Test
import kotlin.test.assertEquals

class TranslationOrderTest {
    private fun row(id: String, language: String?, number: Double? = 1.0) = Item(
        id,
        ContentType.COMIC,
        id,
        "https://example.org/$id",
        language = language,
        entry = number?.let { EntryRef("s", "S", "v1", 1, it) },
    )

    @Test fun eachChapterFollowsTheOrderAndChapterOrderIsKept() {
        val items = listOf(
            row("1ja", "ja"),
            row("1en", "en"),
            row("1pt", "pt-br"),
            row("2ja", "ja", 2.0),
            row("2en", "en", 2.0),
            row("2pt", "pt-br", 2.0),
        )
        assertEquals(listOf("1pt", "1en", "1ja", "2pt", "2en", "2ja"), items.inLanguageOrder(listOf("pt", "en")).map { it.id })
    }

    @Test fun itemsWithoutAnEntryAreUntouched() {
        val items = listOf(row("a", "ja", null), row("b", "en", null), row("c", "pt", null))
        assertEquals(listOf("a", "b", "c"), items.inLanguageOrder(listOf("pt", "en")).map { it.id })
    }

    @Test fun anUnknownOrMissingLanguageGoesLast() {
        val items = listOf(row("x", null), row("k", "ko"), row("e", "en"))
        assertEquals(listOf("e", "x", "k"), items.inLanguageOrder(listOf("en")).map { it.id })
    }
}
