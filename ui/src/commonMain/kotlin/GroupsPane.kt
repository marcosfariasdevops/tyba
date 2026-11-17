package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import io.gitlab.marcosfariasdev.tyba.core.library.Group
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.GroupMember
import io.gitlab.marcosfariasdev.tyba.core.library.SubKey
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.alsoIn
import io.gitlab.marcosfariasdev.tyba.core.library.createGroup
import io.gitlab.marcosfariasdev.tyba.core.library.deleteGroup
import io.gitlab.marcosfariasdev.tyba.core.library.moveGroup
import io.gitlab.marcosfariasdev.tyba.core.library.updateGroup
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private fun typeRes(t: ContentType): StringResource = when (t) {
    ContentType.VIDEO -> Res.string.groups_type_video
    ContentType.LIVE -> Res.string.groups_type_live
    ContentType.PODCAST -> Res.string.groups_type_podcast
}

@Composable
fun GroupsPane(library: Library) {
    val groups by remember { library.db.groups().observe() }.collectAsState(emptyList())
    val members by remember { library.db.groups().observeMembers() }.collectAsState(emptyList())
    val subs by remember { library.db.subscriptions().observe() }.collectAsState(emptyList())
    val installed by remember { library.db.extensions().observeInstalled() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Group?>(null) }
    var isNew by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Group?>(null) }

    val ed = editing
    if (ed != null) {
        GroupEditor(
            library, ed, isNew, groups, members, subs,
            installed.associate { it.id to it.name },
        ) { editing = null }
        return
    }

    val rssLabel = stringResource(Res.string.groups_source_rss)
    fun label(source: String) = if (source == "rss") rssLabel else installed.firstOrNull { it.id == source }?.name ?: source
    val allLabel = stringResource(Res.string.groups_all_channels)
    val noneLabel = stringResource(Res.string.groups_no_channels)
    val oneLabel = stringResource(Res.string.groups_one_channel)

    Box(Modifier.fillMaxSize()) {
        if (groups.isEmpty()) {
            Text(stringResource(Res.string.groups_empty), Modifier.padding(16.dp))
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(groups, key = { it.id }) { g ->
                    val i = groups.indexOf(g)
                    val count = members.count { it.groupId == g.id }
                    val channels = when {
                        g.allChannels -> allLabel
                        count == 0 -> noneLabel
                        count == 1 -> oneLabel
                        else -> stringResource(Res.string.groups_n_channels, count)
                    }
                    val typeNames = g.types.map { stringResource(typeRes(it)) }
                    val parts = listOfNotNull(
                        channels,
                        if (typeNames.isEmpty()) null else stringResource(Res.string.groups_types_summary, typeNames.joinToString()),
                        if (g.sources.isEmpty()) null else stringResource(Res.string.groups_sources_summary, g.sources.joinToString { label(it) }),
                    )
                    ListItem(
                        headlineContent = { Text(g.name) },
                        supportingContent = { Text(parts.joinToString(" · ")) },
                        trailingContent = {
                            Row {
                                IconButton({ scope.launch { library.moveGroup(g.id, i - 1) } }, enabled = i > 0) {
                                    Icon(Icons.Default.KeyboardArrowUp, stringResource(Res.string.groups_move_up))
                                }
                                IconButton({ scope.launch { library.moveGroup(g.id, i + 1) } }, enabled = i < groups.lastIndex) {
                                    Icon(Icons.Default.KeyboardArrowDown, stringResource(Res.string.groups_move_down))
                                }
                                IconButton({ editing = g; isNew = false }) { Icon(Icons.Default.Edit, stringResource(Res.string.groups_edit)) }
                                IconButton({ deleting = g }) { Icon(Icons.Default.Delete, stringResource(Res.string.groups_delete)) }
                            }
                        },
                    )
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { editing = Group(name = "", position = groups.size); isNew = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) { Text(stringResource(Res.string.groups_new)) }
    }

    deleting?.let { g ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(Res.string.groups_delete_title)) },
            text = { Text(stringResource(Res.string.groups_delete_body, g.name)) },
            confirmButton = {
                TextButton({ scope.launch { library.deleteGroup(g.id) }; deleting = null }) { Text(stringResource(Res.string.groups_delete_confirm)) }
            },
            dismissButton = { TextButton({ deleting = null }) { Text(stringResource(Res.string.groups_cancel)) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupEditor(
    library: Library,
    start: Group,
    isNew: Boolean,
    groups: List<Group>,
    allMembers: List<GroupMember>,
    subs: List<Subscription>,
    extNames: Map<String, String>,
    close: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(start.name) }
    var types by remember { mutableStateOf(start.types) }
    var sources by remember { mutableStateOf(start.sources) }
    var all by remember { mutableStateOf(start.allChannels) }
    var picked by remember {
        mutableStateOf(allMembers.filter { it.groupId == start.id && !isNew }.map { SubKey(it.source, it.creatorId) }.toSet())
    }
    var error by remember { mutableStateOf<String?>(null) }
    val rssLabel = stringResource(Res.string.groups_source_rss)
    fun label(source: String) = if (source == "rss") rssLabel else extNames[source] ?: source

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.groups_back)) }
            TextButton({
                scope.launch {
                    try {
                        val g = start.copy(name = name, types = types, sources = sources, allChannels = all)
                        if (isNew) library.createGroup(name, types, sources, all, picked) else library.updateGroup(g, picked)
                        close()
                    } catch (e: IllegalArgumentException) {
                        error = e.message
                    }
                }
            }) { Text(stringResource(Res.string.groups_save)) }
        }
        OutlinedTextField(
            name, { name = it; error = null }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(Res.string.groups_name)) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            singleLine = true,
        )
        Text(stringResource(Res.string.groups_content_types), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ContentType.entries.forEach { t ->
                FilterChip(t in types, { types = if (t in types) types - t else types + t }, { Text(stringResource(typeRes(t))) })
            }
        }
        Text(stringResource(Res.string.groups_sources), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            subs.map { it.source }.distinct().forEach { s ->
                FilterChip(s in sources, { sources = if (s in sources) sources - s else sources + s }, { Text(label(s)) })
            }
        }
        Text(stringResource(Res.string.groups_no_selection_any), style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(Res.string.groups_all_channels_switch))
            Switch(all, { all = it })
        }
        if (!all) {
            Text(stringResource(Res.string.groups_channels), style = MaterialTheme.typography.titleSmall)
            LazyColumn(Modifier.weight(1f)) {
                items(subs, key = { "${it.source}/${it.creatorId}" }) { sub ->
                    val key = SubKey(sub.source, sub.creatorId)
                    val also = alsoIn(key, start.id.takeIf { !isNew }, groups, allMembers)
                    ListItem(
                        headlineContent = { Text(sub.name) },
                        supportingContent = if (also.isEmpty()) null else { { Text(stringResource(Res.string.groups_also_in, also.joinToString())) } },
                        leadingContent = { Checkbox(key in picked, { picked = if (it) picked + key else picked - key }) },
                    )
                }
            }
        }
    }
}
