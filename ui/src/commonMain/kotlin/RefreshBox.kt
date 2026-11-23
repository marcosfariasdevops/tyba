package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.refreshLater

/**
 * Pull to refresh with the loading indicator the Feed uses (ADR 0051). [onRefresh] starts the screen's own network refresh and
 * [refreshing] says while it runs; with [enabled] false the content sits in the box with no gesture, for a screen that only
 * has something to refresh sometimes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RefreshBox(refreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier.fillMaxSize(), enabled: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        refreshing, onRefresh, modifier, state = state, enabled = enabled,
        indicator = { PullToRefreshDefaults.LoadingIndicator(state, refreshing, Modifier.align(Alignment.TopCenter)) },
        content = content,
    )
}

/** [RefreshBox] over the feed round every subscription list shares: pulling starts a smart round and shows while one runs. */
@Composable
internal fun RoundRefreshBox(library: Library, modifier: Modifier = Modifier.fillMaxSize(), content: @Composable BoxScope.() -> Unit) {
    val updates by library.updates.collectAsState()
    RefreshBox(updates.running, { library.refreshLater() }, modifier, content = content)
}
