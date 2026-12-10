package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.API_VERSION
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.ListeningProgress
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import io.gitlab.marcosfariasdev.tyba.extensionapi.defaultEntryTerm
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiV35Test {
    private fun progressManifest(minApi: String = "1.35.0") = manifest(minApi = minApi).copy(capabilities = setOf(Capability.SEARCH, Capability.PROGRESS))

    private suspend fun rt(code: String, minApi: String = "1.35.0", store: MemoryStore = MemoryStore()) = ExtensionRuntime.load(VerifiedExtension(progressManifest(minApi), code), { error("no http") }, store)

    private val both = """
        globalThis.extension = {
          progress: (id) => store.get(id) === null ? null : JSON.parse(store.get(id)),
          setProgress: (id, partId, positionSeconds, finished) => {
            store.set(id, JSON.stringify({ partId, positionSeconds, updatedAtMillis: 7, finishedPartIds: finished ? [partId] : [] }));
          },
        };
    """

    @Test fun minApi() {
        assertEquals("1.38.0", API_VERSION)
        requireLoadable(manifest(minApi = "1.35.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.39.0")) }
    }

    @Test fun audiobookSerializesAsAudiobook() {
        assertEquals("\"audiobook\"", lenientJson.encodeToString(ContentType.serializer(), ContentType.AUDIOBOOK))
        assertEquals(ContentType.AUDIOBOOK, lenientJson.decodeFromString(ContentType.serializer(), "\"audiobook\""))
    }

    @Test fun theAudiobookTypeNeedsApi135() {
        val withType = manifest(minApi = "1.35.0").copy(types = listOf(ContentType.AUDIOBOOK))
        requireLoadable(withType)
        assertFailsWith<ExtensionRejected> { requireLoadable(withType.copy(minApi = "1.34.0")) }
    }

    @Test fun aSourceTypeAudiobookNeedsApi135() {
        val src = SourceSpec("a", "A", types = listOf(ContentType.AUDIOBOOK))
        requireLoadable(manifest(minApi = "1.35.0").copy(sources = listOf(src)))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.34.0").copy(sources = listOf(src))) }
    }

    @Test fun theProgressCapabilityNeedsApi135() {
        requireLoadable(progressManifest())
        assertFailsWith<ExtensionRejected> { requireLoadable(progressManifest(minApi = "1.34.0")) }
    }

    @Test fun anOlderHostSaysUpdateTheAppForAProgressManifest() {
        val json = lenientJson.encodeToString(progressManifest())
        val e = assertFailsWith<ExtensionRejected> { requireApiOf(json, api = "1.34.0") }
        assertTrue("update the app" in e.message.orEmpty())
    }

    @Test fun narratorsDecodeOnItemAndDetail() {
        val d = lenientJson.decodeFromString(
            Detail.serializer(),
            """{"item":{"id":"b","type":"audiobook","title":"T","url":"u","narrators":["A","B"]},"narrators":["C"],"parts":[{"id":"c1","title":"One","durationSeconds":60}]}""",
        )
        assertEquals(listOf("A", "B"), d.item.narrators)
        assertEquals(listOf("C"), d.narrators)
        assertEquals(60L, d.parts.single().durationSeconds)
        assertEquals(emptyList(), lenientJson.decodeFromString(Item.serializer(), """{"id":"v","type":"video","title":"T","url":"u"}""").narrators)
    }

    @Test fun audiobookEntriesAreChapters() {
        assertEquals(EntryTerm.CHAPTER, ContentType.AUDIOBOOK.defaultEntryTerm())
    }

    @Test fun progressRoundTripsThroughTheSource() = runTest {
        rt(both).use {
            assertTrue(it.hasProgress())
            assertNull(it.progress("b1"))
            it.setProgress("b1", "c2", 12.5, false)
            assertEquals(ListeningProgress("c2", 12.5, 7, emptyList()), it.progress("b1"))
            it.setProgress("b1", "c2", 60.0, true)
            assertEquals(listOf("c2"), it.progress("b1")?.finishedPartIds)
        }
    }

    @Test fun hasProgressNeedsTheCapability() = runTest {
        ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.35.0"), both), { error("no http") }, MemoryStore()).use { assertFalse(it.hasProgress()) }
    }

    @Test fun hasProgressNeedsBothCalls() = runTest {
        rt("""globalThis.extension = { progress: () => null };""").use { assertFalse(it.hasProgress()) }
    }
}
