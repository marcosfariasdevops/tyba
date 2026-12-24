package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val PNG_A = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAAAcElEQVR42mNgwAU6q/9TFRMFqG0pSY6hl+VYHUFvyzEcMbIdMFCWwx0x6gASFIPAgDsABgbcAVRzBCUOoIpDqOEAihxCTQeQ5RBaOIAkhwxLB4y8RDgyC6KRWRmNtgeGX7twtFk+eLpmg6JzOkDdcwAms0lpqDCpCwAAAABJRU5ErkJggg=="

class SourcesTest {
    private fun ext(m: Manifest) = InstalledExtension(m.id, "r", m.name, "1", lenientJson.encodeToString(m), "", "sig")
    private val base = Manifest("a.b-c", "Multi", "1", "2.0.0", emptyList(), setOf(Capability.SEARCH, Capability.FEED), audience = Audience.GENERAL, icon = PNG_A)

    @Test fun withoutSourcesOneWholeEntry() {
        assertEquals(listOf(BrowseSource("a.b-c", null, "Multi", PNG_A, base.capabilities)), ext(base).browseSources())
    }

    @Test fun oneEntryPerSourceInheritingCapabilitiesAndIcon() {
        val m = base.copy(
            sources = listOf(
                SourceSpec("videos", "Videos"),
                SourceSpec("live", "Live", icon = PNG_A, capabilities = setOf(Capability.SEARCH)),
                SourceSpec("bad", "Bad", icon = "data:image/png;base64,AAAA"),
            ),
        )
        val s = ext(m).browseSources()
        assertEquals(listOf("a.b-c#videos", "a.b-c#live", "a.b-c#bad"), s.map { it.key })
        assertEquals(listOf(base.capabilities, setOf(Capability.SEARCH), base.capabilities), s.map { it.capabilities })
        assertEquals(listOf("Videos", "Live", "Bad"), s.map { it.name })
        assertEquals(PNG_A, s[2].icon) // a source icon that is not a valid PNG falls back to the manifest's
    }

    @Test fun aSourceSaysItsOwnLanguagesElseTheManifests() {
        assertEquals(emptyList(), ext(base).browseSources().single().languages)
        assertEquals(listOf("en"), ext(base.copy(languages = listOf("en"))).browseSources().single().languages)
        val m = base.copy(languages = listOf("en", "pt"), sources = listOf(SourceSpec("own", "Own", languages = listOf("ja")), SourceSpec("same", "Same")))
        assertEquals(listOf(listOf("ja"), listOf("en", "pt")), ext(m).browseSources().map { it.languages })
    }

    @Test fun keyRoundTrip() {
        assertEquals("a.b-c#live", sourceKey("a.b-c", "live"))
        assertEquals("a.b-c" to "live", parseSourceKey("a.b-c#live"))
        assertEquals("a.b-c" to null, parseSourceKey("a.b-c"))
        assertEquals("a.b-c" to null, parseSourceKey(sourceKey("a.b-c", null)))
    }

    @Test fun brokenManifestIsEmpty() {
        assertEquals(emptyList(), InstalledExtension("x", "r", "X", "1", "{not json", "", "sig").browseSources())
        assertNull(pngDataUriBytes(null))
    }
}
