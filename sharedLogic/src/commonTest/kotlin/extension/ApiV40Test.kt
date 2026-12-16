package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ApiV40Test {
    @Test fun sourceAudienceOverridesTheManifestAndAnUnspecifiedSourceInheritsIt() {
        val m = manifest().copy(
            audience = Audience.MIXED,
            sources = listOf(
                SourceSpec("general", "General", audience = Audience.GENERAL),
                SourceSpec("adult", "Adult", audience = Audience.ADULT),
                SourceSpec("inherited", "Inherited"),
            ),
        )
        assertEquals(Audience.GENERAL, m.audienceOf("general"))
        assertEquals(Audience.ADULT, m.audienceOf("adult"))
        assertEquals(Audience.MIXED, m.audienceOf("inherited"))
        assertEquals(Audience.MIXED, m.audienceOf(null))
        assertEquals(Audience.MIXED, m.audienceOf("missing"))
    }

    @Test fun browseSourcesCarryMixedAudienceForWholeExtensionsAndDeclaredSources() {
        val m = manifest()
        val whole = installed(m.copy(audience = Audience.MIXED)).browseSources().single()
        val source = installed(m.copy(sources = listOf(SourceSpec("mixed", "Mixed", audience = Audience.MIXED)))).browseSources().single()
        for (entry in listOf(whole, source)) {
            assertEquals(Audience.MIXED, entry.audience)
            assertFalse(entry.adult)
        }
    }

    private fun installed(m: Manifest) = InstalledExtension(m.id, "r", m.name, m.version, lenientJson.encodeToString(m), "", "sig")
}
