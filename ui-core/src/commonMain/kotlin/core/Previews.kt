package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_tab_empty
import org.jetbrains.compose.resources.stringResource

@Preview
@Composable
private fun EmptyStatePreview() = TybaTheme {
    Surface {
        EmptyState(Icons.Outlined.VideoLibrary, stringResource(CoreRes.string.channel_tab_empty))
    }
}

@Preview
@Composable
private fun RowsPreview() = TybaTheme(colors = TybaLight) {
    Surface {
        Column(Modifier.padding(16.dp)) {
            Avatar("Tyba", null)
            SkeletonCard()
        }
    }
}
