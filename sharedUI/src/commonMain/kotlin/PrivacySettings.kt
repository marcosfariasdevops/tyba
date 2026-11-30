package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchHistoryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceSuggestionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.clearSearchHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockTimeout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockTimeoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.disableLock
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_hint_android
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_no_screen_lock
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_reason
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_setup_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_timeout_1
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_timeout_15
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_timeout_5
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_timeout_now
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_wireguard_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.privacy_search_clear_action
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.privacy_search_clear_confirm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.privacy_search_cleared
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Settings › Privacy: its sections on one page, with WireGuard a page of its own opened from Network. [section] is the page a search result or a deep link opens. */
@Composable
internal fun PrivacySettings(library: Library, shown: SettingsSection?, section: SettingsSection? = null) {
    var wireGuard by rememberSaveable(section) { mutableStateOf(section == SettingsSection.WIREGUARD) }
    if (wireGuard) {
        SubPage(stringResource(Res.string.net_wireguard_title), { wireGuard = false }) { WireGuardRows(library) }
        return
    }
    Section(SettingsSection.APP_LOCK, shown) { LockRows(library) }
    Section(SettingsSection.SEARCH_PRIVACY, shown) { SearchPrivacyRows(library) }
    Section(SettingsSection.NETWORK, shown) { NetworkRows(library) { wireGuard = true } }
}

@Composable
private fun SearchPrivacyRows(library: Library) {
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    SwitchRow(Setting.privacySearchHistory, library)
    SwitchRow(Setting.privacySearchSuggestions, library)
    SettingRow(Setting.privacySearchClear, onClick = { confirm = true })
    if (confirm) {
        ConfirmDialog(
            stringResource(Res.string.privacy_search_clear_confirm),
            stringResource(Res.string.privacy_search_clear_action),
            onConfirm = {
                scope.launch {
                    library.clearSearchHistory()
                    notices.show(getString(Res.string.privacy_search_cleared))
                }
            },
            onDismiss = { confirm = false },
            destructive = true,
        )
    }
}

@Composable
private fun timeoutOptions(): List<Pair<LockTimeout, String>> = listOf(
    LockTimeout.IMMEDIATELY to stringResource(Res.string.lock_timeout_now),
    LockTimeout.ONE_MINUTE to stringResource(Res.string.lock_timeout_1),
    LockTimeout.FIVE_MINUTES to stringResource(Res.string.lock_timeout_5),
    LockTimeout.FIFTEEN_MINUTES to stringResource(Res.string.lock_timeout_15),
)

private enum class SetupFor { TURN_ON, CHANGE }

@Composable
private fun LockRows(library: Library) {
    val ui = LocalLock.current
    val os = ui?.osAuth
    val scope = rememberCoroutineScope()
    val enabled = rememberPref(library, AppLockPref).value
    var setup by remember { mutableStateOf<SetupFor?>(null) }
    val available = ui != null && (os?.available() ?: true)
    val reason = stringResource(Res.string.lock_reason)
    SettingNote(stringResource(Res.string.lock_hint))
    val hint = when {
        os == null -> null
        !available -> stringResource(Res.string.lock_no_screen_lock)
        else -> stringResource(Res.string.lock_hint_android)
    }
    Box(Modifier.testTag("lock-switch")) {
        SwitchRow(Setting.lockSwitch, enabled, enabled = available || enabled, hint = hint) { on ->
            when {
                !on -> scope.launch { library.disableLock() }
                os != null -> scope.launch { if (os.verify(reason)) library.set(AppLockPref, true) }
                else -> setup = SetupFor.TURN_ON
            }
        }
    }
    if (enabled) {
        ChoiceRow(Setting.lockTimeout, library, timeoutOptions())
        if (os == null && ui != null) {
            SettingRow(Setting.lockChange, onClick = { setup = SetupFor.CHANGE })
            SettingRow(Setting.lockNow, onClick = ui.lock::lockNow)
        }
    }
    setup?.let { why ->
        SetupDialog(library, onCancel = { setup = null }) {
            setup = null
            if (why == SetupFor.TURN_ON) scope.launch { library.set(AppLockPref, true) }
        }
    }
}

// why: once the code shows, the secret is already replaced, so only Done may close the dialog
@Composable
private fun SetupDialog(library: Library, onCancel: () -> Unit, onDone: () -> Unit) = Dialog(
    onCancel,
    DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
) {
    Surface(Modifier.widthIn(max = 420.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(Spacing.xl)) {
            SecretSetup(library, stringResource(Res.string.lock_setup_title), onCancel, onDone)
        }
    }
}
