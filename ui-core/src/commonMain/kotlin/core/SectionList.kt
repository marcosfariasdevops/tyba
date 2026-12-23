package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// why: a drawer's 56dp rows would push the last of fourteen sections out of an expanded window; a mouse needs 44dp (A11Y-48), a finger 48dp
private val itemHeight @Composable get() = if (LocalDesktop.current) 44.dp else Sizes.touchTarget

// why: from this font size on, a name of two words can be wider than the pane
private const val LARGE_TEXT = 1.3f

/** One of a list pane's sections (docs/ui.md: Library's, the categories of Settings), with the [count] of what it holds. */
@Composable
fun SectionItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, count: Int? = null) {
    val style = MaterialTheme.typography.labelLarge
    // why: with large text a name goes on to a second line rather than losing its end
    val large = LocalDensity.current.fontScale >= LARGE_TEXT
    NavigationDrawerItem(
        label = { Text(label, if (large) Modifier.padding(vertical = Spacing.xs) else Modifier, style = if (selected) style.copy(fontWeight = FontWeight.SemiBold) else style, maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis) },
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, null) },
        badge = count?.let { { Text(it.toString(), style = style) } },
        modifier = (if (large) Modifier.heightIn(min = itemHeight) else Modifier.height(itemHeight)).semantics { role = Role.RadioButton },
    )
}

/** A [SectionItem] of a list that has the window to itself: a button that opens the section, as there is none beside it to be the selected one. */
@Composable
fun SectionButton(label: String, icon: ImageVector, onClick: () -> Unit) = Surface(onClick, Modifier.fillMaxWidth().heightIn(min = itemHeight).semantics { role = Role.Button }, shape = CircleShape, color = Color.Transparent) {
    // why: Material's drawer item, whose look this keeps: 16dp, a 24dp icon, 12dp, the label
    Row(Modifier.padding(start = Spacing.lg, top = Spacing.xs, end = Spacing.xl, bottom = Spacing.xs), Arrangement.spacedBy(Spacing.md), Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** The name of a group of a list pane's sections, over its items. */
@Composable
fun SectionListHeading(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.labelLarge) = Text(
    text,
    modifier.padding(start = Spacing.lg, bottom = Spacing.xs).semantics { heading() },
    style = style,
    color = MaterialTheme.colorScheme.primary,
)
