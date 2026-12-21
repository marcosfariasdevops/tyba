package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class FacetSelectionTest {
    private val includeCaps = FacetCapabilities()
    private val excludeCaps = FacetCapabilities(exclude = true)
    private val groupCaps = FacetCapabilities(exclude = true, multiInclude = false)

    private val video = FacetValue(FacetKind.MEDIA, "video")
    private val podcast = FacetValue(FacetKind.MEDIA, "podcast")
    private val music = FacetValue(FacetKind.MEDIA, "music")
    private val news = FacetValue(FacetKind.GROUP, "news")
    private val musicGroup = FacetValue(FacetKind.GROUP, "music")
    private val english = FacetValue(FacetKind.LANGUAGE, "en")

    @Test fun unknownIdIsTheExplicitMissingValueConstant() {
        assertEquals("~unknown", UNKNOWN_ID)
    }

    @Test fun sameTextInDifferentFacetsIsNeverTheSameIdentity() {
        assertNotEquals(FacetValue(FacetKind.SOURCE_TAG, "favorites"), FacetValue(FacetKind.WORK_TAG, "favorites"))
        assertNotEquals(FacetValue(FacetKind.MEDIA, "video"), FacetValue(FacetKind.GROUP, "video"))
        assertNotEquals(FacetValue(FacetKind.SOURCE_CATEGORY, "News", "a"), FacetValue(FacetKind.SOURCE_CATEGORY, "News", "b"))
    }

    @Test fun matchingOrsIncludedValuesWithinAKind() {
        val selection = FacetSelection().include(video, includeCaps).include(podcast, includeCaps)
        assertTrue(selection.matches(mapOf(FacetKind.MEDIA to setOf(video))))
        assertTrue(selection.matches(mapOf(FacetKind.MEDIA to setOf(podcast))))
        assertTrue(selection.matches(mapOf(FacetKind.MEDIA to setOf(music, podcast))))
        assertFalse(selection.matches(mapOf(FacetKind.MEDIA to setOf(music))))
    }

    @Test fun matchingAndsIncludedKindsAcrossKinds() {
        val selection = FacetSelection().include(video, includeCaps).include(english, includeCaps)
        assertTrue(selection.matches(mapOf(FacetKind.MEDIA to setOf(video), FacetKind.LANGUAGE to setOf(english))))
        assertFalse(selection.matches(mapOf(FacetKind.MEDIA to setOf(video))))
        assertFalse(selection.matches(mapOf(FacetKind.LANGUAGE to setOf(english))))
    }

    @Test fun emptyConstraintMatchesEverything() {
        assertTrue(FacetSelection().matches(emptyMap()))
        assertTrue(FacetSelection().matches(mapOf(FacetKind.MEDIA to setOf(video), FacetKind.LANGUAGE to setOf(english))))
    }

    @Test fun kindsWithoutIncludedValuesDoNotConstrain() {
        val selection = FacetSelection().include(video, includeCaps)
        assertTrue(selection.matches(mapOf(FacetKind.MEDIA to setOf(video), FacetKind.LANGUAGE to setOf(english))))
        assertTrue(selection.matches(mapOf(FacetKind.MEDIA to setOf(video))))
    }

    @Test fun exclusionWinsOverAnIncludedMatch() {
        val selection = FacetSelection(
            included = mapOf(FacetKind.MEDIA to setOf(video)),
            excluded = mapOf(FacetKind.MEDIA to setOf(podcast)),
        )
        assertFalse(selection.matches(mapOf(FacetKind.MEDIA to setOf(video, podcast))))
        assertTrue(selection.matches(mapOf(FacetKind.MEDIA to setOf(video))))
    }

    @Test fun anExcludedValuePresentInBothSetsStillRejects() {
        val selection = FacetSelection(
            included = mapOf(FacetKind.MEDIA to setOf(video)),
            excluded = mapOf(FacetKind.MEDIA to setOf(video)),
        )
        assertFalse(selection.matches(mapOf(FacetKind.MEDIA to setOf(video))))
    }

    @Test fun aMissingValueNeedsTheExplicitUnknownChoiceForAPositiveConstraint() {
        val unknown = FacetValue(FacetKind.MEDIA, UNKNOWN_ID)
        val videoOnly = FacetSelection().include(video, includeCaps)
        assertFalse(videoOnly.matches(emptyMap()))
        assertFalse(videoOnly.matches(mapOf(FacetKind.MEDIA to emptySet())))
        assertFalse(videoOnly.matches(mapOf(FacetKind.GROUP to setOf(news))))
        assertFalse(videoOnly.matches(mapOf(FacetKind.MEDIA to setOf(unknown))))

        val withUnknown = videoOnly.include(unknown, includeCaps)
        assertTrue(withUnknown.matches(emptyMap()))
        assertTrue(withUnknown.matches(mapOf(FacetKind.MEDIA to emptySet())))
        assertTrue(withUnknown.matches(mapOf(FacetKind.MEDIA to setOf(video))))
        assertFalse(withUnknown.matches(mapOf(FacetKind.MEDIA to setOf(music))))
    }

    @Test fun anExplicitUnknownChoiceMatchesMissingAndUnknownValuesOnly() {
        val unknown = FacetValue(FacetKind.MEDIA, UNKNOWN_ID)
        val selection = FacetSelection().include(unknown, includeCaps)
        assertTrue(selection.matches(emptyMap()))
        assertTrue(selection.matches(mapOf(FacetKind.MEDIA to setOf(unknown))))
        assertFalse(selection.matches(mapOf(FacetKind.MEDIA to setOf(video))))
    }

    @Test fun includeClearsTheSameExcludedValue() {
        val selection = FacetSelection().exclude(video, excludeCaps).exclude(podcast, excludeCaps)
        val included = selection.include(video, includeCaps)
        assertEquals(setOf(video), included.included[FacetKind.MEDIA])
        assertEquals(setOf(podcast), included.excluded[FacetKind.MEDIA])
    }

    @Test fun excludeClearsTheSameIncludedValue() {
        val selection = FacetSelection().include(video, includeCaps).include(podcast, includeCaps)
        val excluded = selection.exclude(video, excludeCaps)
        assertEquals(setOf(podcast), excluded.included[FacetKind.MEDIA])
        assertEquals(setOf(video), excluded.excluded[FacetKind.MEDIA])
    }

    @Test fun aSingleIncludeKindReplacesItsIncludedValue() {
        val selection = FacetSelection().include(news, groupCaps).include(musicGroup, groupCaps)
        assertEquals(setOf(musicGroup), selection.included[FacetKind.GROUP])

        val moved = selection.include(news, groupCaps)
        assertEquals(setOf(news), moved.included[FacetKind.GROUP])
    }

    @Test fun excludeOnAKindThatCannotExcludeIsANoOp() {
        val selection = FacetSelection().include(video, includeCaps)
        assertEquals(selection, selection.exclude(video, FacetCapabilities()))
        assertEquals(FacetSelection(), FacetSelection().exclude(podcast, FacetCapabilities()))
    }

    @Test fun includeOnAKindThatCannotIncludeIsANoOp() {
        val caps = FacetCapabilities(include = false, exclude = true)
        val selection = FacetSelection().exclude(video, caps)
        assertEquals(selection, selection.include(video, caps))
    }

    @Test fun clearValueRemovesItFromIncludedAndExcluded() {
        val selection = FacetSelection(
            included = mapOf(FacetKind.MEDIA to setOf(video, podcast), FacetKind.GROUP to setOf(news)),
            excluded = mapOf(FacetKind.MEDIA to setOf(video, music)),
        )
        val cleared = selection.clear(video)
        assertEquals(setOf(podcast), cleared.included[FacetKind.MEDIA])
        assertEquals(setOf(music), cleared.excluded[FacetKind.MEDIA])
        assertEquals(setOf(news), cleared.included[FacetKind.GROUP])
    }

    @Test fun clearKindRemovesIncludedAndExcludedValuesOfThatKindOnly() {
        val otherGroup = FacetValue(FacetKind.GROUP, "other")
        val selection = FacetSelection(
            included = mapOf(FacetKind.MEDIA to setOf(video), FacetKind.GROUP to setOf(news)),
            excluded = mapOf(FacetKind.MEDIA to setOf(podcast), FacetKind.GROUP to setOf(otherGroup)),
        )
        val cleared = selection.clear(FacetKind.MEDIA)
        assertTrue(cleared.included[FacetKind.MEDIA].orEmpty().isEmpty())
        assertTrue(cleared.excluded[FacetKind.MEDIA].orEmpty().isEmpty())
        assertEquals(setOf(news), cleared.included[FacetKind.GROUP])
        assertEquals(setOf(otherGroup), cleared.excluded[FacetKind.GROUP])
    }

    @Test fun clearAllLeavesNoValues() {
        val selection = FacetSelection()
            .include(video, includeCaps)
            .include(news, groupCaps)
            .exclude(podcast, excludeCaps)
            .exclude(english, excludeCaps)
        val cleared = selection.clearAll()
        assertEquals(FacetSelection(), cleared)
        assertTrue(cleared.included.isEmpty())
        assertTrue(cleared.excluded.isEmpty())
        assertEquals(0, cleared.activeCount)
    }

    @Test fun activeCountCountsEveryIncludedAndExcludedValueOnce() {
        val selection = FacetSelection()
            .include(video, includeCaps)
            .include(video, includeCaps)
            .include(podcast, includeCaps)
            .exclude(news, excludeCaps)
            .exclude(musicGroup, excludeCaps)
        assertEquals(4, selection.activeCount)
        assertEquals(0, FacetSelection().activeCount)
    }
}
