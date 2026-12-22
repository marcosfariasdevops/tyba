package io.gitlab.marcosfariasdev.tyba.sharedlogic.groups

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import kotlinx.coroutines.flow.first
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryScopeTest {
    private val news = Group(1, "News", 0)
    private val music = Group(2, "Music", 1)
    private val picked = FeedFilter(groupId = 1, types = setOf(ContentType.VIDEO), sources = setOf("a"), categories = setOf("Gaming", "Music"), frequencies = setOf(UploadFrequency.DAILY))

    @Test fun aGroupDeletedWhileSelectedDropsOut() {
        val scope = picked.within(ScopeChoices(listOf(music), CategoryMode.VIDEO))
        assertNull(scope.selection.groupId)
        assertNull(scope.group)
        assertEquals(picked.copy(groupId = null), scope.selection)
        assertEquals(news, picked.within(ScopeChoices(listOf(news, music), CategoryMode.VIDEO)).group)
    }

    @Test fun categoryModeOffDropsEveryCategory() {
        assertEquals(emptySet(), picked.within(ScopeChoices(listOf(news), CategoryMode.OFF, listOf("Gaming"))).selection.categories)
    }

    @Test fun byChannelKeepsOnlyCategoriesStillOffered() {
        val scope = picked.within(ScopeChoices(listOf(news), CategoryMode.CHANNEL, listOf("Gaming", "Sports")))
        assertEquals(setOf("Gaming"), scope.selection.categories)
        assertEquals(listOf("Gaming", "Sports"), scope.categories)
    }

    @Test fun byVideoKeepsEveryPickedCategory() {
        assertEquals(picked.categories, picked.within(ScopeChoices(listOf(news), CategoryMode.VIDEO)).selection.categories)
    }

    @Test fun aRestoredSelectionSurvivesUntilTheChoicesLoad() {
        val scope = picked.within(null)
        assertEquals(picked, scope.selection)
        assertNull(scope.groups)
        assertEquals(emptyList(), scope.categories)
    }

    @Test fun theSeriesTagMovesBetweenIncludedExcludedAndOffBesideTheTypes() {
        val choices = ScopeChoices(listOf(news))
        val scope = FeedFilter(types = setOf(ContentType.COMIC)).within(choices)
        assertEquals(TagState.OFF, scope.tagState(ScopeTag.Series))
        val included = scope.withTag(ScopeTag.Series, TagState.INCLUDED)
        assertEquals(FeedFilter(types = setOf(ContentType.COMIC), series = true), included)
        val excluded = included.within(choices).withTag(ScopeTag.Series, TagState.EXCLUDED)
        assertEquals(FeedFilter(types = setOf(ContentType.COMIC), excludedSeries = true), excluded)
        assertEquals(TagState.EXCLUDED, excluded.within(choices).tagState(ScopeTag.Series))
        assertEquals(FeedFilter(types = setOf(ContentType.COMIC)), excluded.within(choices).withTag(ScopeTag.Series, TagState.OFF))
    }

    @Test fun aTagMovesBetweenIncludedExcludedAndOff() {
        val choices = ScopeChoices(listOf(news, music), CategoryMode.VIDEO, listOf("Gaming"))
        val scope = FeedFilter().within(choices)
        val type = ScopeTag.Type(ContentType.VIDEO)
        assertEquals(TagState.OFF, scope.tagState(type))
        val included = scope.withTag(type, TagState.INCLUDED)
        assertEquals(TagState.INCLUDED, included.within(choices).tagState(type))
        assertEquals(FeedFilter(), included.within(choices).withTag(type, TagState.OFF))
        val excluded = scope.withTag(type, TagState.EXCLUDED).within(choices)
        assertEquals(TagState.EXCLUDED, excluded.tagState(type))
        assertEquals(FeedFilter(excludedTypes = setOf(ContentType.VIDEO)), excluded.selection)
        assertEquals(FeedFilter(), excluded.withTag(type, TagState.OFF))
        assertEquals(setOf(ContentType.VIDEO), included.types)
        assertTrue(excluded.narrowed)
    }

    @Test fun includingAGroupStaysSingleWhileSeveralGroupsCanBeExcluded() {
        val choices = ScopeChoices(listOf(news, music))
        val scope = FeedFilter().within(choices)
        val first = ScopeTag.Group(news.id)
        val second = ScopeTag.Group(music.id)
        assertEquals(FeedFilter(groupId = news.id), scope.withTag(first, TagState.INCLUDED))
        assertEquals(FeedFilter(groupId = music.id), scope.withTag(first, TagState.INCLUDED).within(choices).withTag(second, TagState.INCLUDED))
        val excluded = scope.withTag(first, TagState.EXCLUDED).within(choices).withTag(second, TagState.EXCLUDED)
        assertEquals(FeedFilter(excludedGroups = setOf(news.id, music.id)), excluded)
        assertEquals(FeedFilter(groupId = news.id), scope.withTag(first, TagState.INCLUDED).within(choices).withTag(first, TagState.EXCLUDED).within(choices).withTag(first, TagState.INCLUDED))
        assertEquals(FeedFilter(excludedGroups = setOf(news.id)), scope.withTag(first, TagState.INCLUDED).within(choices).withTag(first, TagState.EXCLUDED))
    }

    @Test fun includingAndExcludingACategoryClearsTheOtherSide() {
        val choices = ScopeChoices(listOf(news), CategoryMode.VIDEO)
        val scope = FeedFilter().within(choices)
        val tag = ScopeTag.Category("Gaming")
        val excluded = scope.withTag(tag, TagState.EXCLUDED)
        assertEquals(FeedFilter(excludedCategories = setOf("Gaming")), excluded)
        val included = excluded.within(choices).withTag(tag, TagState.INCLUDED)
        assertEquals(FeedFilter(categories = setOf("Gaming")), included)
        assertEquals(FeedFilter(), included.within(choices).withTag(tag, TagState.OFF))
    }

    @Test fun deletedGroupsAndHiddenCategoriesDropFromExclusionsToo() {
        val filter = FeedFilter(groupId = news.id, excludedGroups = setOf(news.id, music.id), excludedCategories = setOf("Gaming", "Tech"))
        val scope = filter.within(ScopeChoices(listOf(music), CategoryMode.CHANNEL, listOf("Sports")))
        assertNull(scope.selection.groupId)
        assertEquals(setOf(music.id), scope.selection.excludedGroups)
        assertEquals(emptySet(), scope.selection.excludedCategories)
    }

    @Test fun togglesReturnTheNextSelection() {
        val scope = FeedFilter().within(ScopeChoices(listOf(news)))
        assertFalse(scope.narrowed)
        assertEquals(setOf(ContentType.LIVE), scope.toggleType(ContentType.LIVE).types)
        assertEquals(setOf("b"), scope.toggleSource("b").sources)
        val on = scope.toggleType(ContentType.LIVE).within(ScopeChoices(listOf(news)))
        assertTrue(on.narrowed)
        assertEquals(emptySet(), on.toggleType(ContentType.LIVE).types)
    }

    @Test fun aTypeToggleClearsTheOppositeExclusion() {
        val choices = ScopeChoices(listOf(news, music), CategoryMode.VIDEO, listOf("Gaming"))
        val scope = FeedFilter(
            excludedGroups = setOf(news.id),
            excludedTypes = setOf(ContentType.VIDEO),
            excludedCategories = setOf("Gaming"),
            excludedFrequencies = setOf(UploadFrequency.WEEKLY),
        ).within(choices)
        assertEquals(
            FeedFilter(
                types = setOf(ContentType.VIDEO),
                excludedGroups = setOf(news.id),
                excludedCategories = setOf("Gaming"),
                excludedFrequencies = setOf(UploadFrequency.WEEKLY),
            ),
            scope.toggleType(ContentType.VIDEO),
        )
    }
}
