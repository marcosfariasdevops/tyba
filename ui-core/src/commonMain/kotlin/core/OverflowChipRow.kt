package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.chips_more_filter_one
import io.gitlab.marcosfariasdev.tyba.uicore.resources.chips_more_filters
import org.jetbrains.compose.resources.stringResource

/** One chip of an [OverflowChipRow]. A [pinned] chip never moves into the popup; neither does a [selected] one. */
class RowChip(val key: Any, val selected: Boolean, val pinned: Boolean = false, val content: @Composable () -> Unit)

/**
 * A run of chips. Chips of a segment with a [collapseRank] go into the popup when the row is too narrow, the lowest rank
 * first, from its end; null never collapses. [title] heads the segment in the popup, with a ? for [help] after it; [divider] draws a line before it.
 */
class ChipSegment(val chips: List<RowChip>, val collapseRank: Int? = null, val title: String? = null, val divider: Boolean = false, val help: String? = null)

/** What [hiddenChips] needs of each chip: its segment, measured width, and whether it may collapse. */
data class ChipSlot(val segment: Int, val width: Int, val collapsible: Boolean, val rank: Int)

/** The width of [slots] laid out in order, [spacing] apart, with a divider before each new segment in [dividers]. */
fun rowWidth(slots: List<ChipSlot>, spacing: Int, dividerWidth: Int, dividers: Set<Int>): Int {
    var total = 0
    slots.forEachIndexed { i, s ->
        if (i > 0) {
            total += spacing
            if (s.segment != slots[i - 1].segment && s.segment in dividers) total += dividerWidth + spacing
        }
        total += s.width
    }
    return total
}

/**
 * Indices of [slots] to move behind the More chip so the rest plus More ([moreWidth]) fit [available]: the lowest rank
 * first, from the end of the row. Empty when everything fits. Chips that may not collapse stay even when they overflow.
 */
fun hiddenChips(slots: List<ChipSlot>, available: Int, spacing: Int, dividerWidth: Int, dividers: Set<Int>, moreWidth: Int): Set<Int> {
    if (rowWidth(slots, spacing, dividerWidth, dividers) <= available) return emptySet()
    val hidden = mutableSetOf<Int>()
    val order = slots.indices.filter { slots[it].collapsible }.sortedWith(compareBy({ slots[it].rank }, { -it }))
    for (i in order) {
        hidden += i
        val shown = slots.filterIndexed { j, _ -> j !in hidden }
        if (rowWidth(shown, spacing, dividerWidth, dividers) + spacing + moreWidth <= available) break
    }
    return hidden
}

private sealed interface Slot {
    data class Chip(val segment: Int, val key: Any) : Slot
    data class Divider(val before: Int) : Slot
    data object More : Slot
    data object Cramped : Slot
}

// why: as many filter chips as fit, then a compact filter icon trigger (docs/ui.md) opening all filters in a popup or sheet; a mouse cannot swipe a row sideways, and a measured rule fits any width

/**
 * The chips of [segments] on one line; the ones that do not fit go behind a More chip that opens all of them, or [overflow], in a popup.
 * [more] draws that chip and what it opens itself, from the [RowChip.key] of each chip the row has no room for; with none it is not shown and closes what it opened. [startMargin] and [endMargin]
 * are the room kept before the first chip and after the last. [cramped] stands in for the row where even the chips that may not go behind More do not fit.
 */
