package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library

/**
 * Pull to refresh with the loading indicator the Feed uses (docs/ui.md). [onRefresh] starts the screen's own network refresh and
 * [refreshing] says while it runs; with [enabled] false the content sits in the box with no gesture, for a screen that only
 * has something to refresh sometimes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RefreshBox(refreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        refreshing,
        onRefresh,
        modifier.fillMaxSize(),
        state = state,
        enabled = enabled,
        indicator = { PullToRefreshDefaults.LoadingIndicator(state, refreshing, Modifier.align(Alignment.TopCenter)) },
    ) {
        // why: a mouse wheel at the top of a list is not a pull (grill Q4), but Material reads its leftover as a drag.
        val wheel = remember { WheelGuard() }
        Box(Modifier.fillMaxSize().pointerInput(Unit) { wheel.watch(this) }.nestedScroll(wheel)) { content() }
    }
}

/**
 * Nested-scroll connection that swallows what a list leaves over after a mouse wheel, so the pull-to-refresh above it never
 * sees it. It only consumes in [onPostScroll] and the flings, never in the pre-scroll, so the list keeps every scroll it needs.
 */
private class WheelGuard : NestedScrollConnection {
    private var wheel = false

    suspend fun watch(scope: androidx.compose.ui.input.pointer.PointerInputScope) = scope.awaitPointerEventScope {
        while (true) {
            when (awaitPointerEvent(PointerEventPass.Initial).type) {
                PointerEventType.Scroll -> wheel = true
                PointerEventType.Press -> wheel = false
            }
        }
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = if (wheel) available else Offset.Zero
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = if (wheel) available else Velocity.Zero
}

/**
 * [RefreshBox] over the feed round every subscription list shares: pulling starts a smart round and shows while one runs. A screen on a
 * ViewModel takes [RefreshBox] itself, with `FeedRepository.updates`' running flag in its state and `refreshLater` as the refresh.
 */
@Composable
internal fun RoundRefreshBox(library: Library, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val updates by library.feed.updates.collectAsState()
    RefreshBox(updates.running, { library.feed.refreshLater() }, modifier, content = content)
}
