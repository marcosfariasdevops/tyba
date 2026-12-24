package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * A run of a list pane's sections in one rounded container, each its own tile split by a 2dp gap (Material 3 Expressive's segmented list). [label] names it to a
 * screen reader where no [SectionListHeading] stands over it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SectionGroup(modifier: Modifier = Modifier, label: String? = null, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().then(
        if (label == null) {
            Modifier
        } else {
            Modifier.semantics {
                isTraversalGroup = true
                contentDescription = label
                heading()
            }
        },
    ),
    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
) { SegmentedTiles { content() } }

/** One of a list pane's sections (docs/ui.md: Library's, the categories of Settings), with the [count] of what it holds; the open one is a pill. A screen reader reads [description] in the place of the label. */
@Composable
fun SectionItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, count: Int? = null, description: String? = null) {
    val (tile, place) = rememberTileShape()
    val scheme = MaterialTheme.colorScheme
    val shape = if (selected) CircleShape else tile
    Surface(
        selected,
        onClick,
        place.fillMaxWidth().heightIn(min = Sizes.touchTarget).semantics {
            role = Role.RadioButton
            if (description != null) contentDescription = description
        },
        shape = shape,
        color = if (selected) scheme.secondaryContainer else scheme.surfaceContainer,
        contentColor = if (selected) scheme.onSecondaryContainer else scheme.onSurface,
    ) {
        SectionLine(icon, if (selected) LocalContentColor.current else scheme.onSurfaceVariant) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            if (count != null) Text(count.toString(), style = MaterialTheme.typography.labelLarge, color = if (selected) LocalContentColor.current else scheme.onSurfaceVariant)
        }
    }
}

/** A [SectionItem] of a list that has the window to itself: a button that opens the section, as there is none beside it to be the selected one, with a line on what it holds ([supporting]). */
@Composable
fun SectionButton(label: String, icon: ImageVector, onClick: () -> Unit, supporting: String? = null) {
    val (tile, place) = rememberTileShape()
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick,
        place.fillMaxWidth().heightIn(min = if (supporting == null) Sizes.touchTarget else TWO_LINES).semantics { role = Role.Button },
        shape = tile,
        color = scheme.surfaceContainer,
        contentColor = scheme.onSurface,
    ) {
        SectionLine(icon, scheme.onSurfaceVariant) {
            Column(Modifier.weight(1f)) {
                Text(label, style = if (supporting == null) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyLarge)
                if (supporting != null) Text(supporting, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
    }
}

/** A section as a tile of a grid, for a list that has the window to itself, with the [count] of what it holds. */
@Composable
fun SectionTile(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier, count: Int? = null) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick,
        modifier.heightIn(min = TILE).semantics(mergeDescendants = true) { role = Role.Button },
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainer,
        contentColor = scheme.onSurface,
    ) {
        // why: two tiles stand side by side on the narrowest phones, so theirs is a closer line than a section's
        Row(Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = scheme.onSurfaceVariant)
            Text(label, Modifier.weight(1f).padding(start = Spacing.md, end = Spacing.xs), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (count != null) Text(count.toString(), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        }
    }
}

/** The height of a tile of a [SectionTile] grid. */
private val TILE = 52.dp

/** The height of Material's list item of two lines. */
private val TWO_LINES = 72.dp

@Composable
private fun SectionLine(icon: ImageVector, tint: Color, content: @Composable RowScope.() -> Unit) = Row(
    Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
    Arrangement.spacedBy(Spacing.lg),
    Alignment.CenterVertically,
) {
    Icon(icon, null, tint = tint)
    content()
}

/** The name of a group of a list pane's sections, over its items. */
@Composable
fun SectionListHeading(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier.padding(start = Spacing.lg, bottom = Spacing.xs).semantics { heading() },
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.primary,
)
