package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import kotlin.test.Test
import kotlin.test.assertEquals

class FacetStateTest {
    private val caps = FacetCapabilities(exclude = true)

    @Test fun aSelectionReadsBackAsItWas() {
        val selection = FacetSelection()
            .include(FacetValue(FacetKind.WORK_TAG, "50% | done %7C"), caps)
            .include(FacetValue(FacetKind.MEDIA, "COMICS"), caps)
            .exclude(FacetValue(FacetKind.SOURCE_TAG, "Daily", scope = "a|b"), caps)
            .exclude(FacetValue(FacetKind.WORK_TAG, "Cozy"), caps)
        assertEquals(selection, facetSelectionOf(selection.toLines()))
        assertEquals(FacetSelection(), facetSelectionOf(FacetSelection().toLines()))
    }

    @Test fun aLineOfNoKnownKindIsSkipped() {
        assertEquals(FacetSelection().include(FacetValue(FacetKind.STATUS, "DROPPED"), caps), facetSelectionOf(listOf("I|MOOD|calm|", "I", "I|STATUS|DROPPED|")))
    }
}
