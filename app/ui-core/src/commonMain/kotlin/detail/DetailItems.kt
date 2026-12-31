package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.creatorChannels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLink
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryMeta

/** Who made [item] as the detail contract takes them, else [known] from elsewhere: each opens their page, except one the source gives no id. */
@Composable
@ReadOnlyComposable
fun detailCreators(item: PlayItem, known: List<CreatorRef>): List<DetailCreator> {
    val nav = LocalShell.current.nav
    val own = item.creatorChannels().ifEmpty { listOfNotNull(item.creatorName?.let { CreatorRef("", it) }) }
    return own.people(item).ifEmpty { known.people(item) }.map { c ->
        DetailCreator(c.name, if (c.id.isBlank()) null else ({ nav.openChannel(ChannelRoute(item.source, c.id, c.name, c.avatar)) }))
    }
}

// why: a source often gives a work as the creator of its entries, which says where the entry belongs and not who made it
private fun List<CreatorRef>.people(item: PlayItem) = filter { it.name.isNotBlank() && it.id != item.entry?.seriesId && it.name != item.entry?.seriesTitle }

/** The work [item] is an entry of, with its place in it ("Lantern Street · Vol. 2 Ch. 12"), which opens the work; null for a publication of its own. */
@Composable
fun detailWork(item: PlayItem): DetailFact? {
    // why: a book on this device is stored as the only entry of itself, so there is no work to name
    val ref = item.entry?.takeIf { item.source != LOCAL_SOURCE } ?: return null
    return DetailFact(DetailFactKind.WORK, entryMeta(ref, Terms.of(item.type)), creatorLink(item))
}
