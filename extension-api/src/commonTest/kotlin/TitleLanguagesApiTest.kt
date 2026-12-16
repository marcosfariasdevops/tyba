package io.gitlab.marcosfariasdev.tyba.extensionapi

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TitleLanguagesApiTest {
    @Test fun detailDecodesOriginalAndDisplayedTextMetadata() {
        val detail = Json.decodeFromString(
            Detail.serializer(),
            """{
                "item": {
                    "id": "v", "type": "video", "title": "Translated title", "url": "u", "language": "ja",
                    "originalTitle": "Original title", "originalLanguage": "en-GB", "textLanguage": "pt-BR"
                },
                "description": "Translated description", "originalDescription": "Original description",
                "textLanguages": ["pt-BR", "en", "es-419"]
            }""",
        )
        assertEquals("Translated title", detail.item.title)
        assertEquals("ja", detail.item.language)
        assertEquals("Original title", detail.item.originalTitle)
        assertEquals("en-GB", detail.item.originalLanguage)
        assertEquals("pt-BR", detail.item.textLanguage)
        assertEquals("Translated description", detail.description)
        assertEquals("Original description", detail.originalDescription)
        assertEquals(listOf("pt-BR", "en", "es-419"), detail.textLanguages)
    }

    @Test fun anOlderDetailCanOmitAllTextMetadata() {
        val detail = Json.decodeFromString(Detail.serializer(), """{"item":{"id":"v","type":"video","title":"T","url":"u"}}""")
        assertNull(detail.item.originalTitle)
        assertNull(detail.item.originalLanguage)
        assertNull(detail.item.textLanguage)
        assertNull(detail.originalDescription)
        assertEquals(emptyList(), detail.textLanguages)
    }

    @Test fun localizedTextDecodesWithAndWithoutADescription() {
        val serializer = LocalizedText.serializer()
        assertEquals(LocalizedText("Title", "Description"), Json.decodeFromString(serializer, """{"title":"Title","description":"Description"}"""))
        assertEquals(LocalizedText("Title"), Json.decodeFromString(serializer, """{"title":"Title"}"""))
        assertEquals(LocalizedText("Title"), Json.decodeFromString(serializer, """{"title":"Title","description":null}"""))
    }
}
