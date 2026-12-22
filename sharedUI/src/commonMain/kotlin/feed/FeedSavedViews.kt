package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.ScopeChoices
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.within
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.GROUP_FACET
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.fit
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.toFacetSelection

/** The facet of a view that shows one channel of Recent, whose id is "source/creatorId". */
internal const val CHANNEL_FACET: String = "CHANNEL"

private val feedFacets = setOf(FacetKind.MEDIA.name, GROUP_FACET, FacetKind.SOURCE.name, FacetKind.SOURCE_CATEGORY.name, FacetKind.FREQUENCY.name, CHANNEL_FACET)

/** What this device has for a Feed view to pick: the groups and categories of [choices], the [subscriptions] and the [installed] sources, each null while it is not known. */
internal class FeedPlace(private val choices: ScopeChoices? = null, private val subscriptions: List<Subscription>? = null, private val installed: List<InstalledExtension>? = null) {
    /** [view] on this device. */
    fun fit(view: SavedView): ViewFit = view.fit(feedFacets, ::now)

    private fun now(facet: ViewFacet): ViewFacet? = when (facet.kind) {
        GROUP_FACET -> group(facet)

        FacetKind.SOURCE_CATEGORY.name -> facet.takeIf { FeedFilter(categories = setOf(it.id)).within(choices).selection.categories.isNotEmpty() }

        FacetKind.SOURCE.name -> facet.takeIf { subscriptions == null || subscriptions.any { s -> s.source == it.id } || installed.orEmpty().any { e -> e.id == it.id } }

        CHANNEL_FACET -> facet.takeIf { subscriptions == null || subscriptions.any { s -> "${s.source}/${s.creatorId}" == it.id } }

        // why: a media type or a frequency only a newer version knows is no pick here
        else -> facet.takeIf { listOf(it).picks() != FeedFilter() }
    }

    // why: a restore gives a group a new id and a sync can join two of the same name, so the name finds what the id no longer does
    private fun group(facet: ViewFacet): ViewFacet? {
        val groups = choices?.groups ?: return facet
        val found = groups.firstOrNull { it.id.toString() == facet.id } ?: groups.firstOrNull { it.name.trim().equals(facet.name?.trim(), ignoreCase = true) }
        return found?.let { facet.copy(id = it.id.toString(), name = it.name) }
    }
}

/** The scope's picks these facets hold. */
internal fun List<ViewFacet>.picks(): FeedFilter = FeedFilter().withFacets(toFacetSelection())

/** The channel these facets show alone, or null. */
internal fun List<ViewFacet>.channel(): String? = firstOrNull { it.kind == CHANNEL_FACET }?.id

/** All of what the Feed shows that a saved view can hold, to tell a view from what the list shows now. */
internal data class FeedShown(val mode: FeedMode, val picks: FeedFilter, val channel: String?, val hideFinished: Boolean, val text: String?) {
    /** Whether [now] is what this view shows, over the parts both have: the Inbox has no channel and no Hide finished, and a view with no search leaves the search alone. */
    fun fits(now: FeedShown): Boolean = mode == now.mode &&
        picks == now.picks &&
        (mode == FeedMode.INBOX || (channel == now.channel && hideFinished == now.hideFinished)) &&
        (text == null || text == now.text?.trim())
}

/** What this query shows, with [hides] the preference it follows when it says nothing of Hide finished. */
internal fun ViewQuery.shown(hides: Boolean): FeedShown = FeedShown(feedMode(), facets.picks(), facets.channel(), hideFinished ?: hides, text)

/** The tab this query is of; Recent for one that names none. */
internal fun ViewQuery.feedMode(): FeedMode = FeedMode.entries.firstOrNull { it.name == mode } ?: FeedMode.RECENT
