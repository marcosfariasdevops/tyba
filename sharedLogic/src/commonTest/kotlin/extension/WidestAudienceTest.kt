package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import kotlin.test.Test
import kotlin.test.assertEquals

class WidestAudienceTest {
    private fun manifest(fields: String): Manifest = lenientJson.decodeFromString("""{"id":"e","name":"E","version":"1.0.0","minApi":"2.0.0","domains":["a.example"],"capabilities":[]$fields}""")

    @Test fun anExtensionWithoutSourcesHasItsOwnAudience() = assertEquals(Audience.MIXED, manifest(""","audience":"mixed"""").widestAudience())

    @Test fun theMostAdultSourceWins() = assertEquals(
        Audience.ADULT,
        manifest(""","audience":"general","sources":[{"id":"a","name":"A","audience":"mixed"},{"id":"b","name":"B","audience":"adult"}]""").widestAudience(),
    )

    @Test fun anInheritingSourceCountsTowardTheWidestAudience() = assertEquals(
        Audience.ADULT,
        manifest(""","audience":"adult","sources":[{"id":"a","name":"A","audience":"general"},{"id":"b","name":"B"}]""").widestAudience(),
    )

    @Test fun sourcesThatOverrideTheManifestDecide() = assertEquals(
        Audience.GENERAL,
        manifest(""","audience":"adult","sources":[{"id":"a","name":"A","audience":"general"}]""").widestAudience(),
    )
}
