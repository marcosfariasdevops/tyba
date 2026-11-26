package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.extensionapi.API_VERSION
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ApiV31Test {
    @Test fun minApi() {
        assertEquals("1.31.0", API_VERSION)
        requireLoadable(manifest(minApi = "1.31.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.32.0")) }
    }

    private val code = """
    globalThis.extension = { feeds: () => [
      { id: "trending", title: "Trending", type: "video" },
      { id: "music", title: "Music", type: "MUSIC" },
      { id: "odd", title: "Odd", type: "hologram" },
      { id: "plain", title: "Plain" }
    ] };
    """

    private suspend fun rt(c: String = code) =
        ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.31.0"), c), { error("no http") }, MemoryStore())

    @Test fun aSectionTypeIsReadAndAnUnknownOneIsNotDeclared() = runTest {
        rt().use { r ->
            assertEquals(
                listOf(
                    FeedSection("trending", "Trending", ContentType.VIDEO),
                    FeedSection("music", "Music", ContentType.MUSIC),
                    FeedSection("odd", "Odd", null),
                    FeedSection("plain", "Plain", null),
                ),
                r.feeds(),
            )
        }
    }

    private fun ext(m: Manifest) = InstalledExtension(m.id, "r", m.name, "1", lenientJson.encodeToString(m), "", "sig")
    private val base = Manifest("a.b", "Multi", "1", "1.31.0", emptyList(), setOf(Capability.SEARCH, Capability.FEED))

    @Test fun theManifestAndSourceTypesFillBrowseSource() {
        assertEquals(emptySet(), ext(base).browseSources().single().types)
        assertEquals(setOf(ContentType.MUSIC, ContentType.PODCAST), ext(base.copy(types = listOf(ContentType.MUSIC, ContentType.PODCAST))).browseSources().single().types)
        val m = base.copy(
            types = listOf(ContentType.VIDEO),
            sources = listOf(SourceSpec("v", "Videos"), SourceSpec("c", "Comics", types = listOf(ContentType.COMIC)), SourceSpec("n", "None", types = emptyList())),
        )
        assertEquals(listOf(setOf(ContentType.VIDEO), setOf(ContentType.COMIC), emptySet()), ext(m).browseSources().map { it.types })
    }
}
