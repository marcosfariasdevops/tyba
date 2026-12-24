package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipSegment
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowChipRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RowChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.badgeText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemIcon
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_collapsed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_expanded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_audiobooks
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_books
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_comics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_music
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_podcasts
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_series
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_videos
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_applied
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_media_custom
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_media_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_media_types
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_title_applied
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The one quick row of a filtered list (docs/ui.md): the [MediaChips], with the Filters button fixed at the trailing end. [showMedia] is false for a list with no
 * media to choose between. The button is a tonal icon button on compact windows and a labelled
 * tonal button from medium width, and More drops its label with it, which leaves its room to a family; the button counts what is [applied], stays selected while the editor shows and takes the focus back when it closes.
 * [views], the chip of a list that has saved views, comes first with a divider after it. Beside [views] the row keeps two media chips: where they and More do not
 * fit, the media chips scroll instead. [tag] names the list in the test tags.
 */
@Composable
fun FilterQuickRow(
    families: List<FeedKind>,
    picked: FeedKind?,
    custom: Boolean,
    applied: Int,
    filtersOpen: Boolean,
    tag: String,
    onPick: (FeedKind?) -> Unit,
    onToggleFilters: () -> Unit,
    modifier: Modifier = Modifier,
    shownMedia: Int = 0,
    showMedia: Boolean = true,
    views: (@Composable () -> Unit)? = null,
) {
    val margin = LocalGridMargin.current
    val buttons: @Composable () -> Unit = { FilterButton(applied, filtersOpen, tag, onToggleFilters) }
    if (views == null) {
        Row(modifier.fillMaxWidth().padding(end = margin), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                // why: the button after the chips brings its own inset, and a grid margin before it costs the row a chip
                if (showMedia) MediaChips(families, picked, custom, tag, onPick, onToggleFilters, shownMedia = shownMedia, startMargin = margin, endMargin = Spacing.xs)
            }
            buttons()
        }
    } else {
        val chips = if (showMedia) mediaChips(families, picked, custom, shownMedia, tag, onPick, onToggleFilters, keepsTwo = true) else emptyList()
        val media: @Composable () -> Unit = { MediaChipRow(chips, tag, onPick, startMargin = 0.dp, endMargin = Spacing.xs, scrolls = true) }
        // why: the same two whatever is picked, so the views' chip keeps its width; the check of the picked one is in them
        val two: @Composable () -> Unit = {
            if (showMedia) {
                MediaChip(stringResource(CoreRes.string.feed_kind_all), true, "") {}
                (families + listOfNotNull(picked)).firstOrNull()?.let { MediaChip(stringResource(it.label), false, "") {} }
            }
        }
        ViewsRow(views, two, media, buttons, divided = showMedia, modifier)
    }
}

/**
 * The single-select media chips of a list on one line: All, [families], and before them the picks that fit no single one while [custom]: how many types they show,
 * [shownMedia], or Custom at 0, when they hide some; that chip leads to the editor through [onCustom]. [picked] is the family picked. The families that do not fit
 * wait in the menu of a More chip, which has its name in it while [moreLabelled]; the selected one is always in the row. [tag] names the list in the test tags.
 */
@Composable
fun MediaChips(
    families: List<FeedKind>,
    picked: FeedKind?,
    custom: Boolean,
    tag: String,
    onPick: (FeedKind?) -> Unit,
    onCustom: () -> Unit,
    shownMedia: Int = 0,
    startMargin: Dp = 0.dp,
    endMargin: Dp = 0.dp,
    moreLabelled: Boolean = LocalShell.current.window.atLeastMedium,
) = MediaChipRow(mediaChips(families, picked, custom, shownMedia, tag, onPick, onCustom, keepsTwo = false), tag, onPick, startMargin, endMargin, scrolls = false, moreLabelled)

