package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.failed_empty
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.failed_retry
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.failed_retry_failed
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.failed_retry_ok
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_source_missing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.setupMissing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContextMenuBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SetUpSource
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.diagnosticFor
import io.gitlab.marcosfariasdev.tyba.sharedui.core.show
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.failed_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsubscribe
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Failed subscriptions (docs/ui.md): the channels whose last refresh failed, each retried or unsubscribed from. Its state is [viewModel]'s. */
@Composable
fun FailedSubscriptionsScreen(onBack: () -> Unit, viewModel: FailedSubscriptionsViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    FailedSubscriptionsContent(state, onBack, { sub ->
        viewModel.retry(sub) { err -> scope.launch { notices.show(if (err == null) getString(SubscriptionsRes.string.failed_retry_ok) else getString(SubscriptionsRes.string.failed_retry_failed, err)) } }
    }, viewModel::askUnsubscribe, viewModel::unsubscribe)
}

@Composable
private fun FailedSubscriptionsContent(
    state: FailedSubscriptionsUiState,
    onBack: () -> Unit,
    onRetry: (Subscription) -> Unit,
    onAskUnsubscribe: (Subscription?) -> Unit,
    onUnsubscribe: (Subscription) -> Unit,
) {
    val failed = state.failed
    val extensions = state.sources.installed.orEmpty()
    val shell = LocalShell.current
    val retrying = state.retrying

    androidx.compose.foundation.layout.Column {
        AppBar(stringResource(CoreRes.string.failed_title), onBack)
        val list = failed
        when {
            list == null -> {}

            list.isEmpty() -> EmptyState(Icons.Default.CheckCircle, stringResource(SubscriptionsRes.string.failed_empty))

            else -> SettingsPage {
                SettingsGroup {
                    for (sub in list) {
                        val source = sourceLabel(sub.source, extensions, stringResource(SubscriptionsRes.string.subs_source_missing, sub.source))
                        var menu by remember { mutableStateOf(false) }
                        val busy = sub.key.toString() in retrying
                        val items: @Composable ColumnScope.(() -> Unit) -> Unit = { close ->
                            DropdownMenuItem({ Text(stringResource(CoreRes.string.channel_open)) }, {
                                close()
                                shell.nav.openSubscription(sub)
                            })
                            DropdownMenuItem({ Text(stringResource(CoreRes.string.subs_unsubscribe)) }, {
                                close()
                                onAskUnsubscribe(sub)
                            })
                        }
                        val setup = sub.lastError?.setupMissing()
                        val why = setup?.let { stringResource(diagnosticFor(it)) } ?: sub.lastError.orEmpty().lineSequence().first()
                        ContextMenuBox(items) { right ->
                            SettingRow(
                                sub.name,
                                hint = "$source · $why",
                                modifier = right.testTag("failed-row"),
                                leading = { Avatar(sub.name, sub.avatar, source = sub.source) },
                            ) {
                                if (busy) LoadingIndicator(Modifier.size(Sizes.avatar / 2))
                                if (setup != null) SetUpSource(setup) else TextButton(enabled = !busy, onClick = { onRetry(sub) }) { Text(stringResource(SubscriptionsRes.string.failed_retry)) }
                                Box {
                                    Tip(stringResource(CoreRes.string.common_more)) { IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more)) } }
                                    DropdownMenu(menu, { menu = false }) { items { menu = false } }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    state.unsubFor?.let { sub ->
        ConfirmDialog(
            title = stringResource(CoreRes.string.subs_unsub_title),
            text = stringResource(CoreRes.string.subs_unsub_body, sub.name),
            confirmLabel = stringResource(CoreRes.string.subs_unsubscribe),
            destructive = true,
            onConfirm = { onUnsubscribe(sub) },
            onDismiss = { onAskUnsubscribe(null) },
        )
    }
}
