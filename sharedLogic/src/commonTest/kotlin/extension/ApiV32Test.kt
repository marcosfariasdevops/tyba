package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.API_VERSION
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ApiV32Test {
    @Test fun minApi() {
        assertEquals("1.32.0", API_VERSION)
        requireLoadable(manifest(minApi = "1.32.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.33.0")) }
    }

    @Test fun aRecapSegmentDecodes() = runTest {
        val m = manifest(minApi = "1.32.0").copy(capabilities = setOf(Capability.SEGMENTS), segmentSources = listOf("anime"))
        val code = """globalThis.extension = { segments() { return [{ startSeconds: 0, endSeconds: 30, category: "recap" }]; } };"""
        ExtensionRuntime.load(VerifiedExtension(m, code), { error("no http") }, MemoryStore()).use {
            assertEquals(listOf(Segment(0.0, 30.0, SegmentCategory.RECAP)), it.segments("anime", "a", "https://example.org/a"))
        }
    }
}
