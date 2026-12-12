package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IndexAudienceTest {
    private fun entry(id: String, audience: String? = null): String {
        val field = audience?.let { ""","audience":$it""" }.orEmpty()
        return """{"id":"$id","name":"E","version":"1.0.0","manifest":"m","bundle":"b","signature":"s"$field}"""
    }

    private fun index(vararg entries: String): RepoIndex = parseIndex("""{"publicKey":"k","extensions":[${entries.joinToString()}]}""")

    @Test fun mixedAudienceIsReadFromTheIndex() = assertEquals(Audience.MIXED, index(entry("mixed", """"mixed"""")).extensions.single().audience)

    @Test fun missingAudienceIsNull() = assertNull(index(entry("legacy")).extensions.single().audience)

    @Test fun unknownAudienceStringIsAdult() = assertEquals(Audience.ADULT, index(entry("unknown", """"future"""")).extensions.single().audience)

    @Test fun nonStringAudiencesDoNotBreakTheIndex() {
        val parsed = index(
            entry("number", "1"),
            entry("boolean", "true"),
            entry("array", "[]"),
            entry("object", "{}"),
            entry("null", "null"),
            entry("mixed", """"mixed""""),
        )
        assertEquals(listOf(null, null, null, null, null, Audience.MIXED), parsed.extensions.map { it.audience })
    }
}
