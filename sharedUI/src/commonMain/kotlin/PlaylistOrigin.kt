package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.origin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.origin_local
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.origin_open_channel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.origin_remote
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.origin_synced
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.time_now
import org.jetbrains.compose.resources.stringResource

internal enum class OriginKind { LOCAL, SYNCED, REMOTE }

internal data class PlaylistOrigin(val kind: OriginKind, val extensionId: String?, val syncedAtMillis: Long?, val channel: ChannelRoute?)

/** [OriginChips] that reads the installed extensions from [library]; a screen on a ViewModel takes the form with [InstalledSources]. */
@Composable
internal fun OriginChips(library: Library, origin: PlaylistOrigin) = OriginChips(origin, InstalledSources(rememberInstalled(library), extensionIcons = rememberExtensionIcons(library)))

/** The channel chip (when the playlist has one) and the status chip: Synced, Remote or Local, with the extension's icon and name from [sources]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OriginChips(origin: PlaylistOrigin, sources: InstalledSources) {
    val shell = LocalShell.current
    val icons = sources.extensionIcons
    val extName = origin.extensionId?.let { id -> LocalExtensionTexts.current.of(id, sources.names[id] ?: id) }.orEmpty()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        origin.channel?.let { c ->
            val name = c.name ?: c.creatorId
            val open = stringResource(Res.string.origin_open_channel, name)
            AssistChip(
                { shell.nav.openChannel(c) },
                { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                Modifier.semantics { contentDescription = open },
                leadingIcon = { Avatar(name, c.avatar, 20.dp) },
            )
        }
        val ext = origin.extensionId
        val scheme = MaterialTheme.colorScheme
        when (origin.kind) {
            OriginKind.SYNCED -> StatusChip(
                scheme.secondaryContainer,
                null,
                Icons.Default.Sync,
                ext,
                icons[ext],
                extName,
                stringResource(Res.string.origin_synced, extName, origin.syncedAtMillis?.let { relativeTime(it) } ?: stringResource(Res.string.time_now)),
            )

            OriginKind.REMOTE -> StatusChip(scheme.secondaryContainer, null, null, ext, icons[ext], extName, stringResource(Res.string.origin_remote, extName))

            OriginKind.LOCAL -> StatusChip(Color.Transparent, BorderStroke(1.dp, scheme.outline), Icons.Default.Edit, null, null, "", stringResource(Res.string.origin_local))
        }
    }
}

// why: not a button, so there is no dead click target
@Composable
private fun RowScope.StatusChip(fill: Color, border: BorderStroke?, icon: ImageVector?, extensionId: String?, extIcon: ByteArray?, extName: String, text: String) {
    // why: the channel AssistChip reserves a 48dp touch target around its 32dp body; centring keeps both chips on one line
    Surface(Modifier.align(Alignment.CenterVertically).height(32.dp), AssistChipDefaults.shape, fill, border = border) {
        Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Icon(icon, null, Modifier.size(18.dp))
            if (extensionId != null) ExtensionIcon(extName, extIcon, if (icon == null) 18.dp else 16.dp)
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** [SyncedBadge] that reads the extension's icon from [library]; a screen on a ViewModel takes the form with the icon. */
@Composable
internal fun SyncedBadge(library: Library, extensionId: String?, modifier: Modifier = Modifier) {
    val icons = rememberExtensionIcons(library)
    SyncedBadge(extensionId, extensionId?.let(icons::get), modifier)
}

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
