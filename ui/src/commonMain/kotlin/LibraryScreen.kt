package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun LibraryScreen(library: Library) {
    val groups by library.db.groups().observe().collectAsState(emptyList())
    var groupId by rememberSaveable { mutableStateOf<Long?>(null) }
    if (groupId != null && groups.none { it.id == groupId }) groupId = null
    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(Res.string.nav_library))
        if (groups.isNotEmpty()) GroupTabs(groups.map { it.id to it.name }, groupId) { groupId = it }
        Box(Modifier.weight(1f)) { SubscriptionsPane(library, groupId) }
    }
}

@Composable
internal fun GroupTabs(groups: List<Pair<Long, String>>, selected: Long?, onSelect: (Long?) -> Unit) {
    val index = groups.indexOfFirst { it.first == selected } + 1
    PrimaryScrollableTabRow(selectedTabIndex = index, edgePadding = 0.dp) {
        Tab(index == 0, { onSelect(null) }, text = { Text(stringResource(Res.string.library_all)) })
        groups.forEach { (id, name) -> Tab(selected == id, { onSelect(id) }, text = { Text(name) }) }
    }
}
