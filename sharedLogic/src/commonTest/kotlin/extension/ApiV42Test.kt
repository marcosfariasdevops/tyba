package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaybackHint
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.decodeURLPart
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

// why: the stream's address is what the script read, so the test sees it
private const val BUNDLE = """globalThis.extension = { async streams(id) {
  return { streams: [{ url: "https://example.org/" + encodeURIComponent(JSON.stringify(playback)), kind: "progressive" }] }; } };"""

/** API 2.6.0: the `playback` global tells `streams` what the player will do with its answer. */
class ApiV42Test {
    private val fetcher = KtorFetcher(HttpClient(MockEngine { respond("") }))

    private suspend fun ExtensionRuntime.read(playback: PlaybackHint?): String = streams("x", playback).streams.single().url.substringAfterLast('/').decodeURLPart()

    private fun runtime(block: suspend (ExtensionRuntime) -> Unit) = runTest {
        val manifest = manifest().copy(capabilities = setOf(Capability.STREAMS))
        ExtensionRuntime.load(VerifiedExtension(manifest, BUNDLE), fetcher, MemoryStore(), callTimeoutMillis = 10_000).use { block(it) }
    }

    @Test fun streamsReadsWhatThePlayerWillDo() = runtime { runtime ->
        val hint = PlaybackHint(maxHeight = 720, audioLanguage = "pt-BR", subtitleLanguages = listOf("pt-BR", "en"), failedUrls = listOf("https://example.org/a"))
        assertEquals(
            """{"maxHeight":720,"audioLanguage":"pt-BR","subtitleLanguages":["pt-BR","en"],"failedUrls":["https://example.org/a"]}""",
            runtime.read(hint),
        )
    }

    @Test fun whatThePlayerHasNoWishForIsSaidAsNullOrEmpty() = runtime { runtime ->
        assertEquals("""{"maxHeight":null,"audioLanguage":null,"subtitleLanguages":[],"failedUrls":[]}""", runtime.read(PlaybackHint()))
    }

    @Test fun aCallWithoutAHintReadsNullAlsoAfterOneThatHadIt() = runtime { runtime ->
        runtime.read(PlaybackHint(maxHeight = 720))
        assertEquals("null", runtime.read(null))
    }
}
