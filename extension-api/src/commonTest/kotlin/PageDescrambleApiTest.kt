package io.gitlab.marcosfariasdev.tyba.extensionapi

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PageDescrambleApiTest {
    @Test fun legacyPageHasNoDescrambleSpec() {
        val page = Json.decodeFromString(PageImage.serializer(), """{"url":"https://example.org/page.png","width":2,"height":3}""")
        assertEquals(PageImage("https://example.org/page.png", 2, 3), page)
        assertNull(page.descramble)
    }

    @Test fun keyOnlyPageDefaultsToNoTiles() {
        val page = Json.decodeFromString(
            PageImage.serializer(),
            """{"url":"https://example.org/page.png","descramble":{"width":2,"height":3,"xorKey":"a5"}}""",
        )
        assertEquals(PageDescramble(2, 3, xorKey = "a5"), page.descramble)
    }

    @Test fun tilesRoundTripWithTheirJsonFieldNames() {
        val json = """{"url":"https://example.org/page.png","descramble":{"width":3,"height":4,"rects":[{"sx":1,"sy":2,"sw":3,"sh":4,"dx":0,"dy":0}]}}"""
        val spec = PageDescramble(3, 4, listOf(DescrambleRect(1, 2, 3, 4, 0, 0)))
        assertEquals(PageImage("https://example.org/page.png", descramble = spec), Json.decodeFromString(PageImage.serializer(), json))
        assertEquals(json, Json.encodeToString(PageImage.serializer(), PageImage("https://example.org/page.png", descramble = spec)))
    }
}
