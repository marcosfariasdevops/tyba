package io.gitlab.marcosfariasdev.tyba.sharedui.lock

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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockTimeout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_hint_android
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_no_screen_lock
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_reason
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_setup_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_timeout_1
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_timeout_15
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_timeout_5
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_timeout_now
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lock_hint
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
private fun timeoutOptions(): List<Pair<LockTimeout, String>> = listOf(
    LockTimeout.IMMEDIATELY to stringResource(Res.string.lock_timeout_now),
    LockTimeout.ONE_MINUTE to stringResource(Res.string.lock_timeout_1),
    LockTimeout.FIVE_MINUTES to stringResource(Res.string.lock_timeout_5),
    LockTimeout.FIFTEEN_MINUTES to stringResource(Res.string.lock_timeout_15),
)

private enum class SetupFor { TURN_ON, CHANGE }

/**
 * Settings › Privacy & security › App lock: the switch, the timeout, changing the secret and locking now; Settings draws them through the slot the app
 * shell passes. [ui] is App's app lock, null where the platform has none.
 */
@Composable
internal fun LockSettingsRows(model: SettingsModel, ui: LockUi?) {
    val os = ui?.osAuth
    val scope = rememberCoroutineScope()
    val enabled = rememberPref(model.prefs, AppLockPref).value
    var setup by remember { mutableStateOf<SetupFor?>(null) }
    val available = ui != null && (os?.available() ?: true)
    val reason = stringResource(Res.string.lock_reason)
    SettingNote(stringResource(CoreRes.string.lock_hint))
    val hint = when {
        os == null -> null
        !available -> stringResource(Res.string.lock_no_screen_lock)
        else -> stringResource(Res.string.lock_hint_android)
    }
    Box(Modifier.testTag("lock-switch")) {
        SwitchRow(Setting.lockSwitch, enabled, enabled = available || enabled, hint = hint) { on ->
            when {
                !on -> scope.launch { model.lockSecrets.disableLock() }
                os != null -> scope.launch { if (os.verify(reason)) model.prefs.set(AppLockPref, true) }
                else -> setup = SetupFor.TURN_ON
            }
        }
    }
    if (enabled) {
        ChoiceRow(Setting.lockTimeout, model.prefs, timeoutOptions())
        if (os == null && ui != null) {
            SettingRow(Setting.lockChange, onClick = { setup = SetupFor.CHANGE }) { OpensIcon() }
            SettingRow(Setting.lockNow, onClick = ui.lock::lockNow)
        }
    }
    setup?.let { why ->
        SetupDialog(model, onCancel = { setup = null }) {
            setup = null
            if (why == SetupFor.TURN_ON) scope.launch { model.prefs.set(AppLockPref, true) }
        }
    }
}

// why: once the code shows, the secret is already replaced, so only Done may close the dialog
@Composable
private fun SetupDialog(model: SettingsModel, onCancel: () -> Unit, onDone: () -> Unit) = Dialog(
    onCancel,
    DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
) {
    Surface(Modifier.widthIn(max = 420.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(Spacing.xl)) {
            SecretSetup(model.lockSecrets, stringResource(Res.string.lock_setup_title), onCancel, onDone)
        }
    }
}
