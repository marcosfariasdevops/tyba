package io.gitlab.marcosfariasdev.tyba.extensionapi

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** API 2.8.0: an item can be a whole work, such as a film, and its detail says what a page of a work shows. */
class WorkItemApiTest {
    @Test fun everyItemKindRoundTripsAsLowercase() = ItemKind.entries.forEach {
        val wire = Json.encodeToString(ItemKind.serializer(), it)
        assertEquals("\"${it.name.lowercase()}\"", wire)
        assertEquals(it, Json.decodeFromString(ItemKind.serializer(), wire))
    }

    @Test fun aWorkDecodesInAnyCaseAndAnUnknownKindReadsAsMedia() {
        assertEquals(ItemKind.WORK, Json.decodeFromString(ItemKind.serializer(), "\"Work\""))
        assertEquals(ItemKind.MEDIA, Json.decodeFromString(ItemKind.serializer(), "\"collection\""))
    }

    @Test fun aDetailCarriesTheYearAndTheGenresOfItsWork() {
        val film = Item("i", ContentType.VIDEO, "t", "u", kind = ItemKind.WORK)
        val detail = Detail(film, year = 1994, genres = listOf("Drama", "Mystery"))
        assertEquals(detail, Json.decodeFromString(Detail.serializer(), Json.encodeToString(Detail.serializer(), detail)))
    }

    @Test fun aDetailThatSaysNeitherHasNoYearAndNoGenres() {
        val detail = Json.decodeFromString(Detail.serializer(), """{"item":{"id":"i","type":"video","title":"t","url":"u"}}""")
        assertNull(detail.year)
        assertEquals(emptyList(), detail.genres)
    }
}
