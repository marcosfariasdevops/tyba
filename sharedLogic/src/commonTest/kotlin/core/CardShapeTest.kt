package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import kotlin.test.Test
import kotlin.test.assertEquals

class CardShapeTest {
    // why: one row per type, so a new ContentType fails the test until its card shape is decided here
    private val table = mapOf(
        ContentType.VIDEO to (CardShape.LANDSCAPE to CardShape.PORTRAIT),
        ContentType.LIVE to (CardShape.LANDSCAPE to CardShape.PORTRAIT),
        ContentType.PODCAST to (CardShape.SQUARE to CardShape.SQUARE),
        ContentType.MUSIC to (CardShape.SQUARE to CardShape.SQUARE),
        ContentType.COMIC to (CardShape.PORTRAIT to CardShape.PORTRAIT),
        ContentType.BOOK to (CardShape.PORTRAIT to CardShape.PORTRAIT),
        ContentType.AUDIOBOOK to (CardShape.SQUARE to CardShape.SQUARE),
    )

    @Test
    fun everyTypeHasAShapeAsMediaAsSeriesAndAsAWholeWork() {
        assertEquals(ContentType.entries.toSet(), table.keys)
        for ((type, shapes) in table) {
            assertEquals(shapes.first, cardShape(type, ItemKind.MEDIA), "$type as media")
            assertEquals(shapes.second, cardShape(type, ItemKind.SERIES), "$type as series")
            assertEquals(shapes.second, cardShape(type, ItemKind.WORK), "$type as a whole work")
        }
    }

    @Test
    fun aspectIsWidthOverHeight() {
        assertEquals(16f / 9f, CardShape.LANDSCAPE.aspect)
        assertEquals(2f / 3f, CardShape.PORTRAIT.aspect)
        assertEquals(1f, CardShape.SQUARE.aspect)
    }

    @Test
    fun itemsReadTheRuleWithTheirKind() {
        assertEquals(CardShape.PORTRAIT, Item("s", ContentType.VIDEO, "Show", "u", kind = ItemKind.SERIES).cardShape)
        assertEquals(CardShape.SQUARE, PlayItem("src", "s", ContentType.PODCAST, "Show", "u", kind = ItemKind.SERIES).cardShape)
    }

    @Test
    fun kindDefaultsToMedia() {
        assertEquals(CardShape.LANDSCAPE, cardShape(ContentType.VIDEO))
    }
}
