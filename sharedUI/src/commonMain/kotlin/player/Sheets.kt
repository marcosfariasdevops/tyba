package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** A pane lifted as a bottom sheet (the player panel): the sheet's top-rounded shape and colour, under the pane's drag handle too. */
@Composable
@ReadOnlyComposable
internal fun Modifier.levitatedSheet(): Modifier = clip(MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp)))
    .background(MaterialTheme.colorScheme.surfaceContainerLow)
