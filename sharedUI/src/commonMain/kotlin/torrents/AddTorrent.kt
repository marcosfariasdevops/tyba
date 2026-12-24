package io.gitlab.marcosfariasdev.tyba.sharedui.torrents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.size
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.MAX_TORRENT_FILE_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.MAX_TORRENT_LINK
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.cleanTorrentName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.torrentLink
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_add_action
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_add_file
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_add_file_bad
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_add_link
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_add_link_bad
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_add_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.torrents_turn_on
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_on
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_unavailable
import okio.ByteString.Companion.toByteString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Add torrent: a magnet link or a `.torrent` file, filled in with [opened] when another app sent it. While torrents are off it explains them and offers to
 * turn them on first. [onAdded] gets the id and the name of the torrent; nothing connects before that.
 */
@Composable
internal fun AddTorrentDialog(state: TorrentsUiState, events: TorrentsEvents, opened: TorrentRequest? = null, onAdded: (id: String, title: String?) -> Unit, onDismiss: () -> Unit) {
    when {
        !state.available -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(Res.string.torrents_add)) },
            text = { Text(stringResource(CoreRes.string.torrents_unavailable)) },
            confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
        )

        !state.on -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(CoreRes.string.torrents_on)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { TorrentsWarning(events.settings) } },
            confirmButton = { ConfirmButton(stringResource(Res.string.torrents_turn_on), Icons.Default.Check, events.turnOn) },
            dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
        )

        else -> AddDialog(events, opened, onAdded, onDismiss)
    }
}

/** Add torrent for what came from outside the section: a link or a file another app sent, or a magnet link submitted as a search. */
@Composable
internal fun OpenedTorrentDialog(opened: TorrentRequest, viewModel: TorrentsViewModel = koinViewModel(), onAdded: (id: String, title: String?) -> Unit, onDismiss: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AddTorrentDialog(state, viewModel.events, opened, onAdded, onDismiss)
}

// why: one more than a link may have, so a longer one still reads as wrong and a stranger's megabytes never reach the field
private const val MOST_TYPED = MAX_TORRENT_LINK + 1

@Composable
private fun AddDialog(events: TorrentsEvents, opened: TorrentRequest?, onAdded: (id: String, title: String?) -> Unit, onDismiss: () -> Unit) {
    var text by remember(opened) { mutableStateOf((opened as? TorrentRequest.Link)?.text.orEmpty().take(MOST_TYPED)) }
    var file by remember(opened) { mutableStateOf(opened as? TorrentRequest.File) }
    // why: what is wrong with a torrent could name what is in it, so the dialog only says that it is not one
    val add = rememberActionRunner(describe = { getString(Res.string.torrents_add_file_bad) })
    val link = remember(text) { torrentLink(text) }
    val chosen = file
    val picker = rememberFilePickerLauncher(type = FileKitType.File(extensions = setOf("torrent"))) { picked ->
        if (picked != null) add.run { file = TorrentRequest.File(picked.name, if (picked.size() > MAX_TORRENT_FILE_BYTES) null else picked.readBytes().toByteString()) }
    }
    val fileError = add.error ?: stringResource(Res.string.torrents_add_file_bad).takeIf { chosen != null && chosen.bytes == null }
    AlertDialog(
        onDismissRequest = { if (!add.busy) onDismiss() },
        title = { Text(stringResource(Res.string.torrents_add)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                if (chosen == null) {
                    val bad = text.isNotBlank() && link == null
                    OutlinedTextField(
                        text,
                        { text = it.take(MOST_TYPED) },
                        Modifier.fillMaxWidth().testTag("torrent-link"),
                        label = { Text(stringResource(Res.string.torrents_add_link)) },
                        trailingIcon = if (text.isEmpty()) null else ({ IconAction(Icons.Default.Close, stringResource(CoreRes.string.common_clear), { text = "" }) }),
                        supportingText = if (bad) ({ Text(stringResource(Res.string.torrents_add_link_bad)) }) else null,
                        isError = bad,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                }
                FilledTonalButton({ picker.launch() }, Modifier.fillMaxWidth(), enabled = !add.busy) {
                    Icon(Icons.Outlined.Folder, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(chosen?.name?.let(::cleanTorrentName) ?: stringResource(Res.string.torrents_add_file), maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                }
                fileError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text(stringResource(Res.string.torrents_add_note), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            ConfirmButton(
                stringResource(Res.string.torrents_add_action),
                Icons.Default.Add,
                {
                    add.run {
                        val bytes = chosen?.bytes
                        val id = if (bytes != null) events.addFile(bytes) else events.addLink(link ?: return@run)
                        onDismiss()
                        onAdded(id, link?.name.takeIf { bytes == null })
                    }
                },
                Modifier.testTag("torrent-add"),
                enabled = !add.busy && if (chosen == null) link != null else chosen.bytes != null,
            )
        },
        dismissButton = { TextButton(onDismiss, enabled = !add.busy) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}
