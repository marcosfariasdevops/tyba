package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SegmentsApiTest {
    private val m = manifest().copy(capabilities = setOf(Capability.SEGMENTS), segmentSources = listOf("youtube"))

    @Test fun manifestNeedsSegmentSources() {
        requireLoadable(m)
        assertFailsWith<ExtensionRejected> { requireLoadable(m.copy(segmentSources = emptyList())) }
        assertFailsWith<ExtensionRejected> { requireLoadable(m.copy(minApi = "1.99.0")) }
    }

    @Test fun runtimeCallsSegments() = runTest {
        val code = """globalThis.extension = { segments(source, itemId, url) {
            return [{ startSeconds: 1.5, endSeconds: 9, category: "sponsor" }, { startSeconds: 20, endSeconds: 30, category: source === "youtube" ? "intro" : "outro" }];
        } };"""
        val rt = ExtensionRuntime.load(VerifiedExtension(m, code), { error("no http") }, MemoryStore())
        rt.use {
            assertEquals(
                listOf(Segment(1.5, 9.0, SegmentCategory.SPONSOR), Segment(20.0, 30.0, SegmentCategory.INTRO)),
                it.segments("youtube", "abc", "https://youtube.com/watch?v=abc"),
            )
        }
    }
}
