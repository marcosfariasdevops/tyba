package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.ui.player.PanelTab
import io.gitlab.marcosfariasdev.tyba.ui.player.cueAt
import io.gitlab.marcosfariasdev.tyba.ui.player.panelTabs
import io.gitlab.marcosfariasdev.tyba.ui.player.searchCues
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TranscriptTest {
    private val cues = listOf(TranscriptCue(0, 1000, "Hello"), TranscriptCue(1000, 2000, "World"), TranscriptCue(5000, 6000, "hello again"))

    @Test fun currentCue() {
        assertEquals(0, cueAt(0, cues))
        assertEquals(1, cueAt(4000, cues))
        assertEquals(2, cueAt(9000, cues))
        assertEquals(-1, cueAt(5, emptyList()))
    }

    @Test fun search() {
        assertEquals(listOf(cues[0], cues[2]), searchCues(cues, " HELLO "))
        assertEquals(cues, searchCues(cues, " "))
    }

    @Test fun tabOnlyWithTranscript() {
        assertFalse(PanelTab.TRANSCRIPT in panelTabs(false, false, true).row)
        val t = panelTabs(false, false, true, transcript = true)
        assertTrue(PanelTab.TRANSCRIPT in t.enabled)
    }
}
