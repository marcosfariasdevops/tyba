package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ReleaseKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Converters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReleaseKindRowsTest {
    @Test fun anUnknownStoredReleaseKindReadsAsTrackAndNullStaysNull() {
        val converters = Converters()
        assertEquals("album", converters.fromReleaseKind(ReleaseKind.ALBUM))
        assertEquals(ReleaseKind.ALBUM, converters.toReleaseKind("ALBUM"))
        assertEquals(ReleaseKind.TRACK, converters.toReleaseKind("mixtape"))
        assertNull(converters.toReleaseKind(null))
    }
}
