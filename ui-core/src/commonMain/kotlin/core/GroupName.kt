package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfWalk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeTitle

/** The content gate blurs the page of this series, so its groups show no written name, no count or progress and no cover to open (docs/ui.md, "Detail pages"). */
@Composable
@ReadOnlyComposable
internal fun SeriesBody.blurred(): Boolean = LocalContentGate.current.visibility(source, rating) == ContentVisibility.BLUR

/** Group [v]'s name. On a [blurred] page one that somebody wrote is masked, for a screen reader too; one made from a number ("Season 2") tells nothing and stays. */
@Composable
internal fun GroupName(
    b: SeriesBody,
    v: ShelfVolume,
    blurred: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
) {
    val hidden = blurred && v.title is VolumeTitle.Named
    val name = volumeTitle(b, v)
    Text(if (hidden) name.masked() else name, modifier.sfwBlur(hidden), color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** A group's menu has something in it: a [blurred] page has no View cover, and the rest needs [actions] on groups that are walked. */
internal fun hasGroupMenu(st: ShelfState, actions: VolumeActions?, blurred: Boolean): Boolean = !blurred || (actions != null && st.walk != ShelfWalk.WALKING)

/** The name of the group that holds [item], to tell an entry without a number by ("Specials"); null when there is only one group, none holds it, or it is a block of the app's, whose number the source does not know. */
@Composable
fun SeriesBody.groupName(item: PlayItem): String? {
    val volumes = shelfState?.volumes.orEmpty()
    val group = volumes.firstOrNull { if (it.volume.kind == VolumeKind.SOURCE) it.id == entryOf(item)?.sectionId else idOf(item) in it.volume.itemIds }
    return group?.takeIf { volumes.size > 1 && it.volume.kind != VolumeKind.BLOCK }?.let { volumeTitle(this, it) }
}