/** The chips of [MediaChips]; with [keepsTwo] the first family stays in the row beside All. */
private fun mediaChips(families: List<FeedKind>, picked: FeedKind?, custom: Boolean, shownMedia: Int, tag: String, onPick: (FeedKind?) -> Unit, onCustom: () -> Unit, keepsTwo: Boolean): List<RowChip> {
    // why: a picked family the list holds nothing of any more still narrows it, so its chip stays until another is picked
    val offered = (families + listOfNotNull(picked)).distinct()
    val all = picked == null && !custom
    // why: with All it makes the two media chips the row keeps beside the views' chip; another pick is one already
    val kept = if (keepsTwo && all) offered.firstOrNull() else null
    return buildList {
        // why: a mix of media must not read as All; the chip leads to the editor
        if (custom) {
            add(
                RowChip("custom", selected = true, pinned = true) {
                    val label = if (shownMedia > 0) pluralStringResource(CoreRes.plurals.filter_media_types, shownMedia, shownMedia) else stringResource(CoreRes.string.filter_media_custom)
                    MediaChip(label, true, "$tag-media-custom", onCustom)
                },
            )
        }
        add(RowChip("all", all, pinned = true) { MediaChip(stringResource(CoreRes.string.feed_kind_all), all, "$tag-media-all") { onPick(null) } })
        for (family in offered) {
            val on = family == picked
            add(RowChip(family, on, pinned = family == kept) { MediaChip(stringResource(family.label), on, "$tag-media-${family.name}") { onPick(family) } })
        }
    }
}

/** The [chips] on one line, the ones without room behind More; with [scrolls], in a line that scrolls where even the ones that stay have no room. */
@Composable
private fun MediaChipRow(chips: List<RowChip>, tag: String, onPick: (FeedKind?) -> Unit, startMargin: Dp, endMargin: Dp, scrolls: Boolean, moreLabelled: Boolean = LocalShell.current.window.atLeastMedium) = OverflowChipRow(
    listOf(ChipSegment(chips, collapseRank = 0)),
    startMargin = startMargin,
    endMargin = endMargin,
    more = { hidden -> MoreMediaChip(hidden.filterIsInstance<FeedKind>(), tag, moreLabelled, onPick) },
    cramped = if (scrolls) ({ ScrollingChips(chips) }) else null,
)

/** The widest a saved view's name makes its chip. */
private val ViewsChipMax = 240.dp

/** The narrowest the chip of the saved views gets for the media chips' sake, which still shows the start of a name. */
private val ViewsChipMin = 96.dp

/**
 * The quick row of a list with saved views: their chip, a divider, the [media] chips in what is left and the [buttons]. The chip of the [views] takes at most a
 * third of the row, and no more than leaves room for [two] media chips. The divider shows only while [divided]: a list with no media to choose between has nothing after it.
 */
@Composable
private fun ViewsRow(views: @Composable () -> Unit, two: @Composable () -> Unit, media: @Composable () -> Unit, buttons: @Composable () -> Unit, divided: Boolean, modifier: Modifier = Modifier) {
    val roomy = LocalShell.current.window.atLeastMedium
    val margin = LocalGridMargin.current
    // why: a compact window's Filters is an icon button, whose touch target reaches past what it draws, and a phone's row needs that room
    val padding = modifier.fillMaxWidth().padding(start = margin, end = if (roomy) margin else margin - Spacing.xs)
    val divider: @Composable () -> Unit = { if (divided) VerticalDivider(Modifier.testTag("views-divider").padding(horizontal = if (roomy) Spacing.sm else Spacing.xs).height(Spacing.xl)) }
    // why: measured and never placed, as OverflowChipRow measures its own chips
    val probe: @Composable () -> Unit = { Row(Modifier.clearAndSetSemantics {}, Arrangement.spacedBy(Spacing.sm)) { two() } }
    Layout(listOf(views, divider, probe, media, buttons), padding) { (first, line, kept, rest, end), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val lines = line.map { it.measure(loose) }
        val ends = end.map { it.measure(loose) }
        val room = (constraints.maxWidth - (lines + ends).sumOf { it.width }).coerceAtLeast(0)
        val widest = minOf(ViewsChipMax.roundToPx(), constraints.maxWidth / 3, maxOf(room - kept.sumOf { it.measure(loose.copy(maxWidth = Constraints.Infinity)).width }, ViewsChipMin.roundToPx())).coerceAtMost(room)
        val name = first.map { it.measure(loose.copy(maxWidth = widest)) }
        val left = room - name.sumOf { it.width }
        val row = name + lines + rest.map { it.measure(loose.copy(minWidth = left, maxWidth = left)) } + ends
        val height = row.maxOf { it.height }
        layout(constraints.maxWidth, height) {
            var x = 0
            row.forEach {
                it.placeRelative(x, (height - it.height) / 2)
                x += it.width
            }
        }
    }
}

