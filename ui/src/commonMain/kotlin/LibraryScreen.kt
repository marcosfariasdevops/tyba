package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun LibraryScreen(library: Library, onPlay: (PlayItem) -> Unit = {}) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selected) {
            Tab(selected == 0, { selected = 0 }, text = { Text(stringResource(Res.string.library_tab_subscriptions)) })
            Tab(selected == 1, { selected = 1 }, text = { Text(stringResource(Res.string.library_tab_groups)) })
            Tab(selected == 2, { selected = 2 }, text = { Text(stringResource(Res.string.library_tab_history)) })
            Tab(selected == 3, { selected = 3 }, text = { Text(stringResource(Res.string.library_tab_downloads)) })
        }
        Box(Modifier.weight(1f)) {
            when (selected) {
                0 -> SubscriptionsPane(library)
                1 -> GroupsPane(library)
                2 -> HistoryPane(library, onPlay)
                else -> DownloadsPane(library, onPlay)
            }
        }
    }
}
