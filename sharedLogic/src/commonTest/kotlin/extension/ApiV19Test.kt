package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApiV19Test {
    @Test fun minApi() {
        requireLoadable(manifest(minApi = "1.19.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.39.0")) }
    }

    @Test fun anItemMarksItselfShort() {
        assertTrue(lenientJson.decodeFromString<Item>("""{"id":"a","type":"video","title":"t","url":"u","short":true}""").short)
        assertFalse(lenientJson.decodeFromString<Item>("""{"id":"a","type":"video","title":"t","url":"u"}""").short)
    }
}
