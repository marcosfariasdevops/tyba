package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources

/** The Library card badge of a synced playlist, top-left of the mosaic: the sync icon and [extensionId]'s [icon] (`InstalledSources.extensionIcons`). */
@Composable
internal fun SyncedBadge(extensionId: String?, icon: ByteArray?, modifier: Modifier = Modifier) {
    Surface(modifier.padding(6.dp).clearAndSetSemantics {}, MaterialTheme.shapes.small, MaterialTheme.colorScheme.tertiary) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Sync, null, Modifier.size(14.dp), MaterialTheme.colorScheme.onTertiary)
            if (extensionId != null) ExtensionIcon(extensionId, icon, 14.dp)
        }
    }
}
