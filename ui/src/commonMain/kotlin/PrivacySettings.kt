package io.gitlab.marcosfariasdev.tyba.ui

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.SearchHistoryPref
import io.gitlab.marcosfariasdev.tyba.core.library.SourceSuggestionsPref
import io.gitlab.marcosfariasdev.tyba.core.library.clearSearchHistory
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockTimeout
import io.gitlab.marcosfariasdev.tyba.core.lock.LockTimeoutPref
import io.gitlab.marcosfariasdev.tyba.core.lock.disableLock
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PrivacySettings(library: Library, shown: SettingsSection?) {
    Section(SettingsSection.APP_LOCK, shown) { LockRows(library) }
    Section(SettingsSection.SEARCH_PRIVACY, shown) { SearchPrivacyRows(library) }
    Section(SettingsSection.NETWORK, shown) { NetworkRows(library) }
}

@Composable
private fun SearchPrivacyRows(library: Library) {
    val history = rememberPref(library, SearchHistoryPref)
    val suggestions = rememberPref(library, SourceSuggestionsPref)
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    SwitchRow(stringResource(Res.string.privacy_search_history), stringResource(Res.string.privacy_search_history_hint), history.value, onChange = history::set)
    SwitchRow(stringResource(Res.string.privacy_search_suggestions), stringResource(Res.string.privacy_search_suggestions_hint), suggestions.value, onChange = suggestions::set)
    SettingRow(stringResource(Res.string.privacy_search_clear), onClick = { confirm = true })
    if (confirm) ConfirmDialog(
        stringResource(Res.string.privacy_search_clear_confirm), stringResource(Res.string.privacy_search_clear_action),
        onConfirm = { scope.launch { library.clearSearchHistory(); notices.show(getString(Res.string.privacy_search_cleared)) } },
        onDismiss = { confirm = false }, destructive = true,
    )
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
    val timeout = rememberPref(library, LockTimeoutPref)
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
        SwitchRow(stringResource(Res.string.lock_switch), hint, enabled, enabled = available || enabled) { on ->
            when {
                !on -> scope.launch { library.disableLock() }
                os != null -> scope.launch { if (os.verify(reason)) library.set(AppLockPref, true) }
                else -> setup = SetupFor.TURN_ON
            }
        }
    }
    if (enabled) {
        ChoiceRow(stringResource(Res.string.lock_timeout), stringResource(Res.string.lock_timeout_hint), timeoutOptions(), timeout.value) { timeout.set(it) }
        if (os == null && ui != null) {
            SettingRow(stringResource(Res.string.lock_change), onClick = { setup = SetupFor.CHANGE })
            SettingRow(stringResource(Res.string.lock_now), stringResource(Res.string.lock_now_hint), onClick = ui.lock::lockNow)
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
    onCancel, DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
) {
    Surface(Modifier.widthIn(max = 420.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(Spacing.xl)) {
            SecretSetup(library, stringResource(Res.string.lock_setup_title), onCancel, onDone)
        }
    }
}

/** Privacy and security settings, searched from Settings. */
internal val PrivacySearch = listOf(
    SettingEntry(SettingsSection.APP_LOCK, Res.string.lock_switch, Res.string.lock_hint),
    SettingEntry(SettingsSection.APP_LOCK, Res.string.lock_timeout, Res.string.lock_timeout_hint),
    SettingEntry(SettingsSection.APP_LOCK, Res.string.lock_change),
    SettingEntry(SettingsSection.APP_LOCK, Res.string.lock_now, Res.string.lock_now_hint),
    SettingEntry(SettingsSection.SEARCH_PRIVACY, Res.string.privacy_search_history, Res.string.privacy_search_history_hint),
    SettingEntry(SettingsSection.SEARCH_PRIVACY, Res.string.privacy_search_suggestions, Res.string.privacy_search_suggestions_hint),
    SettingEntry(SettingsSection.SEARCH_PRIVACY, Res.string.privacy_search_clear),
)
