package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.ToLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.WaitingWork
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter

/** A work that waits for a source and that the content gate lets show, [blurred] by SFW mode. */
@Immutable
data class ShownWaiting(val waiting: WaitingWork, val blurred: Boolean)

/** The works of Library › To link (docs/library.md) that the content gate lets show: the page and every count of them read this. */
class WaitingWorksUseCase(private val toLink: ToLinkRepository, private val gate: ContentGateUseCase, private val installed: InstalledSourcesUseCase) {
    // why: until the follows' ratings are read every series counts as the strictest, and the page would say for a moment that it has nothing
    fun works(): Flow<List<ShownWaiting>> = combine(toLink.works(), gate.followGate().filter { it.followRatings != null }, installed.sources()) { works, now, sources ->
        val shown = sources.browseSources.orEmpty().map { it.key }.toSet()
        // why: a work leaves with what the age limit hides of it, since its title alone would say that it is there
        works.mapNotNull { w -> w.visibility(now, shown).takeIf { it != ContentVisibility.HIDE }?.let { ShownWaiting(w, blurred = it == ContentVisibility.BLUR) } }
    }

    // why: a series the user refused still rates the work, or its title would show once it was refused
    private fun WaitingWork.visibility(gate: ContentGate, shown: Set<String>): ContentVisibility = (finds + refused).maxOfOrNull { f ->
        if (f.sourceKey in shown) gate.seriesVisibility(f.target.source, f.target.seriesId, f.contentRating) else ContentVisibility.HIDE
    } ?: ContentVisibility.SHOW
}

/**
 * What the gate does with series [seriesId] of [source] in a list of works, by [rating], else by its stored rating as a follow or media link member,
 * else, for a creator of a built-in source, by what that creator counts as (docs/library.md). While the stored ratings are read it is the strictest.
 */
fun ContentGate.seriesVisibility(source: String, seriesId: String, rating: ContentRating?): ContentVisibility {
    // why: an unrated series of a built-in source would otherwise count as the most adult of the chosen creators, since it is a stored row
    val creator = creatorRating(source, seriesId).takeIf { followRatings?.containsKey(SubKey(source, seriesId)) == false }
    return visibility(MemberKey(source, SubscriptionKind.SERIES, seriesId), rating ?: creator)
}
