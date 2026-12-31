package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import kotlin.test.Test
import kotlin.test.assertEquals

class ContentTypeTest {
    private fun typeOf(wire: String) = lenientJson.decodeFromString<Item>("""{"id":"1","type":"$wire","title":"t","url":"u"}""").type

    @Test fun readsEveryKnownType() {
        assertEquals(ContentType.MUSIC, typeOf("music"))
        assertEquals(ContentType.PODCAST, typeOf("podcast"))
        assertEquals(ContentType.LIVE, typeOf("live"))
        assertEquals(ContentType.VIDEO, typeOf("video"))
        assertEquals(ContentType.BOOK, typeOf("book"))
    }

    @Test fun unknownTypeReadsAsVideo() = assertEquals(ContentType.VIDEO, typeOf("hologram"))

    @Test fun writesLowercase() = ContentType.entries.forEach {
        assertEquals("\"${it.name.lowercase()}\"", lenientJson.encodeToString(ContentType.serializer(), it))
    }
}
