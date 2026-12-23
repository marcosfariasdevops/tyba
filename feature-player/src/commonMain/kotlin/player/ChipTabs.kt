package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import kotlinx.coroutines.flow.first

/** One choice of [ChipTabs]; [labelModifier] decorates its label (the queue's bounce). */
class ChipTab(val label: String, val modifier: Modifier = Modifier, val labelModifier: Modifier = Modifier)

/**
 * The player page's menus (docs/ui.md): a row of filter chips read as a tab list, one selected and checked. The chips keep their own width, so the row
 * scrolls sideways under its [contentPadding] and brings the selected one into view.
 */
@Composable
fun ChipTabs(tabs: List<ChipTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(0.dp)) {
    val places = remember(tabs.size) { List(tabs.size) { BringIntoViewRequester() } }
    val scroll = rememberScrollState()
    LaunchedEffect(places, selected) {
        // why: before the row is measured there is nowhere to scroll to, and the request would be lost
        snapshotFlow { scroll.maxValue }.first { it != Int.MAX_VALUE }
        places.getOrNull(selected)?.bringIntoView()
    }
    Row(
        modifier.fillMaxWidth().horizontalScroll(scroll).padding(contentPadding).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        tabs.forEachIndexed { i, tab ->
            val on = i == selected
            FilterChip(
                on,
                { onSelect(i) },
                { Text(tab.label, tab.labelModifier, maxLines = 1) },
                // why: a chip reads as a checkbox; clearAndSetSemantics makes each one tab of the group, selected or not
                tab.modifier.bringIntoViewRequester(places[i]).clearAndSetSemantics {
                    role = Role.Tab
                    this.selected = on
                    contentDescription = tab.label
                    onClick {
                        onSelect(i)
                        true
                    }
                },
                leadingIcon = if (on) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
            )
        }
    }
}
