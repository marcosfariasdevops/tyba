package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfWalk
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_default
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_newest
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_sort
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_tools
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_see_all
import org.jetbrains.compose.resources.stringResource

/** The most volumes a shelf lists by itself; a longer one also opens as a list. */
private const val SHORT_SHELF = 6

/**
 * The controls of the open group of [body]: the search of its entries, their order, and the group's menu. A page whose bar is over its contents alone draws
 * them there and tells [seriesBody] so; elsewhere they are in the group's heading. [onReveal] brings the top of the contents into view, where the search opens and a new order starts.
 */
@Composable
fun ShelfTools(body: SeriesBody, actions: VolumeActions?, rating: ContentRating? = body.rating, onReveal: () -> Unit = {}) {
    val b = body.ratedBy(rating)
    val st = b.shelfState ?: return
    GroupTools(b, st, st.open ?: return, actions, onReveal)
}

@Composable
internal fun GroupTools(b: SeriesBody, st: ShelfState, v: ShelfVolume, actions: VolumeActions?, onReveal: () -> Unit = {}) = Row(verticalAlignment = Alignment.CenterVertically) {
    val tools = b.tools
    val focus = LocalFocusManager.current
    val input = LocalInputModeManager.current
    if (v.entries.size > 1 || tools.open || tools.view.changes) {
        IconAction(
            Icons.Default.Search,
            stringResource(CoreRes.string.series_entries_tools),
            {
                tools.toggle()
                // why: the focus comes back from the field to this button, whose tooltip then opens and takes the next tap; a keyboard needs it here
                if (tools.open) {
                    onReveal()
                } else if (input.inputMode == InputMode.Touch) {
                    focus.clearFocus()
                }
            },
            Modifier.testTag("volume-tools"),
            tint = if (tools.view.filters) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        )
        SortAction(tools, onReveal)
    }
    GroupMenuAction(b, st, v, actions)
}

/** The order of the entries, lit while it is not the source's own. */
@Composable
private fun SortAction(tools: EntryTools, onReveal: () -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    val order = tools.view.order
    IconAction(
        Icons.AutoMirrored.Filled.Sort,
        stringResource(CoreRes.string.series_entries_sort),
        { open = true },
        Modifier.testTag("volume-sort"),
        tint = if (order == EntryOrder.READING) LocalContentColor.current else MaterialTheme.colorScheme.primary,
    )
    DropdownMenu(open, { open = false }) {
        EntryOrder.entries.forEach { o ->
            val newest = o == EntryOrder.NEWEST_FIRST
            DropdownMenuItem(
                { Text(stringResource(if (newest) CoreRes.string.series_entries_newest else CoreRes.string.series_entries_default)) },
                {
                    open = false
                    if (o != order) {
                        tools.view = tools.view.copy(order = o)
                        onReveal()
                    }
                },
                // why: exactly one order is on, and a menu row calls itself a button
                Modifier.semantics {
                    role = Role.RadioButton
                    selected = o == order
                }.testTag(if (newest) "entry-newest" else "entry-default"),
                trailingIcon = if (o == order) ({ Icon(Icons.Default.Check, null) }) else null,
            )
        }
    }
}

/** The three-dots button of group [v]: the menu it has everywhere ([VolumeMenuItems]) and, on a long shelf, the list of every group ([VolumePicker]). */
@Composable
private fun GroupMenuAction(b: SeriesBody, st: ShelfState, v: ShelfVolume, actions: VolumeActions?) {
    val blurred = b.blurred()
    val long = st.volumes.size > SHORT_SHELF
    // why: the menu offers View cover unless the page is blurred, so its button shows on a page that cannot edit the volumes too
    if (!long && !hasGroupMenu(st, actions, blurred)) return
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
            VolumeMenuItems(b, st, v, actions, { open = false }, { viewing = true }.takeUnless { blurred }, pickCover)
        }
    }
    val art = v.art ?: b.info?.series?.poster
    if (viewing && !blurred) CoverViewer(volumeOwnCover(b, v) ?: art?.let { sourceImageModel(context, it, b.source) }, volumeTitle(b, v), null, null) { viewing = false }
    if (picking) VolumePicker(b, st) { picking = false }
}

/** The button that queues the download of group [v], on a page wide enough for it; its menu has it everywhere. */
@Composable
internal fun GroupDownload(b: SeriesBody, st: ShelfState, v: ShelfVolume, actions: VolumeActions?) {
    // why: until every chapter is walked the volumes are provisional, and an action on one would act on the wrong volume
    if (actions == null || st.walk == ShelfWalk.WALKING) return
    TextButton({ actions.download(v.volume) }, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
        Icon(Icons.Default.Download, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(b.words.download))
    }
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
    return listOfNotNull(v.numbers?.let { entryNumbers(b.terms, it) }, finished).joinToString(" · ").ifEmpty { null }
}

/**
 * The heading of the open group [v]: its name, which a row of chips says already ([named]), and [groupLine] on one line, or under it where they do not fit;
 * then its download on a wide page and, unless the bar has them ([barTools]), its [GroupTools].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroupHeading(b: SeriesBody, st: ShelfState, v: ShelfVolume, layout: GridLayout, actions: VolumeActions?, barTools: Boolean, named: Boolean) = Row(
    // why: an icon button's glyph, not its touch target, ends at the margin
    Modifier.fillMaxWidth().padding(start = layout.inset, end = if (barTools) layout.inset else (layout.inset - Spacing.md).coerceAtLeast(0.dp), top = Spacing.xs).heightIn(min = Sizes.touchTarget),
    verticalAlignment = Alignment.CenterVertically,
) {
    val blurred = b.blurred()
    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Spacing.md), itemVerticalAlignment = Alignment.CenterVertically) {
        if (named) GroupName(b, v, blurred, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        groupLine(b, v)?.takeUnless { blurred }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (layout.wide) GroupDownload(b, st, v, actions)
    if (!barTools) GroupTools(b, st, v, actions)
}

/** The page has room for what a phone leaves in a menu or behind an icon. */
internal val GridLayout.wide: Boolean get() = paneSizeClass(width).atLeastMedium
