package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.squareArt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistResume
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayingNow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlaylistMediaRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.resumePosition
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAction
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailPrimary
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailProgress
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailStep
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_place
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_play_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_played_of
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_shuffle
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_watched_of
import org.jetbrains.compose.resources.stringResource

/**
 * The main action of a playlist's page: carries on at [resume] with the items after it, else plays them all. [items] is null until they load and [total] while
 * the playlist's length is not known, which leaves the place out, as a length below the place does. [play] plays a list in its order.
 */
@Composable
internal fun playlistPrimary(items: List<PlayItem>?, resume: PlaylistResume?, total: Int?, play: (List<PlayItem>) -> Unit): DetailPrimary? {
    if (items == null) return DetailPrimary.Loading
    if (items.isEmpty()) return null
    val next = resume?.let { items.getOrNull(it.index) }
        ?: return DetailPrimary.Ready(DetailStep.OPEN, null, label = stringResource(Res.string.playlists_play_all)) { play(items) }
    return DetailPrimary.Ready(
        DetailStep.CONTINUE,
        next.type,
        target = total?.takeIf { it > resume.index }?.let { stringResource(Res.string.playlists_place, resume.index + 1, it) },
        resume = resumePosition(resume.seen),
    ) { play(items.drop(resume.index)) }
}

/** Play all, where the main action carries on instead ([resumes]), and Shuffle. */
@Composable
internal fun playlistSecondary(items: List<PlayItem>?, resumes: Boolean, play: (List<PlayItem>) -> Unit): List<DetailAction> {
    val all = items.orEmpty()
    return listOfNotNull(
        if (resumes) DetailAction(stringResource(Res.string.playlists_play_all), Icons.Default.PlayArrow) { play(all) } else null,
        DetailAction(stringResource(Res.string.playlists_shuffle), Icons.Default.Shuffle, enabled = all.isNotEmpty()) { play(all.shuffled()) },
    )
}

/** How far the user is through [items]: the finished ones, by [seen], of all of them, and the share of the one it goes on with at [resume]. Null for an empty list. */
@Composable
internal fun playlistProgress(items: List<PlayItem>, seen: Int, resume: PlaylistResume?): DetailProgress? {
    if (items.isEmpty()) return null
    val words = if (items.all { it.type.squareArt }) Res.string.playlists_played_of else Res.string.playlists_watched_of
    return DetailProgress(seen, items.size, label = stringResource(words, seen, items.size), begun = resume?.seen?.progress?.fraction ?: 0f)
}

/** How long [items] are together, in milliseconds; null while one of them does not say. */
internal fun playlistLength(items: List<PlayItem>): Long? {
    if (items.isEmpty()) return null
    return items.sumOf { (it.durationSeconds?.takeIf { s -> s > 0 } ?: return null) * 1000 }
}

/** The key of the row to light among [items]: the one the player has, or else the one the page's button goes on with. */
internal fun litKey(items: List<PlayItem>, resume: PlaylistResume?, playing: PlayingNow): String? = (items.firstOrNull(playing::holds) ?: resume?.let { items.getOrNull(it.index) })?.rowKey

/** What tells the rows of a playlist apart. */
internal val PlayItem.rowKey: String get() = "$source/$itemId"

/** An item of a playlist's page in its [layout]: the one row of every playlist in a list, a card in a grid. */
@Composable
internal fun PlaylistEntryItem(ui: MediaItemUi, menu: ItemMenuEvents, layout: GridLayout, lit: Boolean, onPlay: (PlayItem) -> Unit, meta: String? = creatorLine(ui.item), actions: List<ItemAction> = emptyList()) {
    val open = { onPlay(ui.item) }
    if (layout.list) PlaylistMediaRow(ui, menu, layout, lit, open, meta = meta, actions = actions) else MediaEntry(ui, menu, open, layout, meta = meta, actions = actions)
}
