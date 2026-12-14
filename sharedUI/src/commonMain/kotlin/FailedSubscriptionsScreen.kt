package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.key
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.failed_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.failed_retry
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.failed_retry_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.failed_retry_ok
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.failed_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_source_missing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsub_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsub_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsubscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsPage
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FailedSubscriptionsScreen(library: Library, onBack: () -> Unit) {
    val failed by remember { library.subscriptions.failed() }.collectAsState(null)
    val extensions = rememberInstalled(library).orEmpty()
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
                        val source = sourceLabel(sub.source, extensions, stringResource(Res.string.subs_source_missing, sub.source))
                        var menu by remember { mutableStateOf(false) }
                        val busy = sub.key.toString() in retrying
                        val items: @Composable ColumnScope.(() -> Unit) -> Unit = { close ->
                            DropdownMenuItem({ Text(stringResource(Res.string.channel_open)) }, {
                                close()
                                shell.nav.openSubscription(sub)
                            })
                            DropdownMenuItem({ Text(stringResource(Res.string.subs_unsubscribe)) }, {
                                close()
                                unsubFor = sub
                            })
                        }
                        ContextMenuBox(items) { right ->
                            SettingRow(
                                sub.name,
                                hint = "$source · ${sub.lastError.orEmpty().lineSequence().first()}",
                                modifier = right.testTag("failed-row"),
                                leading = { Avatar(sub.name, sub.avatar) },
                            ) {
                                if (busy) LoadingIndicator(Modifier.size(Sizes.avatar / 2))
                                TextButton(enabled = !busy, onClick = {
                                    val id = sub.key.toString()
                                    retrying += id
                                    scope.launch {
                                        try {
                                            val err = library.feed.refreshSubscription(sub.source, sub.creatorId)
                                            notices.show(if (err == null) getString(Res.string.failed_retry_ok) else getString(Res.string.failed_retry_failed, err))
                                        } finally {
                                            retrying -= id
                                        }
                                    }
                                }) { Text(stringResource(Res.string.failed_retry)) }
                                Box {
                                    Tip(stringResource(Res.string.common_more)) { IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, stringResource(Res.string.common_more)) } }
                                    DropdownMenu(menu, { menu = false }) { items { menu = false } }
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
            onConfirm = { scope.launch { library.subscriptions.remove(sub.source, sub.creatorId) } },
            onDismiss = { unsubFor = null },
        )
    }
}
