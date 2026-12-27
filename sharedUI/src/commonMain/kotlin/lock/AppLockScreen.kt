package io.gitlab.marcosfariasdev.tyba.sharedui.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.Attempt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.PIN_LENGTH
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.SecretKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowTitleBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Wordmark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.duration
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_back
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_code_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_code_saved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_code_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_confirm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_forgot
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_locked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_mismatch
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_new_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_next
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_password
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_password_rule
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_pin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_pin_rule
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_reason
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_recovery_code
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_recovery_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_recovery_use
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_unlock
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_wait
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_wrong_code
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_wrong_password
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_wrong_pin
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The OS's own check of the user (ADR 0012). Android and iOS ask for the device credential; the desktop has none yet and uses the app's PIN or password. */
interface OsAuth {
    /** False when the OS cannot check the user, e.g. no screen lock is set. */
    fun available(): Boolean

    /** Shows the OS prompt; true once the user is verified, false when it is cancelled or refused. */
    suspend fun verify(reason: String): Boolean
}

// why: no osAuth means the in-app PIN or password
internal class LockUi(val lock: AppLock, val osAuth: OsAuth?)

// why: ADR 0012, an opaque surface in place of the whole UI; the desktop keeps its title bar so the window can still move and close
@Composable
internal fun LockScreen(secrets: LockSecrets, clock: () -> Long, ui: LockUi) = Surface(Modifier.fillMaxSize().testTag("lock-screen"), color = MaterialTheme.colorScheme.background) {
    Column(Modifier.fillMaxSize()) {
        WindowTitleBar()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Wordmark(MaterialTheme.typography.displaySmall, null)
            Spacer(Modifier.height(Spacing.xl))
            Icon(Icons.Default.Lock, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(Res.string.lock_locked), Modifier.padding(vertical = Spacing.md), style = MaterialTheme.typography.titleMedium)
            Column(Modifier.widthIn(max = 360.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (ui.osAuth != null) OsUnlock(ui.lock, ui.osAuth) else SecretUnlock(secrets, clock, ui.lock)
            }
        }
    }
}

@Composable
private fun OsUnlock(lock: AppLock, auth: OsAuth) {
    val reason = stringResource(Res.string.lock_reason)
    val scope = rememberCoroutineScope()
    // why: removing the screen lock takes the screen lock itself, so with none left there is nothing to ask for
    val unlock: suspend () -> Unit = { if (!auth.available() || auth.verify(reason)) lock.unlock() }
    LaunchedEffect(Unit) { unlock() }
    Button({ scope.launch { unlock() } }) { Text(stringResource(Res.string.lock_unlock)) }
}

private enum class UnlockStep { SECRET, RECOVERY, NEW_SECRET }

@Composable
private fun ColumnScope.SecretUnlock(secrets: LockSecrets, clock: () -> Long, lock: AppLock) {
    var step by remember { mutableStateOf(UnlockStep.SECRET) }
    val kind by produceState<SecretKind?>(null) { value = secrets.kind() }
    when (step) {
        UnlockStep.SECRET -> {
            val pin = kind != SecretKind.PASSWORD
            AttemptField(
                secrets,
                clock,
                label = stringResource(if (pin) Res.string.lock_pin else Res.string.lock_password),
                wrong = stringResource(if (pin) Res.string.lock_wrong_pin else Res.string.lock_wrong_password),
                keyboard = if (pin) KeyboardType.NumberPassword else KeyboardType.Password,
                hidden = true,
                check = secrets::check,
                onOk = lock::unlock,
            )
            TextButton({ step = UnlockStep.RECOVERY }) { Text(stringResource(Res.string.lock_forgot)) }
        }

        UnlockStep.RECOVERY -> {
            Text(stringResource(Res.string.lock_recovery_hint), Modifier.padding(bottom = Spacing.md), style = MaterialTheme.typography.bodyMedium)
            AttemptField(
                secrets,
                clock,
                label = stringResource(Res.string.lock_recovery_code),
                wrong = stringResource(Res.string.lock_wrong_code),
                keyboard = KeyboardType.Ascii,
                hidden = false,
                action = stringResource(Res.string.lock_recovery_use),
                check = secrets::checkRecoveryCode,
                onOk = { step = UnlockStep.NEW_SECRET },
            )
            TextButton({ step = UnlockStep.SECRET }) { Text(stringResource(Res.string.lock_back)) }
        }

        UnlockStep.NEW_SECRET -> SecretSetup(secrets, stringResource(Res.string.lock_new_title), onCancel = null, onDone = lock::unlock)
    }
}

