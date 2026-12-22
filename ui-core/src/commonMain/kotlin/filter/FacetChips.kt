package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HelpButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_hidden
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_shown
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_tap_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_tap_hide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_tap_show
import org.jetbrains.compose.resources.stringResource

/**
 * What a tap on a value of the filter editor does (docs/ui.md): show only it ([Polarity.INCLUDE], where every opening of the editor starts) or hide it. The list
 * holds this and not its editor, so the choice stays when the pane turns into the sheet; [open] says whether the editor shows.
 */
@Composable
fun rememberFilterTap(open: Boolean): MutableState<Polarity> = rememberSaveable(open) { mutableStateOf(Polarity.INCLUDE) }

/** The editor's one switch between showing only and hiding what is tapped: it changes no value by itself. [tag] names the list in the test tags. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FilterTapSwitch(tap: Polarity, tag: String, onTap: (Polarity) -> Unit, modifier: Modifier = Modifier) {
    val show = tap == Polarity.INCLUDE
    // why: a label that takes two lines at a large font makes both buttons as tall
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        // why: a check beside an unselected button would read as selected, so it goes with the selection
        TapButton(show, stringResource(CoreRes.string.filter_tap_show), Icons.Default.Check.takeIf { show }, ButtonGroupDefaults.connectedLeadingButtonShapes(), "$tag-filter-tap-show") { onTap(Polarity.INCLUDE) }
        TapButton(!show, stringResource(CoreRes.string.filter_tap_hide), Icons.Outlined.VisibilityOff, ButtonGroupDefaults.connectedTrailingButtonShapes(), "$tag-filter-tap-hide") { onTap(Polarity.EXCLUDE) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RowScope.TapButton(on: Boolean, label: String, icon: ImageVector?, shapes: ToggleButtonShapes, testTag: String, onPick: () -> Unit) = ToggleButton(
    on,
    { onPick() },
    Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).testTag(testTag).semantics { role = Role.RadioButton },
    shapes = shapes,
    colors = ToggleButtonDefaults.toggleButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
    contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.xs),
) {
    if (icon != null) {
        Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    }
    Text(label, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** The facet [title] of the editor over its values as [chips], with what it means behind a [help] button and a [note] on what it cannot do. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FacetGroup(title: String, modifier: Modifier = Modifier, help: String? = null, note: String? = null, chips: @Composable () -> Unit) = Column(modifier.fillMaxWidth().padding(top = Spacing.sm)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (help != null) HelpButton(title, help, Modifier.padding(start = Spacing.xs))
    }
    if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    // why: a chip's 48 dp target is taller than the chip, so the rows need no gap of their own and no target covers another
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) { chips() }
}

/**
 * The value [label] of a facet in the editor: shown only ([Polarity.INCLUDE], a check), hidden ([Polarity.EXCLUDE], struck through with a crossed eye, in the
 * error colours) or neither (null). A click does what [tap] says, or lifts the value where it already holds that; the state and the click are both said in words.
 */
@Composable
fun FacetValueChip(label: String, polarity: Polarity?, tap: Polarity, testTag: String, modifier: Modifier = Modifier, enabled: Boolean = true, onSet: (Polarity?) -> Unit) {
    val hidden = polarity == Polarity.EXCLUDE
    val state = polarity?.let { stringResource(if (hidden) CoreRes.string.filter_hidden else CoreRes.string.filter_shown) }
    val action = stringResource(
        when {
            polarity == tap -> CoreRes.string.filter_tap_clear
            tap == Polarity.INCLUDE -> CoreRes.string.filter_tap_show
            else -> CoreRes.string.filter_tap_hide
        },
    )
    FilterChip(
        selected = polarity != null,
        onClick = { onSet(if (polarity == tap) null else tap) },
        label = { Text(label, textDecoration = if (hidden) TextDecoration.LineThrough else null, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = modifier.testTag(testTag).semantics {
            if (state != null) stateDescription = state
            if (enabled) onClick(action, null)
        },
        enabled = enabled,
        leadingIcon = if (polarity == null) {
            null
        } else {
            { Icon(if (hidden) Icons.Outlined.VisibilityOff else Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        },
        colors = if (hidden) {
            FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        } else {
            FilterChipDefaults.filterChipColors()
        },
    )
}
