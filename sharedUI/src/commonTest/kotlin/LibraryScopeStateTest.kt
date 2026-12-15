package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.saveable.SaverScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ScopeChoices
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScopeState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LibraryScopeStateTest {
    private val news = Group(1, "News", 0)
    private val music = Group(2, "Music", 1)
    private val picked = FeedFilter(groupId = 1, categories = setOf("Gaming"))

    @Test fun picksSurviveUntilTheChoicesLoad() {
        val s = LibraryScopeState(picked)
        assertNull(s.choices)
        assertEquals(picked, s.scope.selection)
    }

    @Test fun aGroupNoLongerOfferedDropsForGood() {
        val s = LibraryScopeState(picked)
        s.offer(ScopeChoices(listOf(music), CategoryMode.VIDEO))
        assertNull(s.scope.selection.groupId)
        s.offer(ScopeChoices(listOf(news, music), CategoryMode.VIDEO))
        assertNull(s.scope.selection.groupId)
        assertEquals(setOf("Gaming"), s.scope.selection.categories)
    }

    @Test fun categoryModeOffDropsCategories() {
        val s = LibraryScopeState(picked)
        s.offer(ScopeChoices(listOf(news), CategoryMode.OFF, listOf("Gaming")))
        assertEquals(emptySet(), s.scope.selection.categories)
        assertEquals(1L, s.scope.selection.groupId)
    }

    @Test fun setDropsWhatIsNotOffered() {
        val s = LibraryScopeState()
        s.offer(ScopeChoices(listOf(news)))
        s.set(FeedFilter(groupId = 9))
        assertNull(s.scope.selection.groupId)
    }

    @Test fun setKeepsWhatIsOffered() {
        val s = LibraryScopeState()
        s.offer(ScopeChoices(listOf(news)))
        s.set(FeedFilter(groupId = 1, sources = setOf("a")))
        assertEquals(FeedFilter(groupId = 1, sources = setOf("a")), s.scope.selection)
    }

    @Test fun saverRoundTrip() {
        val s = LibraryScopeState(picked)
        s.offer(ScopeChoices(listOf(news), CategoryMode.VIDEO))
        with(LibraryScopeState.Saver) {
            val back = restore(SaverScope { true }.save(s)!!)!!
            assertEquals(s.scope.selection, back.scope.selection)
            assertNull(back.choices)
        }
    }
}
