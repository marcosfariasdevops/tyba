package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistResume
import io.gitlab.marcosfariasdev.tyba.sharedui.core.resumePosition
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAction
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailPrimary
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailStep
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_place
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_play_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_shuffle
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
