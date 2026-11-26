package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ApiV20Test {
    @Test fun minApi() {
        requireLoadable(manifest(minApi = "1.20.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.32.0")) }
    }

    private suspend fun rt(code: String) =
        ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.20.0"), code), { error("no http") }, MemoryStore())

    @Test fun suggestionsComeBackInOrder() = runTest {
        rt("globalThis.extension = { suggestions: (q) => [q + \" one\", q + \" two\"] };").use {
            assertEquals(listOf("cat one", "cat two"), it.suggestions("cat"))
        }
    }

    @Test fun anExtensionWithoutItSuggestsNothing() = runTest {
        rt("globalThis.extension = { search: () => ({ items: [] }) };").use { assertEquals(emptyList(), it.suggestions("cat")) }
    }
}