/** The [chips] on one line that scrolls, which brings the selected one into sight. */
@Composable
private fun ScrollingChips(chips: List<RowChip>) {
    val state = rememberScrollState()
    // why: the room is about two chips, which the buttons at the edges would cover
    HorizontalScrollFrame(state, buttons = false) {
        Row(Modifier.horizontalScroll(state), Arrangement.spacedBy(Spacing.sm), Alignment.CenterVertically) {
            chips.forEach { chip ->
                key(chip.key) {
                    val sight = remember { BringIntoViewRequester() }
                    LaunchedEffect(chip.selected) {
                        if (!chip.selected) return@LaunchedEffect
                        // why: a chip has no place before the first layout, and its check makes it wider in the next
                        withFrameNanos {}
                        sight.bringIntoView()
                    }
                    Box(Modifier.bringIntoViewRequester(sight)) { chip.content() }
                }
            }
        }
    }
}

/** The media families the quick row has no room for, in a menu. */
@Composable
private fun MoreMediaChip(hidden: List<FeedKind>, tag: String, labelled: Boolean, onPick: (FeedKind?) -> Unit) = MoreMediaMenu("$tag-media-more", hidden.isNotEmpty(), labelled = labelled) { close ->
    hidden.forEach { family ->
        DropdownMenuItem(
            { Text(stringResource(family.label)) },
            {
                close()
                onPick(family)
            },
            Modifier.testTag("$tag-media-${family.name}"),
            leadingIcon = { Icon(family.itemIcon, null) },
        )
    }
}

/** The More chip of a row of media types and the menu of the [items] the row has no room for; an icon alone unless [labelled]. [description] says what waits in it, [tag] is the chip's test tag, and the menu closes once the row has room for every type and no chip is [needed]. */
@Composable
fun MoreMediaMenu(
    tag: String,
    needed: Boolean,
    description: String = stringResource(CoreRes.string.filter_media_more),
    labelled: Boolean = LocalShell.current.window.atLeastMedium,
    items: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    SideEffect(needed) { if (!needed) open = false }
    val expansion = stringResource(if (open) CoreRes.string.common_expanded else CoreRes.string.common_collapsed)
    Box {
        Tip(description, show = !labelled) {
            // why: it opens a menu and holds no pick of its own, so it is an action and not an unchecked filter
            AssistChip(
                { open = true },
                {
                    if (labelled) {
                        Text(stringResource(CoreRes.string.common_more), maxLines = 1, softWrap = false)
                    } else {
                        Icon(Icons.Default.MoreHoriz, null, Modifier.size(AssistChipDefaults.IconSize))
                    }
                },
                Modifier.testTag(tag).semantics {
                    role = Role.DropdownList
                    contentDescription = description
                    stateDescription = expansion
                },
                trailingIcon = if (labelled) {
                    { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(AssistChipDefaults.IconSize)) }
                } else {
                    null
                },
            )
        }
        DropdownMenu(open, { open = false }) { items { open = false } }
    }
}