@Composable
private fun AttemptField(
    secrets: LockSecrets,
    clock: () -> Long,
    label: String,
    wrong: String,
    keyboard: KeyboardType,
    hidden: Boolean,
    action: String = stringResource(Res.string.lock_unlock),
    check: suspend (String) -> Attempt,
    onOk: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var wrongShown by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var retryAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { retryAt = secrets.retryAt() }
    // why: the countdown reads the latest clock without restarting on a new lambda
    val currentClock by rememberUpdatedState(clock)
    val now by produceState(clock(), retryAt) {
        while (value < retryAt) {
            delay(1_000)
            value = currentClock()
        }
    }
    val waiting = now < retryAt
    val focus = remember { FocusRequester() }
    LaunchedEffect(waiting) { if (!waiting) runCatching { focus.requestFocus() } }
    val submit = {
        if (!busy && !waiting && text.isNotEmpty()) {
            busy = true
            scope.launch {
                when (val a = check(text)) {
                    Attempt.Ok -> onOk()

                    is Attempt.Wrong -> {
                        wrongShown = true
                        retryAt = a.retryAtMillis
                        text = ""
                    }

                    is Attempt.Wait -> retryAt = a.retryAtMillis
                }
                busy = false
            }
        }
    }
    val waitText = if (waiting) stringResource(Res.string.lock_wait, duration((retryAt - now + 999) / 1_000)) else null
    OutlinedTextField(
        text, {
            text = it
            wrongShown = false
        },
        Modifier.fillMaxWidth().focusRequester(focus).testTag("lock-field"),
        label = { Text(label) },
        singleLine = true,
        enabled = !waiting,
        isError = wrongShown || waiting,
        supportingText = (waitText ?: wrong.takeIf { wrongShown })?.let { { Text(it) } },
        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        keyboardActions = KeyboardActions(onDone = { submit() }),
    )
    Button({ submit() }, Modifier.padding(top = Spacing.md), enabled = !busy && !waiting && text.isNotEmpty()) { Text(action) }
}

// why: the code is shown only here, so onDone waits until the user says it is saved
@Composable
internal fun ColumnScope.SecretSetup(secrets: LockSecrets, title: String, onCancel: (() -> Unit)?, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf(SecretKind.PIN) }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }
    val shown = code
    if (shown == null) {
        Text(title, Modifier.semantics { heading() }.padding(bottom = Spacing.md), style = MaterialTheme.typography.titleLarge)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(SecretKind.PIN to Res.string.lock_pin, SecretKind.PASSWORD to Res.string.lock_password).forEachIndexed { i, (k, name) ->
                SegmentedButton(kind == k, {
                    kind = k
                    first = ""
                    second = ""
                }, SegmentedButtonDefaults.itemShape(i, 2)) { Text(stringResource(name)) }
            }
        }
        val keyboard = KeyboardOptions(keyboardType = if (kind == SecretKind.PIN) KeyboardType.NumberPassword else KeyboardType.Password)
        val typed = { v: String -> if (kind == SecretKind.PIN) v.filter { it in '0'..'9' }.take(PIN_LENGTH.last) else v }
        OutlinedTextField(
            first,
            { first = typed(it) },
            Modifier.fillMaxWidth().padding(top = Spacing.md).testTag("lock-new"),
            label = { Text(stringResource(if (kind == SecretKind.PIN) Res.string.lock_pin else Res.string.lock_password)) },
            supportingText = { Text(stringResource(if (kind == SecretKind.PIN) Res.string.lock_pin_rule else Res.string.lock_password_rule)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = keyboard,
        )
        val mismatch = second.isNotEmpty() && second != first
        OutlinedTextField(
            second, { second = typed(it) }, Modifier.fillMaxWidth().testTag("lock-repeat"),
            label = { Text(stringResource(Res.string.lock_confirm)) },
            supportingText = if (mismatch) ({ Text(stringResource(Res.string.lock_mismatch)) }) else null,
            isError = mismatch, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = keyboard,
        )
        Row(Modifier.fillMaxWidth().padding(top = Spacing.md), horizontalArrangement = Arrangement.End) {
            if (onCancel != null) TextButton(onCancel) { Text(stringResource(CoreRes.string.common_cancel)) }
            Button(
                {
                    busy = true
                    scope.launch {
                        code = secrets.setSecret(kind, first)
                        busy = false
                    }
                },
                enabled = !busy && kind.accepts(first) && first == second,
            ) { Text(stringResource(Res.string.lock_next)) }
        }
    } else {
        Text(stringResource(Res.string.lock_code_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Text(stringResource(Res.string.lock_code_hint), Modifier.padding(vertical = Spacing.md), style = MaterialTheme.typography.bodyMedium)
        SelectionContainer(Modifier.align(Alignment.CenterHorizontally)) {
            Text(shown, Modifier.testTag("lock-code"), style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Monospace)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = Spacing.md).toggleable(saved, role = Role.Checkbox) { saved = it },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(saved, null)
            Text(stringResource(Res.string.lock_code_saved), Modifier.padding(start = Spacing.md))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(onDone, enabled = saved) { Text(stringResource(CoreRes.string.common_done)) }
        }
    }
}
