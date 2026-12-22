package io.gitlab.marcosfariasdev.tyba.sharedlogic.groups

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

    @Test fun savedAndRestoredSelectionIsTheSame() {
        assertEquals(picked, feedFilterOf(picked.saved()))
        assertEquals(FeedFilter(), feedFilterOf(FeedFilter().saved()))
    }

    @Test fun savedFiltersFromBeforeExclusionsReadAsHavingNone() {
        val old = listOf<Any?>(1L, listOf("VIDEO"), listOf("a"), listOf("Gaming", "Music"), listOf("DAILY"))
        assertEquals(picked, feedFilterOf(old))
        val excluded = picked.copy(
            excludedGroups = setOf(1, 2),
            excludedTypes = setOf(ContentType.PODCAST),
            excludedCategories = setOf("Tech"),
            excludedFrequencies = setOf(UploadFrequency.WEEKLY),
        )
        assertEquals(excluded, feedFilterOf(excluded.saved()))
    }

    @Test fun theSeriesPickIsSavedAndMissingFromAnOlderSaveReadsAsOff() {
        for (filter in listOf(picked.copy(series = true), picked.copy(excludedSeries = true))) {
            assertEquals(filter, feedFilterOf(filter.saved()))
            assertEquals(picked, feedFilterOf(filter.saved().take(9)))
        }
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
        val included = scope.tapTag(type)
        assertEquals(TagState.INCLUDED, scope.withTag(type, TagState.INCLUDED).within(choices).tagState(type))
        assertEquals(FeedFilter(), scope.withTag(type, TagState.INCLUDED).within(choices).tapTag(type))
        val excluded = scope.withTag(type, TagState.EXCLUDED).within(choices)
        assertEquals(TagState.EXCLUDED, excluded.tagState(type))
        assertEquals(FeedFilter(excludedTypes = setOf(ContentType.VIDEO)), excluded.selection)
        assertEquals(FeedFilter(), excluded.tapTag(type))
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

    @Test fun clearTagsClearsOnlyGroupAndCategoryPicks() {
        val choices = ScopeChoices(listOf(news, music), CategoryMode.VIDEO, listOf("Gaming", "Music"))
        val filter = FeedFilter(
            groupId = news.id,
            types = setOf(ContentType.VIDEO),
            sources = setOf("a"),
            categories = setOf("Gaming", "Music"),
            frequencies = setOf(UploadFrequency.DAILY),
            excludedGroups = setOf(music.id),
            excludedTypes = setOf(ContentType.PODCAST),
            excludedCategories = setOf("Gaming"),
            excludedFrequencies = setOf(UploadFrequency.WEEKLY),
        )
        val scope = filter.within(choices)
        assertEquals(
            filter.copy(
                groupId = null,
                excludedGroups = emptySet(),
                categories = emptySet(),
                excludedCategories = emptySet(),
            ),
            scope.clearTags(),
        )
    }

    @Test fun togglesReturnTheNextSelection() {
        val scope = FeedFilter().within(ScopeChoices(listOf(news)))
        assertFalse(scope.narrowed)
        assertEquals(FeedFilter(groupId = 1), scope.selectGroup(1))
        assertEquals(setOf(ContentType.LIVE), scope.toggleType(ContentType.LIVE).types)
        assertEquals(setOf("b"), scope.toggleSource("b").sources)
        assertEquals(setOf("Gaming"), scope.toggleCategory("Gaming").categories)
        assertEquals(setOf(UploadFrequency.WEEKLY), scope.toggleFrequency(UploadFrequency.WEEKLY).frequencies)
        val on = scope.toggleType(ContentType.LIVE).within(ScopeChoices(listOf(news)))
        assertTrue(on.narrowed)
        assertEquals(emptySet(), on.toggleType(ContentType.LIVE).types)
    }

    @Test fun includeOnlyTogglesClearTheOppositeExclusion() {
        val choices = ScopeChoices(listOf(news, music), CategoryMode.VIDEO, listOf("Gaming"))
        val scope = FeedFilter(
            excludedGroups = setOf(news.id),
            excludedTypes = setOf(ContentType.VIDEO),
            excludedCategories = setOf("Gaming"),
            excludedFrequencies = setOf(UploadFrequency.WEEKLY),
        ).within(choices)
        assertEquals(
            FeedFilter(
                groupId = news.id,
                excludedTypes = setOf(ContentType.VIDEO),
                excludedCategories = setOf("Gaming"),
                excludedFrequencies = setOf(UploadFrequency.WEEKLY),
            ),
            scope.selectGroup(news.id),
        )
        assertEquals(
            FeedFilter(
                types = setOf(ContentType.VIDEO),
                excludedGroups = setOf(news.id),
                excludedCategories = setOf("Gaming"),
                excludedFrequencies = setOf(UploadFrequency.WEEKLY),
            ),
            scope.toggleType(ContentType.VIDEO),
        )
        assertEquals(
            FeedFilter(
                categories = setOf("Gaming"),
                excludedGroups = setOf(news.id),
                excludedTypes = setOf(ContentType.VIDEO),
                excludedFrequencies = setOf(UploadFrequency.WEEKLY),
            ),
            scope.toggleCategory("Gaming"),
        )
        assertEquals(
            FeedFilter(
                frequencies = setOf(UploadFrequency.WEEKLY),
                excludedGroups = setOf(news.id),
                excludedTypes = setOf(ContentType.VIDEO),
                excludedCategories = setOf("Gaming"),
            ),
            scope.toggleFrequency(UploadFrequency.WEEKLY),
        )
    }

    @Test fun shownNarrowsSubscriptionsByGroupAndCategory() = runBlocking<Unit> {
        val l = testGraph()
        val subs = listOf(Subscription("a", "c1", "One"), Subscription("a", "c2", "Two"), Subscription("b", "c3", "Three"))
        l.db.subscriptions().insertIgnore(subs)
        val id = l.groups.create("g", members = listOf(SubKey("a", "c1"), SubKey("b", "c3")))
        val choices = l.groups.scopeChoices().first()
        val grouped = l.groups.grouped().first()
        val categoriesOf = mapOf(SubKey("a", "c1") to setOf("Gaming"), SubKey("a", "c2") to setOf("Gaming"))
        val all = grouped.subscriptions
        assertEquals(listOf("g"), choices.groups.map { it.name })
        assertEquals(all, FeedFilter().within(choices).shown(all, grouped, categoriesOf))
        assertEquals(listOf("c1", "c3"), FeedFilter(groupId = id).within(choices).shown(all, grouped, categoriesOf).map { it.creatorId }.sorted())
        val byVideo = choices.copy(categoryMode = CategoryMode.VIDEO)
        assertEquals(listOf("c1"), FeedFilter(groupId = id, categories = setOf("Gaming")).within(byVideo).shown(all, grouped, categoriesOf).map { it.creatorId })
        l.groups.delete(id)
        assertEquals(3, FeedFilter(groupId = id).within(l.groups.scopeChoices().first()).shown(all, l.groups.grouped().first(), categoriesOf).size)
    }

    @Test fun shownDropsExcludedGroupsAndCategoriesWithExclusionWinning() = runBlocking<Unit> {
        val l = testGraph()
        val subs = listOf(Subscription("a", "c1", "One"), Subscription("a", "c2", "Two"), Subscription("b", "c3", "Three"))
        l.db.subscriptions().insertIgnore(subs)
        val id = l.groups.create("g", members = listOf(SubKey("a", "c1"), SubKey("b", "c3")))
        val choices = l.groups.scopeChoices().first()
        val byVideo = choices.copy(categoryMode = CategoryMode.VIDEO)
        val grouped = l.groups.grouped().first()
        val categoriesOf = mapOf(SubKey("a", "c1") to setOf("Gaming"), SubKey("a", "c2") to setOf("Gaming"))
        val all = grouped.subscriptions
        assertEquals(listOf("c2"), FeedFilter(excludedGroups = setOf(id)).within(choices).shown(all, grouped, categoriesOf).map { it.creatorId })
        assertEquals(emptyList(), FeedFilter(groupId = id, excludedGroups = setOf(id)).within(choices).shown(all, grouped, categoriesOf))
        assertEquals(listOf("c3"), FeedFilter(excludedCategories = setOf("Gaming")).within(byVideo).shown(all, grouped, categoriesOf).map { it.creatorId })
        assertEquals(emptyList(), FeedFilter(categories = setOf("Gaming"), excludedCategories = setOf("Gaming")).within(byVideo).shown(all, grouped, categoriesOf))
    }
}
