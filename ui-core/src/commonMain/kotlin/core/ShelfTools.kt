package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfWalk
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_see_all
import org.jetbrains.compose.resources.stringResource

/** The most volumes a shelf lists by itself; a longer one also opens as a list. */
private const val SHORT_SHELF = 6

/**
 * The search and the order of the entries of [body], which a page draws in its bar where the bar is over the contents alone; a shelf has them in its
 * group's heading. [onReveal] brings the top of the contents into view, where the search opens and a new order starts.
 */
@Composable
fun ShelfTools(body: SeriesBody, rating: ContentRating? = body.rating, onReveal: () -> Unit = {}) {
    val b = body.ratedBy(rating)
    if (b.hasListTools) EntryListTools(b, onReveal)
}

/** The search and the order of the open group's entries, then, apart from them on a wide page, its [GroupActions] and the group's menu. */
@Composable
private fun GroupTools(b: SeriesBody, v: ShelfVolume) {
    if (v.entries.size > 1 || b.tools.open || b.tools.view.changes) EntryListTools(b) {}
}

/** The three-dots button of group [v]: the menu it has everywhere ([VolumeMenuItems]) and, on a long shelf, the list of every group ([VolumePicker]). */
@Composable
private fun GroupMenuAction(b: SeriesBody, st: ShelfState, v: ShelfVolume, actions: VolumeActions?) {
    val blurred = b.blurred()
    val long = st.volumes.size > SHORT_SHELF
    // why: the menu offers View cover unless the page is blurred, so its button shows on a page that cannot edit the volumes too
    if (!long && !hasGroupMenu(st, actions, blurred)) return
    // why: a blurred page of a source's own groups has nothing left for the menu, since the heading's buttons have the rest
    if (!long && blurred && actions?.show == null) return
    val context = LocalPlatformContext.current
    val pickCover = volumeCoverPicker(b, v)
    var open by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    Box {
        IconAction(Icons.Default.MoreVert, stringResource(b.words.options), { open = true })
        DropdownMenu(open, { open = false }) {
            if (long) {
                DropdownMenuItem(
                    { Text(stringResource(CoreRes.string.series_see_all)) },
                    {
                        open = false
                        picking = true
                    },
                    Modifier.testTag("volume-see-all"),
                    // why: a selection is of the chosen volume's chapters, so the shelf waits until it ends
                    enabled = st.selected.isEmpty(),
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ViewList, null) },
                )
            }
            VolumeMenuItems(b, st, v, actions, { open = false }, { viewing = true }.takeUnless { blurred }, pickCover, headed = true)
        }
    }
    val art = b.artOf(v)
    if (viewing && !blurred) CoverViewer(volumeOwnCover(b, v)?.let { keptImageModel(context, it) } ?: art?.let { sourceImageModel(context, it, b.source) }, volumeTitle(b, v), null, null) { viewing = false }
    if (picking) VolumePicker(b, st) { picking = false }
}

/** The buttons of group [v] under or beside its name: how the work is grouped, once the source's groups are known, and the group's download. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupActions(b: SeriesBody, st: ShelfState, v: ShelfVolume, actions: VolumeActions, modifier: Modifier = Modifier) = FlowRow(
    modifier,
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    val show = actions.show
    if (st.groupsKnown && show != null) GroupAction(Icons.Outlined.Folder, stringResource(CoreRes.string.series_organize), "group-organize") { show(VolumeDialog.Organize) }
    GroupAction(Icons.Default.Download, stringResource(b.words.download), "group-download") { actions.download(v.volume) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GroupAction(icon: ImageVector, label: String, tag: String, onClick: () -> Unit) = FilledTonalButton(onClick, ButtonDefaults.shapes(), Modifier.testTag(tag), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(label, maxLines = 1)
}

/** The numbers of group [v]'s entries and how many are finished, or how many there are while none is begun: "Ch. 11–17 · 0 of 7 read". */
@Composable
private fun groupLine(b: SeriesBody, v: ShelfVolume): String? {
    val count = v.count
    val begun = v.started || v.finished > 0
    val finished = when {
        !begun -> count?.let { entryCountText(b.terms.entry, it) }
        count != null -> stringResource(b.words.finishedOf, v.finished, count)
        else -> stringResource(b.words.finishedCount, v.finished)
    }
    return listOfNotNull(volumeRange(b, v), finished).joinToString(" · ").ifEmpty { null }
}

/** The least width of a heading's name and numbers beside its buttons, which else go under them. */
private val HEADING_TEXT = 200.dp

/**
 * The heading of the open group [v]: its name over [groupLine], then its search, order and menu, with its [GroupActions] between them on a wide page and
 * on a line of their own under a narrow one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroupHeading(b: SeriesBody, st: ShelfState, v: ShelfVolume, layout: GridLayout, actions: VolumeActions?) = Column(
    // why: an icon button's glyph, not its touch target, ends at the margin
    Modifier.fillMaxWidth().padding(start = layout.inset, end = (layout.inset - Spacing.md).coerceAtLeast(0.dp), top = Spacing.sm, bottom = Spacing.sm),
    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
) {
    val blurred = b.blurred()
    // why: until every chapter is walked the volumes are provisional, and an action on one would act on the wrong volume
    val offered = actions?.takeIf { st.walk != ShelfWalk.WALKING }
    FlowRow(Modifier.fillMaxWidth().heightIn(min = Sizes.touchTarget), horizontalArrangement = Arrangement.End, itemVerticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).widthIn(min = if (layout.wide) HEADING_TEXT else 0.dp).testTag("group-heading")) {
            GroupName(b, v, blurred, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            groupLine(b, v)?.takeUnless { blurred }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            GroupTools(b, v)
            if (layout.wide && offered != null) GroupActions(b, st, v, offered, Modifier.weight(1f, fill = false).padding(horizontal = Spacing.xs))
            GroupMenuAction(b, st, v, actions)
        }
    }
    if (!layout.wide && offered != null) GroupActions(b, st, v, offered)
}

/** The page has room for what a phone leaves in a menu or behind an icon. */
internal val GridLayout.wide: Boolean get() = paneSizeClass(width).atLeastMedium
