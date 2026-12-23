package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfVolume

/** The widest a season's name gets; a longer one is whole in the heading and in the list of a long shelf. */
private val CHIP_NAME_MAX = 240.dp

/** A season on a shelf without covers: a chip with its name and, once started, how far it is watched. A right click opens the menu its heading has. */
@Composable
internal fun SectionChip(b: SeriesBody, st: ShelfState, v: ShelfVolume, actions: VolumeActions?) {
    val context = LocalPlatformContext.current
    val selected = v.id == st.open?.id
    val blurred = b.blurred()
    val hasMenu = hasGroupMenu(st, actions, blurred)
    val watched = if (!blurred && (v.started || v.finished > 0)) volumeState(b, v).label else null
    var menu by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf(false) }
    val pickCover = volumeCoverPicker(b, v)
    Box {
        FilterChip(
            selected,
            { b.shelf?.open(v.id) },
            {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    // why: a block named by two sections differs from the next one at its end, which one line would cut
                    GroupName(b, v, blurred, Modifier.widthIn(max = CHIP_NAME_MAX), maxLines = 2)
                    watched?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
                }
            },
            // why: exactly one season is chosen, and a filter chip calls itself a checkbox
            Modifier.onSecondaryClick { menu = hasMenu }.semantics { role = Role.RadioButton }.testTag("volume-${v.id}"),
            // why: a selection is of the chosen season's episodes, so the row waits until it ends
            enabled = st.selected.isEmpty(),
            leadingIcon = if (selected) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
        )
        DropdownMenu(menu, { menu = false }, Modifier.testTag("volume-menu-${v.id}")) {
            VolumeMenuItems(b, st, v, actions, { menu = false }, { viewing = true }.takeUnless { blurred }, pickCover)
        }
    }
    val art = v.art ?: b.info?.series?.poster
    if (viewing && !blurred) CoverViewer(volumeOwnCover(b, v) ?: art?.let { sourceImageModel(context, it, b.source) }, volumeTitle(b, v), null, null) { viewing = false }
}

/** The loading state of a row of [SectionChip]s. */
@Composable
internal fun SectionChipsSkeleton(inset: Dp = LocalGridMargin.current) {
    Row(
        Modifier.testTag("section-chips-skeleton").fillMaxWidth().clearAndSetSemantics {}.padding(horizontal = inset, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        repeat(3) { SkeletonBlock(Modifier.size(width = 96.dp, height = FilterChipDefaults.Height)) }
    }
}
