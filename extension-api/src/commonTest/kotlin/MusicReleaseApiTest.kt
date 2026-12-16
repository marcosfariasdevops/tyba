package io.gitlab.marcosfariasdev.tyba.extensionapi

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MusicReleaseApiTest {
    private val json = Json

    @Test fun everyReleaseKindRoundTripsAsLowercase() = ReleaseKind.entries.forEach {
        val wire = json.encodeToString(ReleaseKind.serializer(), it)
        assertEquals("\"${it.name.lowercase()}\"", wire)
        assertEquals(it, json.decodeFromString(ReleaseKind.serializer(), wire))
    }

    @Test fun aReleaseKindDecodesInAnyCaseAndAnUnknownOneReadsAsTrack() {
        assertEquals(ReleaseKind.ALBUM, json.decodeFromString(ReleaseKind.serializer(), "\"album\""))
        assertEquals(ReleaseKind.EP, json.decodeFromString(ReleaseKind.serializer(), "\"EP\""))
        assertEquals(ReleaseKind.SINGLE, json.decodeFromString(ReleaseKind.serializer(), "\"Single\""))
        assertEquals(ReleaseKind.TRACK, json.decodeFromString(ReleaseKind.serializer(), "\"track\""))
        assertEquals(ReleaseKind.TRACK, json.decodeFromString(ReleaseKind.serializer(), "\"mixtape\""))
    }

    @Test fun anItemReleaseKindIsOptionalAndWritesLowercase() {
        val album = Item("i", ContentType.MUSIC, "t", "u", releaseKind = ReleaseKind.ALBUM)
        assertTrue("\"releaseKind\":\"album\"" in json.encodeToString(Item.serializer(), album))
        assertEquals(album, json.decodeFromString(Item.serializer(), json.encodeToString(Item.serializer(), album)))
        assertNull(json.decodeFromString(Item.serializer(), """{"id":"i","type":"music","title":"t","url":"u"}""").releaseKind)
        assertNull(json.decodeFromString(Item.serializer(), """{"id":"i","type":"music","title":"t","url":"u","releaseKind":null}""").releaseKind)
    }
}
