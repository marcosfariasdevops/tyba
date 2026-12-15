package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin

/**
 * Material's [ListItem] on a screen's grid margin: a list of entries stands on the same edge as the grid beside it.
 * The item keeps its own 16dp padding, so only what the margin has beyond that is added; [modifier] (tag, click, gestures) lands on the item.
 */
@Composable
internal fun GridListItem(
    headline: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    overline: (@Composable () -> Unit)? = null,
    supporting: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) = Box(Modifier.fillMaxWidth().padding(horizontal = (LocalGridMargin.current - 16.dp).coerceAtLeast(0.dp))) {
    ListItem(
        headline,
        modifier.fillMaxWidth(),
        overline,
        supporting,
        leading,
        trailing,
        ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