/** What the media chips call this kind. */
val FeedKind.label: StringResource
    get() = when (this) {
        FeedKind.AUTOMATIC, FeedKind.DYNAMIC -> CoreRes.string.feed_kind_all
        FeedKind.VIDEOS -> CoreRes.string.feed_kind_videos
        FeedKind.SERIES -> CoreRes.string.feed_kind_series
        FeedKind.COMICS -> CoreRes.string.feed_kind_comics
        FeedKind.MUSIC -> CoreRes.string.feed_kind_music
        FeedKind.PODCASTS -> CoreRes.string.feed_kind_podcasts
        FeedKind.BOOKS -> CoreRes.string.feed_kind_books
        FeedKind.AUDIOBOOKS -> CoreRes.string.feed_kind_audiobooks
    }

/** A single-select chip of a media family, with a check while it is [on]. */
@Composable
private fun MediaChip(label: String, on: Boolean, tag: String, onClick: () -> Unit) {
    FilterChip(
        on,
        onClick,
        { Text(label, maxLines = 1, softWrap = false) },
        Modifier.testTag(tag),
        leadingIcon = if (on) {
            { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        } else {
            null
        },
    )
}

/** The Filters button of a [FilterQuickRow]: an icon on compact windows, with its label from medium width. */
@Composable
private fun FilterButton(applied: Int, filtersOpen: Boolean, tag: String, onToggleFilters: () -> Unit) {
    if (!LocalShell.current.window.atLeastMedium) return FilterAction(applied, filtersOpen, tag, onToggleFilters, tonal = true)
    val colors = filterButtonColors(filtersOpen, tonal = true)
    FilledTonalButton(
        onClick = onToggleFilters,
        modifier = Modifier.filterButton(applied, filtersOpen, tag),
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.first, contentColor = colors.second),
    ) {
        Icon(Icons.Default.FilterList, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(if (applied > 0) stringResource(CoreRes.string.filter_title_applied, badgeText(applied)) else stringResource(CoreRes.string.filter_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The icon that opens the filter editor of a list (docs/ui.md), called [label]: a badge counts what is [applied], and it is filled while the editor shows ([filtersOpen]) and
 * takes the focus back when it closes. A [tonal] one keeps a container while closed, for a row of its own; in a bar it is an icon as its neighbours are. [tag] names the list in the test tags.
 */
@Composable
fun FilterAction(applied: Int, filtersOpen: Boolean, tag: String, onToggleFilters: () -> Unit, label: String = stringResource(CoreRes.string.filter_title), tonal: Boolean = false) {
    val colors = filterButtonColors(filtersOpen, tonal)
    Tip(label) {
        FilledTonalIconButton(
            onClick = onToggleFilters,
            modifier = Modifier.filterButton(applied, filtersOpen, tag),
            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = colors.first, contentColor = colors.second),
        ) {
            if (applied > 0) {
                BadgedBox(badge = { Badge { Text(badgeText(applied)) } }) {
                    Icon(Icons.Default.FilterList, null)
                }
            } else {
                Icon(Icons.Default.FilterList, label)
            }
        }
    }
}

@Composable
@ReadOnlyComposable
private fun filterButtonColors(open: Boolean, tonal: Boolean): Pair<Color, Color> {
    val colors = MaterialTheme.colorScheme
    return when {
        open -> colors.primary to colors.onPrimary
        tonal -> colors.secondaryContainer to colors.onSecondaryContainer
        else -> Color.Transparent to colors.onSurfaceVariant
    }
}

/** What both forms of the button say and do: how many filters are [applied], whether the editor shows, and the focus back when it closes. */
@Composable
private fun Modifier.filterButton(applied: Int, filtersOpen: Boolean, tag: String): Modifier {
    val appliedLabel = if (applied > 0) pluralStringResource(CoreRes.plurals.filter_applied, applied, applied) else null
    val focus = remember { FocusRequester() }
    var wasOpen by remember { mutableStateOf(filtersOpen) }
    SideEffect(filtersOpen) {
        if (wasOpen && !filtersOpen) focus.requestFocus()
        wasOpen = filtersOpen
    }
    return testTag("$tag-filter-action").semantics {
        selected = filtersOpen
        if (appliedLabel != null) contentDescription = appliedLabel
    }.focusRequester(focus)
}
