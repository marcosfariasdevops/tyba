package io.gitlab.marcosfariasdev.tyba.core.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.API_VERSION
import io.gitlab.marcosfariasdev.tyba.extensionapi.normalizedExternalIds
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ApiV27Test {
    @Test fun minApi() {
        assertEquals("1.27.0", API_VERSION)
        requireLoadable(manifest(minApi = "1.27.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.28.0")) }
    }

    private suspend fun rt(c: String) = ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.27.0"), c), { error("no http") }, MemoryStore())

    @Test fun aCreatorAndASeriesWithExternalIdsAreParsedAndNormalized() = runTest {
        val code = """globalThis.extension = {
          creator: (id) => ({ id, name: "C", url: "https://example.org/c", externalIds: { " YouTube ": " UCabc ", mal: "", "": "x", "bad scheme": "1", "a_b": "2", "tmdb": "603" } }),
          series: (id) => ({ id, title: "S", url: "https://example.org/s", externalIds: { MAL: "1", anilist: " 2 " } }) };"""
        rt(code).use { r ->
            assertEquals(mapOf("youtube" to "UCabc", "tmdb" to "603"), r.creator("c").externalIds)
            assertEquals(mapOf("mal" to "1", "anilist" to "2"), r.series("s").externalIds)
        }
    }

    @Test fun anExtensionWithoutExternalIdsGivesAnEmptyMap() = runTest {
        rt("""globalThis.extension = { creator: (id) => ({ id, name: "C", url: "u" }), series: (id) => ({ id, title: "S", url: "u" }) };""").use { r ->
            assertEquals(emptyMap(), r.creator("c").externalIds)
            assertEquals(emptyMap(), r.series("s").externalIds)
        }
    }

    @Test fun normalizationTrimsLowercasesAndDrops() {
        val raw = mapOf(" MAL " to " 5 ", "" to "x", "anilist" to " ", "a b" to "1", "under_score" to "1", "wiki-data" to "Q1", "tvdb" to "81189")
        assertEquals(mapOf("mal" to "5", "wiki-data" to "Q1", "tvdb" to "81189"), raw.normalizedExternalIds())
        assertEquals(emptyMap(), emptyMap<String, String>().normalizedExternalIds())
    }
}
