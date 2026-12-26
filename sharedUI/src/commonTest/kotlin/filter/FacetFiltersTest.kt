package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The staged filters of one list (docs/ui.md): the editor's draft, the quick chips, and what the saved state keeps. */
class FacetFiltersTest : UiTest() {
    private val handle = SavedStateHandle()
    private val filters = FacetFilters(handle)
    private val comics = familyFacet(FeedKind.COMICS)
    private val rss = FacetValue(FacetKind.SOURCE, "rss")
    private val daily = FacetValue(FacetKind.GROUP, "1")

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun restored() = FacetFilters(SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null))

    @Test fun anEditNarrowsNothingUntilItIsApplied() {
        filters.toggleEditor()
        filters.edit(rss, Polarity.EXCLUDE)
        assertEquals(FacetSelection(), filters.now.picks)
        assertEquals(setOf(rss), filters.now.draft?.excluded?.get(FacetKind.SOURCE))
        filters.apply()
        assertNull(filters.now.draft)
        assertEquals(setOf(rss), filters.now.picks.excluded[FacetKind.SOURCE])
    }

    @Test fun cancelKeepsThePicksAndResetEmptiesOnlyTheDraft() {
        filters.pickMedia(FeedKind.COMICS)
        filters.toggleEditor()
        filters.reset()
        assertEquals(FacetSelection(), filters.now.draft)
        filters.cancel()
        assertEquals(FeedKind.COMICS, filters.now.picks.quickFamily)
        assertNull(filters.now.draft)
    }

    @Test fun aQuickChipReplacesTheMediaPicksAndKeepsTheOthers() {
        filters.toggleEditor()
        filters.edit(comics, Polarity.EXCLUDE)
        filters.edit(rss, Polarity.INCLUDE)
        filters.apply()
        assertNull(filters.now.picks.quickFamily)
        filters.pickMedia(FeedKind.VIDEOS)
        assertEquals(FeedKind.VIDEOS, filters.now.picks.quickFamily)
        filters.clearApplied()
        assertEquals(FacetSelection().include(familyFacet(FeedKind.VIDEOS), FacetCapabilities(exclude = true)), filters.now.picks)
    }

    @Test fun aQuickChangeBesideTheOpenEditorChangesItsDraftToo() {
        filters.toggleEditor()
        filters.edit(rss, Polarity.INCLUDE)
        filters.pickMedia(FeedKind.COMICS)
        filters.apply()
        assertEquals(FeedKind.COMICS, filters.now.picks.quickFamily)
        assertEquals(setOf(rss), filters.now.picks.included[FacetKind.SOURCE])
        filters.toggleEditor()
        filters.remove(rss)
        assertNull(filters.now.draft?.included?.get(FacetKind.SOURCE))
    }

    @Test fun twoListsOnOneSavedStateKeepTheirPicksApart() {
        val other = FacetFilters(handle, "other")
        filters.pickMedia(FeedKind.COMICS)
        assertEquals(FacetSelection(), other.now.picks)
        other.pickMedia(FeedKind.VIDEOS)
        assertEquals(FeedKind.COMICS, restored().now.picks.quickFamily)
    }

    @Test fun thePicksAndAnOpenEditorAreRestored() {
        filters.pickMedia(FeedKind.COMICS)
        filters.toggleEditor()
        filters.reset()
        assertEquals(filters.now, restored().now)
        assertEquals(FacetSelection(), restored().now.draft)
    }

    @Test fun anotherListStartsWithoutThePicksOfTheLastOne() {
        filters.over("cats")
        filters.pickMedia(FeedKind.COMICS)
        filters.over("cats")
        assertEquals(FeedKind.COMICS, filters.now.picks.quickFamily)
        filters.over("dogs")
        assertEquals(FacetSelection(), filters.now.picks)
    }

    @Test fun aValueThatIsGoneLeavesThePicksAndTheDraft() {
        filters.toggleEditor()
        filters.edit(daily, Polarity.INCLUDE)
        filters.edit(rss, Polarity.INCLUDE)
        filters.apply()
        filters.toggleEditor()
        filters.retain { it != daily }
        assertEquals(mapOf(FacetKind.SOURCE to setOf(rss)), filters.now.picks.included)
        assertEquals(mapOf(FacetKind.SOURCE to setOf(rss)), filters.now.draft?.included)
    }
}
