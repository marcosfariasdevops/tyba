package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.chips_more_filter_one
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.chips_more_filters
import org.jetbrains.compose.resources.stringResource

/** One chip of an [OverflowChipRow]. A [pinned] chip never moves into the popup; neither does a [selected] one. */
internal class RowChip(val key: Any, val selected: Boolean, val pinned: Boolean = false, val content: @Composable () -> Unit)

/**
 * A run of chips. Chips of a segment with a [collapseRank] go into the popup when the row is too narrow, the lowest rank
 * first, from its end; null never collapses. [title] heads the segment in the popup, with a ? for [help] after it; [divider] draws a line before it.
 */
internal class ChipSegment(val chips: List<RowChip>, val collapseRank: Int? = null, val title: String? = null, val divider: Boolean = false, val help: String? = null)

/** What [hiddenChips] needs of each chip: its segment, measured width, and whether it may collapse. */
internal data class ChipSlot(val segment: Int, val width: Int, val collapsible: Boolean, val rank: Int)

/** The width of [slots] laid out in order, [spacing] apart, with a divider before each new segment in [dividers]. */
internal fun rowWidth(slots: List<ChipSlot>, spacing: Int, dividerWidth: Int, dividers: Set<Int>): Int {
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
internal fun hiddenChips(slots: List<ChipSlot>, available: Int, spacing: Int, dividerWidth: Int, dividers: Set<Int>, moreWidth: Int): Set<Int> {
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
}

// why: as many filter chips as fit, then "+N" with the rest in a popup; a mouse cannot swipe a row sideways, and a measured rule fits any width
@Composable
internal fun OverflowChipRow(segments: List<ChipSegment>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val flat = segments.flatMapIndexed { si, seg -> seg.chips.map { si to it } }
    val dividers = segments.indices.filter { segments[it].divider }.toSet()
    SubcomposeLayout(modifier.fillMaxWidth().clipToBounds().semantics { isTraversalGroup = true }.padding(horizontal = LocalGridMargin.current)) { c ->
        val loose = Constraints(maxHeight = c.maxHeight)
        val spacing = Spacing.sm.roundToPx()
        val collapsible = flat.count { (si, chip) -> segments[si].collapseRank != null && !chip.pinned && !chip.selected }
        // why: measured in slots that are never placed and carry no semantics, so a hidden chip is not in the accessibility tree
        val probes = subcompose("measure") {
            val silent = Modifier.clearAndSetSemantics {}
            flat.forEach { (_, chip) -> Box(silent) { chip.content() } }
            Box(silent) { RowDivider() }
            Box(silent) { MoreChip(collapsible, false) {} }
        }.map { it.measure(loose).width }
        val divider = probes[flat.size]
        val moreGuess = probes[flat.size + 1]
        val slots = flat.mapIndexed { i, (si, chip) ->
            val rank = segments[si].collapseRank
            ChipSlot(si, probes[i], rank != null && !chip.pinned && !chip.selected, rank ?: Int.MAX_VALUE)
        }
        val hidden = hiddenChips(slots, c.maxWidth, spacing, divider, dividers, moreGuess)
        val hiddenKeys = flat.filterIndexed { i, _ -> i in hidden }.map { (si, chip) -> si to chip.key }.toSet()
        val more = if (hidden.isEmpty()) {
            null
        } else {
            subcompose(Slot.More) {
                Box {
                    DisposableEffect(Unit) { onDispose { open = false } }
                    MoreChip(hidden.size, open) { open = true }
                    if (open) ChipPopup({ open = false }) { HiddenChips(segments, hiddenKeys) }
                }
            }.single().measure(loose)
        }
        val shown = slots.indices.filter { it !in hidden }
        val chips = shown.associateWith { i -> flat[i].let { (si, chip) -> subcompose(Slot.Chip(si, chip.key)) { chip.content() }.map { it.measure(loose) } } }
        val dividerSlots = shown.zipWithNext().filter { (a, b) -> slots[a].segment != slots[b].segment && slots[b].segment in dividers }.map { it.second }
        val dividerPlaceables = dividerSlots.associateWith { subcompose(Slot.Divider(it)) { RowDivider() }.single().measure(loose) }
        val height = (shown.flatMap { chips.getValue(it) } + listOfNotNull(more)).maxOfOrNull { it.height } ?: 0
        layout(c.maxWidth, height) {
            var x = 0
            shown.forEachIndexed { n, i ->
                if (n > 0) x += spacing
                dividerPlaceables[i]?.let { d ->
                    d.place(x, (height - d.height) / 2)
                    x += d.width + spacing
                }
                chips.getValue(i).forEach { p ->
                    p.place(x, (height - p.height) / 2)
                    x += p.width
                }
            }
            more?.let { m -> m.place(x + if (shown.isEmpty()) 0 else spacing, (height - m.height) / 2) }
        }
    }
}

@Composable
private fun RowDivider() = VerticalDivider(Modifier.padding(horizontal = Spacing.xs).height(Spacing.xl))

@Composable
private fun MoreChip(count: Int, open: Boolean, onClick: () -> Unit) {
    val label = if (count == 1) stringResource(Res.string.chips_more_filter_one) else stringResource(Res.string.chips_more_filters, count)
    FilterChip(
        open,
        onClick,
        { Text("+$count") },
        Modifier.testTag("chips-more").semantics { contentDescription = label },
        trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HiddenChips(segments: List<ChipSegment>, hidden: Set<Pair<Int, Any>>) {
    segments.forEachIndexed { si, seg ->
        val chips = seg.chips.filter { (si to it.key) in hidden }
        if (chips.isEmpty()) return@forEachIndexed
        seg.title?.let { t ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                seg.help?.let { HelpButton(t, it, Modifier.padding(start = Spacing.xs)) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) { chips.forEach { it.content() } }
    }
}
