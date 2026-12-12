package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ApiV22Test {
    @Test fun minApi() {
        requireLoadable(manifest())
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "3.0.0")) }
    }

    @Test fun aCreatorCarriesItsTags() {
        assertEquals(listOf("music", "jazz"), lenientJson.decodeFromString<Creator>("""{"id":"c","name":"C","url":"u","tags":["music","jazz"]}""").tags)
        assertEquals(emptyList(), lenientJson.decodeFromString<Creator>("""{"id":"c","name":"C","url":"u"}""").tags)
    }
}
