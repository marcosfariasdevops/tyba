package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The colour of a source's tile (docs/ui.md) where it has no icon to take one from. */
class SourceColourTest {
    @Test fun aSourceWithoutAnIconKeepsItsOwnColour() {
        assertEquals(sourceColour(null, "one"), sourceColour(null, "one"))
        assertNotEquals(sourceColour(null, "one"), sourceColour(null, "two"))
    }

    @Test fun anIconThatDoesNotDecodeFallsBackToTheSourcesColour() = assertEquals(sourceColour(null, "one"), sourceColour(byteArrayOf(1, 2, 3), "one"))

    @Test fun whiteTextReadsOnEveryColour() {
        for (key in 0..400) assertTrue(1.05f / (sourceColour(null, "source$key").luminance() + 0.05f) >= 4.5f, "source$key")
    }

    @Test fun theColourIsOpaque() = assertEquals(Color.Black.alpha, sourceColour(null, "one").alpha)
}
