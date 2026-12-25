package io.gitlab.marcosfariasdev.tyba.sharedui.torrents

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentAccess
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.cleanTorrentName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MagnetIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.note
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.bytes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_failed_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_gone
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_gone_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_kept_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_looking
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_looking_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_nobody
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_nobody_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_off_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_other_files
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_remove_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_try_again
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_unnamed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_waiting
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_unavailable
import org.jetbrains.compose.resources.stringResource

/** What the page of a torrent shows of it: the [torrent], null when it is not here, whether this device can open torrents ([available]), whether they are [on], what the network lets them do ([access]) and the link the history or the library has [kept] of it. */
@Immutable
internal data class TorrentPage(val available: Boolean, val torrent: AddedTorrent?, val on: Boolean, val access: TorrentAccess, val kept: TorrentLink? = null)

/** The room of the files while their list is not known: what it waits for, and trying again, or adding the torrent from its kept link, where that can help. */
@Composable
internal fun TorrentWait(page: TorrentPage, onLookAgain: () -> Unit, onAdd: () -> Unit) {
    val note = page.access.note
    val again = NoteAction(Icons.Default.Refresh, stringResource(Res.string.torrents_try_again), onLookAgain)
    when {
        !page.available -> TorrentNote(MagnetIcon, stringResource(CoreRes.string.torrents_unavailable), null)
        page.torrent == null && page.kept == null -> TorrentNote(MagnetIcon, stringResource(Res.string.torrents_gone), stringResource(Res.string.torrents_gone_text))
        !page.on -> TorrentNote(MagnetIcon, stringResource(Res.string.torrents_off), stringResource(Res.string.torrents_off_text))
        page.torrent == null -> TorrentNote(MagnetIcon, stringResource(Res.string.torrents_gone), stringResource(Res.string.torrents_kept_text), NoteAction(Icons.Default.Add, stringResource(Res.string.torrents_add), onAdd))
        page.torrent.search == TorrentSearch.NOBODY -> TorrentNote(Icons.Default.Group, stringResource(Res.string.torrents_nobody), stringResource(Res.string.torrents_nobody_text), again)
        page.torrent.search == TorrentSearch.FAILED -> TorrentNote(Icons.Default.Warning, stringResource(Res.string.torrents_failed), stringResource(Res.string.torrents_failed_text), again)
        page.access.blocked && note != null -> TorrentNote(Icons.Default.WifiOff, stringResource(Res.string.torrents_waiting), stringResource(note))
        else -> TorrentNote(null, stringResource(Res.string.torrents_looking), stringResource(Res.string.torrents_looking_text))
    }
}

/** The button of a [TorrentNote]. */
internal class NoteAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** A title and a text in the middle, under [icon], or a loading indicator with null. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TorrentNote(icon: ImageVector?, title: String, text: String?, action: NoteAction? = null) = Column(
    Modifier.fillMaxWidth().padding(horizontal = Spacing.xxl, vertical = 64.dp).semantics { liveRegion = LiveRegionMode.Polite },
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
) {
    if (icon == null) LoadingIndicator(Modifier.size(48.dp)) else Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(title, Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    if (text != null) Text(text, Modifier.widthIn(max = Sizes.textMax), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    if (action != null) {
        FilledTonalButton(action.onClick, Modifier.padding(top = Spacing.md)) {
            Icon(action.icon, null, Modifier.padding(end = ButtonDefaults.IconSpacing).size(ButtonDefaults.IconSize))
            Text(action.label)
        }
    }
}

/** The files of a torrent that Tyba cannot play, closed until asked for. */
@Composable
internal fun OtherFiles(files: List<TorrentFile>, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(modifier.fillMaxWidth().testTag("other-files"), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }.heightIn(min = 56.dp).padding(horizontal = Spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(Res.string.torrents_other_files), style = MaterialTheme.typography.titleSmall)
                Text("${files.size} · ${bytes(files.sumOf { it.size })}", Modifier.weight(1f), color = quiet, style = MaterialTheme.typography.bodySmall)
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = quiet)
            }
            if (open) {
                files.take(MOST_FILES).forEach { file ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        Text(cleanTorrentName(file.path.substringAfterLast('/')).orEmpty(), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.MiddleEllipsis, style = MaterialTheme.typography.bodyMedium)
                        Text(bytes(file.size), color = quiet, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Box(Modifier.size(Spacing.sm))
            }
        }
    }
}

// why: the rows are not lazy, and a torrent can list thousands of files that nothing here can open
private const val MOST_FILES = 100

/** Asks before the torrent called [name] is forgotten. */
@Composable
internal fun RemoveTorrentDialog(name: String, onRemove: () -> Unit, onDismiss: () -> Unit) = ConfirmDialog(
    title = stringResource(Res.string.torrents_remove),
    text = stringResource(Res.string.torrents_remove_text, name.ifEmpty { stringResource(Res.string.torrents_unnamed) }),
    confirmLabel = stringResource(Res.string.torrents_remove),
    destructive = true,
    onConfirm = onRemove,
    onDismiss = onDismiss,
)
