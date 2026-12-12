package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class ApiV40Test {
    @Test fun audienceNeedsApiV40AtEitherLevel() {
        val old = manifest(minApi = "1.39.0")
        val manifests = listOf(
            old.copy(audience = Audience.MIXED),
            old.copy(sources = listOf(SourceSpec("mixed", "Mixed", audience = Audience.MIXED))),
        )
        for (m in manifests) {
            val rejection = assertFailsWith<ExtensionRejected> { requireLoadable(m) }
            assertEquals("${m.id} sets audience but targets API 1.39.0; audience needs 1.40.0", rejection.message)
            requireLoadable(m.copy(minApi = "1.40.0"))
        }
    }

    @Test fun audienceTakesPrecedenceWithinEachLevelAndSourcesTakePrecedenceOverTheManifest() {
        val m = manifest(minApi = "1.40.0").copy(
            audience = Audience.MIXED,
            nsfw = true,
            sources = listOf(
                SourceSpec("declared", "Declared", nsfw = false, audience = Audience.ADULT),
                SourceSpec("general", "General", nsfw = false),
                SourceSpec("adult", "Adult", nsfw = true),
                SourceSpec("inherited", "Inherited"),
            ),
        )
        assertEquals(Audience.ADULT, m.audienceOf("declared"))
        assertEquals(Audience.GENERAL, m.audienceOf("general"))
        assertEquals(Audience.ADULT, m.audienceOf("adult"))
        assertEquals(Audience.MIXED, m.audienceOf("inherited"))
        assertEquals(Audience.MIXED, m.audienceOf(null))
        assertEquals(Audience.MIXED, m.audienceOf("missing"))
        assertEquals(Audience.ADULT, m.copy(audience = null).audienceOf("inherited"))
        assertEquals(Audience.GENERAL, m.copy(audience = null, nsfw = false).audienceOf(null))
    }

    @Test fun browseSourcesCarryMixedAudienceForWholeExtensionsAndDeclaredSources() {
        val m = manifest(minApi = "1.40.0")
        val whole = installed(m.copy(audience = Audience.MIXED)).browseSources().single()
        val source = installed(m.copy(sources = listOf(SourceSpec("mixed", "Mixed", audience = Audience.MIXED)))).browseSources().single()
        for (entry in listOf(whole, source)) {
            assertEquals(Audience.MIXED, entry.audience)
            assertFalse(entry.adult)
        }
    }

    private fun installed(m: Manifest) = InstalledExtension(m.id, "r", m.name, m.version, lenientJson.encodeToString(m), "", "sig")
}