@Composable
fun OverflowChipRow(
    segments: List<ChipSegment>,
    modifier: Modifier = Modifier,
    startMargin: Dp = LocalGridMargin.current,
    endMargin: Dp = LocalGridMargin.current,
    more: (@Composable (hidden: List<Any>) -> Unit)? = null,
    cramped: (@Composable () -> Unit)? = null,
    overflow: (@Composable () -> Unit)? = null,
) {
    val flat = segments.flatMapIndexed { si, seg -> seg.chips.map { si to it } }
    val dividers = segments.indices.filter { segments[it].divider }.toSet()
    val hasActive = flat.any { (_, chip) -> chip.selected && !chip.pinned }
    val trigger: @Composable (List<Any>) -> Unit = more ?: { hidden -> MoreFilters(hidden.size, hasActive, segments, overflow) }
    SubcomposeLayout(modifier.fillMaxWidth().clipToBounds().semantics { isTraversalGroup = true }.padding(start = startMargin, end = endMargin)) { c ->
        val loose = Constraints(maxHeight = c.maxHeight)
        val spacing = Spacing.sm.roundToPx()
        val collapsible = flat.filter { (si, chip) -> segments[si].collapseRank != null && !chip.pinned && !chip.selected }.map { (_, chip) -> chip.key }
        // why: measured in slots that are never placed and carry no semantics, so a hidden chip is not in the accessibility tree
        val probes = subcompose("measure") {
            val silent = Modifier.clearAndSetSemantics {}
            flat.forEach { (_, chip) -> Box(silent) { chip.content() } }
            Box(silent) { RowDivider() }
            Box(silent) { trigger(collapsible) }
        }.map { it.measure(loose).width }
        val divider = probes[flat.size]
        val moreGuess = probes[flat.size + 1]
        val slots = flat.mapIndexed { i, (si, chip) ->
            val rank = segments[si].collapseRank
            ChipSlot(si, probes[i], rank != null && !chip.pinned && !chip.selected, rank ?: Int.MAX_VALUE)
        }
        val hidden = hiddenChips(slots, c.maxWidth, spacing, divider, dividers, moreGuess)
        val shown = slots.indices.filter { it !in hidden }
        val moreWidth = if (hidden.isEmpty()) 0 else spacing + moreGuess
        val tooNarrow = cramped != null && rowWidth(shown.map { slots[it] }, spacing, divider, dividers) + moreWidth > c.maxWidth
        val behind = if (tooNarrow) emptyList() else hidden.sorted().map { flat[it].second.key }
        // why: its menu may still be on the way out when the last chip comes back into the row, and a popup taken away in the middle of a measure crashes the window;
        // so the chip stays composed, unplaced and without semantics, and the menu leaves by itself
        val moreChip = if (segments.none { it.collapseRank != null }) {
            null
        } else {
            subcompose(Slot.More) { Box(if (behind.isEmpty()) Modifier.clearAndSetSemantics {} else Modifier) { trigger(behind) } }.single().measure(loose)
        }
        val moreSlot = moreChip.takeIf { behind.isNotEmpty() }
        if (tooNarrow) {
            val row = subcompose(Slot.Cramped, cramped).map { it.measure(loose.copy(maxWidth = c.maxWidth)) }
            return@SubcomposeLayout layout(c.maxWidth, row.maxOfOrNull { it.height } ?: 0) { row.forEach { it.placeRelative(0, 0) } }
        }
        val chips = shown.associateWith { i -> flat[i].let { (si, chip) -> subcompose(Slot.Chip(si, chip.key)) { chip.content() }.map { it.measure(loose) } } }
        val dividerSlots = shown.zipWithNext().filter { (a, b) -> slots[a].segment != slots[b].segment && slots[b].segment in dividers }.map { it.second }
        val dividerPlaceables = dividerSlots.associateWith { subcompose(Slot.Divider(it)) { RowDivider() }.single().measure(loose) }
        val height = (shown.flatMap { chips.getValue(it) } + listOfNotNull(moreSlot)).maxOfOrNull { it.height } ?: 0
        layout(c.maxWidth, height) {
            var x = 0
            shown.forEachIndexed { n, i ->
                if (n > 0) x += spacing
                dividerPlaceables[i]?.let { d ->
                    d.placeRelative(x, (height - d.height) / 2)
                    x += d.width + spacing
                }
                chips.getValue(i).forEach { p ->
                    p.placeRelative(x, (height - p.height) / 2)
                    x += p.width
                }
            }
            moreSlot?.let { m -> m.placeRelative(x + if (shown.isEmpty()) 0 else spacing, (height - m.height) / 2) }
        }
    }
}

@Composable
private fun RowDivider() = VerticalDivider(Modifier.padding(horizontal = Spacing.xs).height(Spacing.xl))

/** The More chip of a filter row and its popup: [overflow], or every chip of [segments]. */
@Composable
private fun MoreFilters(count: Int, active: Boolean, segments: List<ChipSegment>, overflow: (@Composable () -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    SideEffect(count == 0) { if (count == 0) open = false }
    Box {
        MoreChip(count, open, active) { open = true }
        if (open) ChipPopup({ open = false }) { if (overflow != null) overflow() else FilterChips(segments) }
    }
}

@Composable
private fun MoreChip(count: Int, open: Boolean, active: Boolean, onClick: () -> Unit) {
    val label = if (count == 1) stringResource(CoreRes.string.chips_more_filter_one) else stringResource(CoreRes.string.chips_more_filters, count)
    FilterChip(
        open || active,
        onClick,
        { Icon(Icons.Default.Tune, null, Modifier.size(FilterChipDefaults.IconSize)) },
        Modifier.testTag("chips-more").semantics { contentDescription = label },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterChips(segments: List<ChipSegment>) {
    segments.forEach { seg ->
        if (seg.chips.isEmpty()) return@forEach
        seg.title?.let { t ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                seg.help?.let { HelpButton(t, it, Modifier.padding(start = Spacing.xs)) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) { seg.chips.forEach { it.content() } }
    }
}
