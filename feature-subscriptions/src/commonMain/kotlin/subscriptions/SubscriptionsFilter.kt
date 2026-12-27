package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_media_links
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_failed_badge
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.families
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.frequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.ScopeChoices
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SubscriptionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.facetName
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.familyFacet
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.label
import org.jetbrains.compose.resources.stringResource

/** What the Status filter of Subscriptions tells apart: a row that is a media link, and one with a channel whose last update failed. */
enum class SubscriptionState { LINKED, FAILED }

/** The value of the Status filter for [state]. */
fun stateFacet(state: SubscriptionState): FacetValue = FacetValue(FacetKind.STATUS, state.name)

/** The value of the Groups filter for the group [id]. */
fun groupFacet(id: Long): FacetValue = FacetValue(FacetKind.GROUP, id.toString())

/** What the filters of Subscriptions know a row by, from what the library says of its channels: the groups and categories of [choices] and the media [families] each is in. */
internal class SubscriptionFacets(grouped: GroupedSubscriptions, private val categoriesOf: Map<SubKey, Set<String>>, private val choices: ScopeChoices, private val families: Map<SubKey, Set<FeedKind>>) {
    private val groupsOf = choices.groups.flatMap { g -> grouped.membersOf(g.id).map { it.key to groupFacet(g.id) } }.groupBy({ it.first }, { it.second })

    /** The order of the choices of each filter. */
    val order: Map<FacetKind, List<String>> = mapOf(
        FacetKind.GROUP to choices.groups.map { it.id.toString() },
        FacetKind.SOURCE_CATEGORY to choices.categories,
        FacetKind.FREQUENCY to UploadFrequency.entries.map { it.name },
        FacetKind.STATUS to SubscriptionState.entries.map { it.name },
    )

    /** The values of [row]; a media link has those of every channel followed in it. */
    fun of(row: SubscriptionRow): List<FacetValue> = when (row) {
        is SubscriptionRow.Single -> channel(row.subscription)
        is SubscriptionRow.Linked -> row.link.sources.map { FacetValue(FacetKind.SOURCE, it) } + row.link.followed.flatMap { channel(it) } + stateFacet(SubscriptionState.LINKED)
    }

    /** Whether the library still has [value]: a deleted group, or a category of another mode, narrows nothing any more. */
    fun has(value: FacetValue): Boolean = value.kind !in Named || value.id in order.getValue(value.kind)

    private fun channel(sub: Subscription): List<FacetValue> = buildList {
        sub.families(families[sub.key]).forEach { add(familyFacet(it)) }
        addAll(groupsOf[sub.key].orEmpty())
        add(FacetValue(FacetKind.SOURCE, sub.source))
        categoriesOf[sub.key].orEmpty().filter { it in choices.categories }.forEach { add(FacetValue(FacetKind.SOURCE_CATEGORY, it)) }
        add(FacetValue(FacetKind.FREQUENCY, sub.frequency().name))
        if (sub.failed) add(stateFacet(SubscriptionState.FAILED))
    }

    private companion object {
        val Named = setOf(FacetKind.GROUP, FacetKind.SOURCE_CATEGORY)
    }
}

/** Whether [search] finds this row: by its name or, for a media link, by the name of one of its members. */
internal fun SubscriptionRow.foundBy(search: TextSearch): Boolean = search.matches(listOf(name) + (this as? SubscriptionRow.Linked)?.link?.members.orEmpty().map { it.name })

/** What Subscriptions calls a value of its filters. */
@Composable
internal fun subscriptionFacetName(value: FacetValue, groups: List<Group>, installed: List<InstalledExtension>): String = when (value.kind) {
    FacetKind.GROUP -> groups.firstOrNull { it.id.toString() == value.id }?.name ?: value.id
    FacetKind.FREQUENCY -> UploadFrequency.entries.firstOrNull { it.name == value.id }?.let { stringResource(it.label) } ?: value.id
    FacetKind.STATUS -> stringResource(if (value.id == SubscriptionState.LINKED.name) SubscriptionsRes.string.groups_media_links else SubscriptionsRes.string.subs_failed_badge)
    else -> facetName(value, installed)
}
