package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.key
import io.gitlab.marcosfariasdev.tyba.core.library.refreshSubscription
import io.gitlab.marcosfariasdev.tyba.core.library.unsubscribe
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FailedSubscriptionsScreen(library: Library, onBack: () -> Unit) {
    val failed by remember { library.db.subscriptions().observeFailed() }.collectAsState(null)
    val extensions by remember { library.db.extensions().observeInstalled() }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val shell = LocalShell.current
    var retrying by remember { mutableStateOf(emptySet<String>()) }
    var unsubFor by remember { mutableStateOf<Subscription?>(null) }

    androidx.compose.foundation.layout.Column {
        AppBar(stringResource(Res.string.failed_title), onBack)
        val list = failed
        when {
            list == null -> {}
            list.isEmpty() -> EmptyState(Icons.Default.CheckCircle, stringResource(Res.string.failed_empty))
            else -> SettingsPage {
                SettingsGroup {
                    for (sub in list) {
                        val source = when (sub.source) {
                            RSS_SOURCE -> stringResource(Res.string.source_rss)
                            else -> extensions.firstOrNull { it.id == sub.source }?.name ?: stringResource(Res.string.subs_source_missing, sub.source)
                        }
                        var menu by remember { mutableStateOf(false) }
                        val busy = sub.key.toString() in retrying
                        SettingRow(
                            sub.name,
                            hint = "$source · ${sub.lastError.orEmpty().lineSequence().first()}",
                            modifier = Modifier.testTag("failed-row"),
                            leading = { Avatar(sub.name, sub.avatar) },
                        ) {
                            if (busy) LoadingIndicator(Modifier.size(Sizes.avatar / 2))
                            TextButton(enabled = !busy, onClick = {
                                val id = sub.key.toString()
                                retrying += id
                                scope.launch {
                                    try {
                                        val err = library.refreshSubscription(sub.source, sub.creatorId)
                                        notices.show(if (err == null) getString(Res.string.failed_retry_ok) else getString(Res.string.failed_retry_failed, err))
                                    } finally { retrying -= id }
                                }
                            }) { Text(stringResource(Res.string.failed_retry)) }
                            Box {
                                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, stringResource(Res.string.common_more)) }
                                DropdownMenu(menu, { menu = false }) {
                                    DropdownMenuItem({ Text(stringResource(Res.string.channel_open)) }, { menu = false; shell.openChannel(ChannelRoute(sub.source, sub.creatorId, sub.name, sub.avatar)) })
                                    DropdownMenuItem({ Text(stringResource(Res.string.subs_unsubscribe)) }, { menu = false; unsubFor = sub })
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    unsubFor?.let { sub ->
        ConfirmDialog(
            title = stringResource(Res.string.subs_unsub_title),
            text = stringResource(Res.string.subs_unsub_body, sub.name),
            confirmLabel = stringResource(Res.string.subs_unsubscribe),
            destructive = true,
            onConfirm = { scope.launch { library.unsubscribe(sub.source, sub.creatorId) } },
            onDismiss = { unsubFor = null },
        )
    }
}
