package io.gitlab.marcosfariasdev.tyba.extensionapi

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class AudienceApiTest {
    @Test fun apiVersion() {
        assertEquals("2.0.0", API_VERSION)
    }

    @Test fun audiencesRoundTripAsLowercase() {
        val audiences = mapOf(Audience.GENERAL to "general", Audience.MIXED to "mixed", Audience.ADULT to "adult")
        for ((audience, name) in audiences) {
            val encoded = Json.encodeToString(Audience.serializer(), audience)
            assertEquals("\"$name\"", encoded)
            assertEquals(audience, Json.decodeFromString(Audience.serializer(), encoded))
        }
    }

    @Test fun manifestDecodesAudienceAtBothLevelsAndDefaultsOnlyTheSourceToNull() {
        val manifest = Json.decodeFromString<Manifest>(
            """
            {
              "id": "test.ext", "name": "Test", "version": "1.0.0", "minApi": "2.0.0", "domains": ["example.org"], "capabilities": [],
              "audience": "mixed",
              "sources": [{"id": "future", "name": "Future", "audience": "future-value"}, {"id": "plain", "name": "Plain"}]
            }
            """,
        )
        assertEquals(Audience.MIXED, manifest.audience)
        assertEquals(Audience.ADULT, manifest.sources.first().audience)
        assertNull(manifest.sources.last().audience)
    }

    @Test fun aManifestMustDeclareAnAudience() {
        assertFailsWith<SerializationException> {
            Json.decodeFromString<Manifest>(
                """{"id":"test.ext","name":"Test","version":"1.0.0","minApi":"2.0.0","domains":["example.org"],"capabilities":[]}""",
            )
        }
    }

    @Test fun aNonStringAudienceRejectsTheManifest() {
        assertFailsWith<SerializationException> {
            Json.decodeFromString<Manifest>(
                """{"id":"test.ext","name":"Test","version":"1.0.0","minApi":"2.0.0","domains":["example.org"],"capabilities":[],"audience":true}""",
            )
        }
    }
}
