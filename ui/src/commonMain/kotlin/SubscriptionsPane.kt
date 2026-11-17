package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.addRssFeed
import io.gitlab.marcosfariasdev.tyba.core.library.groupsBySubscription
import io.gitlab.marcosfariasdev.tyba.core.library.key
import io.gitlab.marcosfariasdev.tyba.core.download.setAlwaysArchive
import io.gitlab.marcosfariasdev.tyba.core.library.setGroupsOf
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun SubscriptionsPane(library: Library) {
    val subs by library.db.subscriptions().observe().collectAsState(emptyList())
    val groups by library.db.groups().observe().collectAsState(emptyList())
    val memberships by library.groupsBySubscription().collectAsState(emptyMap())
    val extensions by library.db.extensions().observeInstalled().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var groupsFor by remember { mutableStateOf<Subscription?>(null) }
    var unsubFor by remember { mutableStateOf<Subscription?>(null) }
    var adding by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        if (subs.isEmpty()) {
            Text(stringResource(Res.string.subs_empty), Modifier.align(Alignment.Center).padding(24.dp))
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(subs, key = { it.source + "\u0000" + it.creatorId }) { sub ->
                    val label = when (sub.source) {
                        RSS_SOURCE -> stringResource(Res.string.subs_source_rss)
                        else -> extensions.firstOrNull { it.id == sub.source }?.name
                            ?: stringResource(Res.string.subs_source_missing, sub.source)
                    }
                    val names = memberships[sub.key].orEmpty().joinToString { it.name }
                    var menu by remember { mutableStateOf(false) }
                    ListItem(
                        headlineContent = { Text(sub.name) },
                        supportingContent = {
                            Column {
                                Text(label)
                                if (names.isNotEmpty()) Text(stringResource(Res.string.subs_groups_line, names))
                                if (sub.alwaysArchiveSinceMillis != null) Text(stringResource(Res.string.subs_always_archive_on))
                            }
                        },
                        trailingContent = {
                            Box {
                                IconButton({ menu = true }) {
                                    Icon(Icons.Default.MoreVert, stringResource(Res.string.subs_more))
                                }
                                DropdownMenu(menu, { menu = false }) {
                                    DropdownMenuItem(
                                        { Text(stringResource(Res.string.subs_groups_menu)) },
                                        { menu = false; groupsFor = sub },
                                    )
                                    DropdownMenuItem(
                                        { Text(stringResource(Res.string.subs_always_archive)) },
                                        { menu = false; scope.launch { library.setAlwaysArchive(sub.key, sub.alwaysArchiveSinceMillis == null) } },
                                        trailingIcon = { Checkbox(sub.alwaysArchiveSinceMillis != null, null) },
                                    )
                                    DropdownMenuItem(
                                        { Text(stringResource(Res.string.subs_unsubscribe)) },
                                        { menu = false; unsubFor = sub },
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { adding = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            icon = { Icon(Icons.Default.Add, null) },
            text = { Text(stringResource(Res.string.subs_add)) },
        )
    }

    groupsFor?.let { sub ->
        var selected by remember(sub) { mutableStateOf(memberships[sub.key].orEmpty().map { it.id }.toSet()) }
        AlertDialog(
            onDismissRequest = { groupsFor = null },
            title = { Text(stringResource(Res.string.subs_groups_title)) },
            text = {
                if (groups.isEmpty()) Text(stringResource(Res.string.subs_groups_none))
                else Column {
                    groups.forEach { g ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(g.id in selected, { on -> selected = if (on) selected + g.id else selected - g.id })
                            Text(g.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton({ scope.launch { library.setGroupsOf(sub.key, selected) }; groupsFor = null }) {
                    Text(stringResource(Res.string.subs_save))
                }
            },
            dismissButton = { TextButton({ groupsFor = null }) { Text(stringResource(Res.string.subs_cancel)) } },
        )
    }

    unsubFor?.let { sub ->
        AlertDialog(
            onDismissRequest = { unsubFor = null },
            title = { Text(stringResource(Res.string.subs_unsub_title)) },
            text = { Text(stringResource(Res.string.subs_unsub_body, sub.name)) },
            confirmButton = {
                TextButton({ scope.launch { library.db.subscriptions().delete(sub.source, sub.creatorId) }; unsubFor = null }) {
                    Text(stringResource(Res.string.subs_unsubscribe))
                }
            },
            dismissButton = { TextButton({ unsubFor = null }) { Text(stringResource(Res.string.subs_cancel)) } },
        )
    }

    if (adding) {
        var url by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!busy) adding = false },
            title = { Text(stringResource(Res.string.subs_add_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        url, { url = it }, Modifier.fillMaxWidth(),
                        label = { Text(stringResource(Res.string.subs_add_url)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    if (busy) CircularProgressIndicator(Modifier.padding(top = 12.dp))
                    error?.let {
                        Text(
                            stringResource(Res.string.subs_add_error, it),
                            Modifier.padding(top = 8.dp),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    {
                        busy = true; error = null
                        scope.launch {
                            try {
                                library.addRssFeed(url.trim())
                                adding = false
                            } catch (e: Exception) {
                                error = e.message ?: e.toString()
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = url.isNotBlank() && !busy,
                ) { Text(stringResource(Res.string.subs_add_button)) }
            },
            dismissButton = { TextButton({ adding = false }, enabled = !busy) { Text(stringResource(Res.string.subs_cancel)) } },
        )
    }
}
