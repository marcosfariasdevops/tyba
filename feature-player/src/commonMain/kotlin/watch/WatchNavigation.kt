package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_missing_book
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_unsupported_item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.LoadFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.positionAt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

fun shouldNavigateToWatchItem(item: ItemRow, visible: ItemRow?): Boolean = visible == null || item.source != visible.source || item.itemId != visible.itemId || item.type != visible.type

private val bookHash = Regex("[0-9a-f]{64}")

/**
 * Follows a watch-together session (docs/watch-together.md): opens the item the session plays in the player or a reader, and says when this device cannot.
 * [hasBookCopy] tells whether this device holds the local book of an id.
 */
@Composable
fun WatchNavigation(player: PlayerUi, session: SessionControl?, notices: Notices, hasBookCopy: suspend (String) -> Boolean) {
    if (session == null) return
    val state = session.state.collectAsStateWithLifecycle().value ?: return
    val item = state.item ?: return
    var missingBook by remember(session, item.source, item.itemId) { mutableStateOf(false) }
    // why: a new lookup lambda must not reopen the item the session plays
    val currentHasBookCopy by rememberUpdatedState(hasBookCopy)
    LaunchedEffect(session, item.source, item.itemId, item.type) {
        when (item.type) {
            ContentType.VIDEO, ContentType.MUSIC, ContentType.LIVE -> {
                val current = player.controller.nowPlaying.value?.item
                // why: returning to a player item closes any reader overlay, even when that item is still loaded
                player.reading = null
                player.readingBook = null
                // why: the fallback opens only a different item. The playback coordinator owns the load once present.
                if (shouldNavigateToWatchItem(item, current)) {
                    player.controller.open(item.toPlayItem(), state.positionAt(session.sessionNow() ?: state.atMillis))
                }
                player.expanded = true
            }

            ContentType.COMIC -> {
                if (player.expanded || shouldNavigateToWatchItem(item, player.reading)) {
                    player.openSessionReader(item.toPlayItem(), state)
                }
            }

            ContentType.BOOK -> {
                val missing = item.source == LOCAL_SOURCE && (!bookHash.matches(item.itemId) || !currentHasBookCopy(item.itemId))
                if (missing) {
                    missingBook = true
                    session.ready(Readiness.Failed(LoadFailure.NOT_FOUND))
                } else if (player.expanded || shouldNavigateToWatchItem(item, player.readingBook)) {
                    player.openSessionReader(item.toPlayItem(), state)
                }
            }

            ContentType.PODCAST, ContentType.AUDIOBOOK -> {
                notices.show(getString(PlayerRes.string.watch_unsupported_item))
                session.ready(Readiness.Failed(LoadFailure.OTHER))
            }
        }
    }
    if (missingBook) {
        val close = { missingBook = false }
        AlertDialog(
            onDismissRequest = close,
            title = { Text(stringResource(PlayerRes.string.watch_missing_book)) },
            confirmButton = { TextButton(close) { Text(stringResource(CoreRes.string.common_close)) } },
        )
    }
}
