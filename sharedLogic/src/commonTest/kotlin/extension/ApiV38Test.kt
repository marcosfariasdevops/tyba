package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.API_VERSION
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ApiV38Test {
    @Test fun minApi() {
        assertEquals("1.39.0", API_VERSION)
        requireLoadable(manifest(minApi = "1.38.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.40.0")) }
    }

    @Test fun variantsDecodeWithTheirSizes() {
        val item = lenientJson.decodeFromString<Item>(
            """{"id":"v","type":"video","title":"T","url":"https://e/v","thumbnailVariants":[{"id":"a","images":[{"url":"https://e/a.jpg","width":1280,"height":720}]},{"id":"b","images":[{"url":"https://e/b.jpg"}],"label":"B"}]}""",
        )
        assertEquals(listOf("a", "b"), item.thumbnailVariants.map { it.id })
        assertEquals(SizedImage("https://e/a.jpg", 1280, 720), item.thumbnailVariants[0].images.single())
        assertEquals("B", item.thumbnailVariants[1].label)
    }

    @Test fun missingVariantsIsEmpty() {
        val item = lenientJson.decodeFromString<Item>("""{"id":"v","type":"video","title":"T","url":"https://e/v"}""")
        assertEquals(emptyList(), item.thumbnailVariants)
    }
}
