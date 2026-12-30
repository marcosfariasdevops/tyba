package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import org.jetbrains.compose.resources.stringResource

/** The top of an import's dialog: close and the one [action] of the moment, over its [title]. */
@Composable
internal fun ImportBar(title: String, onClose: () -> Unit, action: @Composable () -> Unit = {}) = Column(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.sm),
) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        IconButton(onClose) { Icon(Icons.Default.Close, stringResource(CoreRes.string.common_close)) }
        action()
    }
    // why: a line of its own, since large text on a small phone leaves no room for a word between the two buttons
    Text(title, Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.xs), style = MaterialTheme.typography.titleLarge)
}

@Composable
internal fun Note(text: String, modifier: Modifier = Modifier, error: Boolean = false) = Text(
    text,
    modifier.fillMaxWidth().padding(horizontal = Spacing.lg).padding(bottom = Spacing.sm),
    color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.bodyMedium,
)

/** Material's segmented list: the group's outer corners large, a small gap between its tiles. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Tiles(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.lg).clip(MaterialTheme.shapes.largeIncreased),
    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    content = content,
)

// why: SettingsGroup's tiles have the colour of a page, which a dialog's own surface hides
@Composable
internal fun Tile(title: String, modifier: Modifier = Modifier, below: String? = null, leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) = ListItem(
    { Text(title) },
    Modifier.clip(MaterialTheme.shapes.extraSmall).then(modifier),
    supportingContent = below?.let { { Text(it) } },
    leadingContent = leading,
    trailingContent = trailing,
    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
)
