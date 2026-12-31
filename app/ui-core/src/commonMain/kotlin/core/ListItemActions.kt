package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** The buttons at the end of a Material list item, each with the 48dp target it has everywhere else. */
// why: a list item takes its own padding off the target of what stands in its end slot, which leaves buttons side by side 40dp apart
@Composable
fun ListItemActions(modifier: Modifier = Modifier, horizontalArrangement: Arrangement.Horizontal = Arrangement.Start, content: @Composable RowScope.() -> Unit) = CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 48.dp) {
    Row(modifier, horizontalArrangement, Alignment.CenterVertically, content = content)
}
