package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** The colours of the circles behind the icons of a [SectionGroup], so the groups of a list are told apart at a glance. */
enum class SectionTone { PRIMARY, TERTIARY, SECONDARY, NEUTRAL }

private val LocalSectionTone = staticCompositionLocalOf { SectionTone.PRIMARY }

/**
 * A run of a list pane's sections in one rounded container, each its own tile split by a 2dp gap (Material 3 Expressive's segmented list), with their icons in the
 * colours of [tone]. [label] names it to a screen reader where no [SectionListHeading] stands over it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SectionGroup(tone: SectionTone, modifier: Modifier = Modifier, label: String? = null, content: @Composable ColumnScope.() -> Unit) = Column(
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
) { CompositionLocalProvider(LocalSectionTone provides tone) { SegmentedTiles { content() } } }

/** One of a list pane's sections (docs/ui.md: Library's, the categories of Settings), with a line on what it holds ([supporting]) and the [count] of it; the open one is filled. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SectionItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, supporting: String? = null, count: Int? = null, modifier: Modifier = Modifier) {
    val (tile, place) = rememberTileShape()
    SegmentedListItem(
        selected,
        onClick,
        ListItemDefaults.shapes(shape = tile, selectedShape = MaterialTheme.shapes.largeIncreased),
        place.fillMaxWidth().then(modifier),
        leadingContent = { SectionIcon(icon, selected) },
        trailingContent = count?.let { { Text(it.toString()) } },
        supportingContent = supporting?.let { { SectionHint(it) } },
        verticalAlignment = Alignment.CenterVertically,
        colors = sectionColors(),
        contentPadding = sectionPadding(supporting != null),
    ) { Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) }
}

/** A [SectionItem] of a list that has the window to itself: a button that opens the section, as there is none beside it to be the selected one. [badge] draws the count as what waits for the user. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SectionButton(label: String, icon: ImageVector, onClick: () -> Unit, supporting: String? = null, count: Int? = null, badge: Boolean = false, modifier: Modifier = Modifier) {
    val (tile, place) = rememberTileShape()
    SegmentedListItem(
        onClick,
        ListItemDefaults.shapes(shape = tile),
        place.fillMaxWidth().then(modifier).semantics { role = Role.Button },
        leadingContent = { SectionIcon(icon, selected = false) },
        trailingContent = count?.let { { if (badge) CountBadge(it) else Text(it.toString()) } },
        supportingContent = supporting?.let { { SectionHint(it) } },
        verticalAlignment = Alignment.CenterVertically,
        colors = sectionColors(),
        contentPadding = sectionPadding(supporting != null),
    ) { Text(label, fontWeight = FontWeight.Medium) }
}

// why: the icon's circle is 40dp, so this keeps a tile at the height Material gives a list item: 56dp with one line and 72dp with two
private fun sectionPadding(twoLines: Boolean) = PaddingValues(horizontal = Spacing.lg, vertical = if (twoLines) Spacing.lg else Spacing.sm)

/** The circle behind a section's icon. */
private val IconCircle = 40.dp

// why: Material's badge sets its label smaller than the least text the app draws
@Composable
private fun CountBadge(count: Int) = Badge(containerColor = MaterialTheme.colorScheme.primary) { Text(count.toString(), style = MaterialTheme.typography.labelMedium) }

@Composable
private fun SectionHint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun sectionColors(): ListItemColors {
    val scheme = MaterialTheme.colorScheme
    return ListItemDefaults.segmentedColors(
        containerColor = scheme.surfaceContainerHigh,
        selectedContainerColor = scheme.secondaryContainer,
        selectedContentColor = scheme.onSecondaryContainer,
        selectedTrailingContentColor = scheme.onSecondaryContainer,
        selectedSupportingContentColor = scheme.onSecondaryContainer,
    )
}

@Composable
private fun SectionIcon(icon: ImageVector, selected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val (circle, ink) = if (selected) {
        scheme.primary to scheme.onPrimary
    } else {
        when (LocalSectionTone.current) {
            SectionTone.PRIMARY -> scheme.primaryContainer to scheme.onPrimaryContainer
            SectionTone.TERTIARY -> scheme.tertiaryContainer to scheme.onTertiaryContainer
            SectionTone.SECONDARY -> scheme.secondaryContainer to scheme.onSecondaryContainer
            SectionTone.NEUTRAL -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
        }
    }
    Box(Modifier.size(IconCircle).background(circle, CircleShape), Alignment.Center) { Icon(icon, null, tint = ink) }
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

/** The name of a group of a list pane's sections, over its items. */
@Composable
fun SectionListHeading(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier.padding(start = Spacing.lg, bottom = Spacing.sm).semantics { heading() },
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)
