package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedViewRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewSurface
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.toViewFacets
import kotlinx.coroutines.flow.first

/** Narrows Recent to [channel] ("source/creatorId") as the user does, by opening a saved view that holds it over [picks], the search and Hide finished shown now. */
internal suspend fun FeedViewModel.openChannelView(views: SavedViewRepository, channel: String, picks: FeedFilter = FeedFilter()) {
    val held = ViewQuery(picks.toFacetSelection().toViewFacets() + ViewFacet(CHANNEL_FACET, channel), FeedMode.RECENT.name, text = query, hideFinished = uiState.value.hideWatched)
    val id = views.create(ViewSurface.FEED, channel, held)
    viewEvents.stored.first { stored -> stored.any { it.id == id } }
    viewEvents.open(id)
}
