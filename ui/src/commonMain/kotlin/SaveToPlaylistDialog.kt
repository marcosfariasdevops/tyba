package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.addToPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.createPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.playlists
import io.gitlab.marcosfariasdev.tyba.core.library.playlistsContaining
import io.gitlab.marcosfariasdev.tyba.core.library.setInPlaylist
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SaveToPlaylistDialog(item: PlayItem, onDismiss: () -> Unit) {
    val library = LocalPlayerUi.current.library
    val scope = rememberCoroutineScope()
    val playlists by remember(library) { library.playlists() }.collectAsState(emptyList())
    val containing by remember(library, item) { library.playlistsContaining(item) }.collectAsState(emptySet())
    var naming by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.playlists_save_to), Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                // why: Liked, Disliked and Watch later have their own controls next to Save
                playlists.filter { !it.playlist.synced && it.playlist.builtin == null }.forEach { s ->
                    val id = s.playlist.id
                    val on = id in containing
                    Row(
                        Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { scope.launch { library.setInPlaylist(id, item, !on) } },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(on, null)
                        Text(playlistLabel(s.playlist))
                    }
                }
                TextButton({ naming = true }) {
                    Icon(Icons.Default.Add, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(Res.string.playlists_new))
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(Res.string.playlists_done)) } },
    )
    if (naming) {
        PlaylistNameDialog(stringResource(Res.string.playlists_new), "", stringResource(Res.string.playlists_create), onConfirm = { name ->
            scope.launch { val id = library.createPlaylist(name); library.addToPlaylist(id, item) }
        }, onDismiss = { naming = false })
    }
}
