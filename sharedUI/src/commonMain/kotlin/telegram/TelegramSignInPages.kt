package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramCodeWay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramRefusal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramStep
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CountryFlag
import io.gitlab.marcosfariasdev.tyba.sharedui.core.QrCode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.regionNames
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_code
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_code_again
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_code_again_app
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_code_again_call
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_code_again_sms
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_code_by_app
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_code_by_call
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_code_by_other
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_code_by_sms
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_code_digits
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_code_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_continue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_country
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_country_named
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_country_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_country_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_ended
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_password
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_password_forgot
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_password_forgot_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_password_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_password_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_password_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_phone
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_phone_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_phone_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_qr_code
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_qr_code_show
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_phone
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_scan
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_scan_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_send_code
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_sign_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_untold
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_use_phone
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_use_qr_code
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import org.jetbrains.compose.resources.stringResource

/** The start of the sign-in: what it means, then a QR code or a phone number. A wide page begins with the code, since the phone that scans it is another device. */
@Composable
internal fun TelegramConnectPage(page: TelegramPage.Connect, state: TelegramUiState, form: TelegramForm, events: TelegramEvents, wide: Boolean) {
    SideEffect(state.way) {
        // why: asking for a code takes away what the page says about the session before
        if (state.way == null) events.onWay(if (wide && !page.endedElsewhere && !state.untold) SignInWay.QR_CODE else SignInWay.PHONE)
    }
    val byPhone = state.way != SignInWay.QR_CODE
    TelegramStepLayout(
        wide,
        actions = {
            if (byPhone) {
                Button(events.onSendNumber, Modifier.fillMaxWidth().testTag("telegram-send-code"), enabled = state.ready && form.number != null) { Text(stringResource(Res.string.telegram_send_code)) }
                FilledTonalButton({ events.onWay(SignInWay.QR_CODE) }, Modifier.fillMaxWidth().testTag("telegram-use-qr"), enabled = state.ready) { Text(stringResource(Res.string.telegram_use_qr_code)) }
            } else {
                FilledTonalButton({ events.onWay(SignInWay.PHONE) }, Modifier.fillMaxWidth().testTag("telegram-use-phone")) { Text(stringResource(Res.string.telegram_use_phone)) }
            }
        },
        aside = { TelegramFacts() },
    ) {
        if (state.untold) StepNote(stringResource(Res.string.telegram_untold), MaterialTheme.colorScheme.error)
        if (page.endedElsewhere) StepNote(stringResource(Res.string.telegram_ended), MaterialTheme.colorScheme.error)
        if (byPhone) PhoneFields(state, form, events) else ScanCode(page.link, state, events)
        StepNotes(state, shownElsewhere = byPhone && state.refusal == TelegramRefusal.PhoneNumber)
    }
}

@Composable
private fun ScanCode(link: String?, state: TelegramUiState, events: TelegramEvents) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.md), Alignment.CenterHorizontally) {
    Box(Modifier.size(CodeSize), Alignment.Center) {
        when {
            link != null -> QrCode(link, stringResource(Res.string.telegram_qr_code), Modifier.fillMaxSize().clip(MaterialTheme.shapes.large).testTag("telegram-qr"))
            state.busy -> CircularProgressIndicator()
            else -> OutlinedButton({ events.onWay(SignInWay.QR_CODE) }, Modifier.testTag("telegram-qr-again"), enabled = state.ready) { Text(stringResource(Res.string.telegram_qr_code_show)) }
        }
    }
    Text(stringResource(Res.string.telegram_scan), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    Text(stringResource(Res.string.telegram_scan_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

private val CodeSize = 240.dp

@Composable
private fun PhoneFields(state: TelegramUiState, form: TelegramForm, events: TelegramEvents) {
    val here = Locale.current.region
    SideEffect(here) { if (form.region == null && callingCode(here) != null) form.region = here }
    var picking by remember { mutableStateOf(false) }
    val refused = state.refusal == TelegramRefusal.PhoneNumber
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(stringResource(Res.string.telegram_phone), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            CountryButton(form.region) { picking = true }
            OutlinedTextField(
                form.phone,
                {
                    form.phone = it
                    events.onEdit()
                },
                Modifier.weight(1f).testTag("telegram-phone"),
                label = { Text(stringResource(Res.string.telegram_phone_label)) },
                supportingText = { Text(stringResource(if (refused) Res.string.telegram_refused_phone else Res.string.telegram_phone_hint)) },
                isError = refused,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (state.ready) events.onSendNumber() }),
            )
        }
    }
    if (picking) {
        CountryDialog(form.region, { picking = false }) {
            picking = false
            form.region = it
            events.onEdit()
        }
    }
}

/** The country's flag and calling code, as tall as the number's field beside it. */
@Composable
private fun CountryButton(region: String?, onClick: () -> Unit) {
    val name = remember(region) { regionNames().firstOrNull { it.first == region }?.second }
    val label = if (name == null) stringResource(Res.string.telegram_country) else stringResource(Res.string.telegram_country_named, name)
    OutlinedButton(
        onClick,
        // why: an outlined field keeps this much over its box for the label
        Modifier.padding(top = Spacing.sm).height(FieldHeight).testTag("telegram-country").semantics { contentDescription = label },
        shape = MaterialTheme.shapes.extraSmall,
        contentPadding = PaddingValues(horizontal = Spacing.md),
    ) {
        if (region != null) CountryFlag(region, Modifier.padding(end = Spacing.sm), height = 16.dp)
        Text("+" + callingCode(region).orEmpty(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Icon(Icons.Default.ArrowDropDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val FieldHeight = 56.dp

@Composable
private fun CountryDialog(picked: String?, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val shown = remember(query) { countriesFor(query) }
    AdaptiveDialog(
        stringResource(Res.string.telegram_country),
        onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
        tag = "telegram-country-dialog",
        header = {
            OutlinedTextField(
                query,
                { query = it },
                Modifier.fillMaxWidth().padding(bottom = Spacing.sm).testTag("telegram-country-search"),
                label = { Text(stringResource(Res.string.telegram_country_search)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
            )
        },
    ) {
        LazyColumn {
            items(shown, key = { it.first }) { (region, name) ->
                ListItem(
                    headlineContent = { Text(name) },
                    modifier = Modifier.testTag("telegram-country-$region").clip(MaterialTheme.shapes.small).selectable(region == picked, role = Role.RadioButton) { onPick(region) },
                    leadingContent = { CountryFlag(region, height = 16.dp) },
                    trailingContent = { Text("+" + callingCode(region)) },
                    colors = ListItemDefaults.colors(containerColor = if (region == picked) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
                )
            }
            if (shown.isEmpty()) item(key = "none") { Text(stringResource(Res.string.telegram_country_none), Modifier.padding(vertical = Spacing.md), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** The countries that have a calling code, by name, those whose name or code matches [query]. */
private fun countriesFor(query: String): List<Pair<String, String>> {
    val wanted = query.trim()
    val code = wanted.removePrefix("+")
    return regionNames().filter { (region, name) ->
        val own = callingCode(region) ?: return@filter false
        name.contains(wanted, ignoreCase = true) || (code.isNotEmpty() && own.startsWith(code))
    }
}

/** Asks for the code Telegram sent. */
@Composable
internal fun TelegramCodePage(step: TelegramStep.Code, state: TelegramUiState, form: TelegramForm, events: TelegramEvents, wide: Boolean) {
    val refused = refusalText(state)
    TelegramStepLayout(
        wide,
        actions = {
            Button(events.onCheckCode, Modifier.fillMaxWidth().testTag("telegram-code-check"), enabled = state.ready && form.code.isNotBlank()) { Text(stringResource(Res.string.telegram_continue)) }
            step.again?.let { again ->
                TextButton(events.onSendCodeAgain, Modifier.fillMaxWidth().testTag("telegram-code-again"), enabled = state.ready) {
                    Text(
                        stringResource(
                            when (again) {
                                TelegramCodeWay.TELEGRAM_APP -> Res.string.telegram_code_again_app
                                TelegramCodeWay.SMS -> Res.string.telegram_code_again_sms
                                TelegramCodeWay.CALL -> Res.string.telegram_code_again_call
                                TelegramCodeWay.OTHER -> Res.string.telegram_code_again
                            },
                        ),
                    )
                }
            }
        },
    ) {
        val sent = when (step.by) {
            TelegramCodeWay.TELEGRAM_APP -> Res.string.telegram_code_by_app
            TelegramCodeWay.SMS -> Res.string.telegram_code_by_sms
            TelegramCodeWay.CALL -> Res.string.telegram_code_by_call
            TelegramCodeWay.OTHER -> Res.string.telegram_code_by_other
        }
        StepHeading(stringResource(Res.string.telegram_code_title), stringResource(sent, form.number.orEmpty()), wide)
        val digits = if (step.digits > 0) stringResource(Res.string.telegram_code_digits, step.digits) else null
        OutlinedTextField(
            form.code,
            {
                form.code = it
                events.onEdit()
            },
            Modifier.fillMaxWidth().testTag("telegram-code"),
            label = { Text(stringResource(Res.string.telegram_code)) },
            supportingText = (refused ?: digits)?.let { { Text(it) } },
            isError = refused != null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (state.ready) events.onCheckCode() }),
        )
        StepNotes(state, shownElsewhere = true)
    }
}

/** Asks for the account's two-step password. */
@Composable
internal fun TelegramPasswordPage(hint: String, state: TelegramUiState, form: TelegramForm, events: TelegramEvents, wide: Boolean) {
    var forgot by remember { mutableStateOf(false) }
    val refused = refusalText(state)
    TelegramStepLayout(
        wide,
        actions = {
            Button(events.onCheckPassword, Modifier.fillMaxWidth().testTag("telegram-password-check"), enabled = state.ready && form.password.isNotEmpty()) { Text(stringResource(Res.string.telegram_sign_in)) }
            TextButton({ forgot = true }, Modifier.fillMaxWidth().testTag("telegram-password-forgot")) { Text(stringResource(Res.string.telegram_password_forgot)) }
        },
    ) {
        StepHeading(stringResource(Res.string.telegram_password_title), stringResource(Res.string.telegram_password_text), wide)
        SecretField(
            form.password,
            {
                form.password = it
                events.onEdit()
            },
            stringResource(Res.string.telegram_password),
            Modifier.testTag("telegram-password"),
            supporting = refused ?: hint.takeIf { it.isNotBlank() }?.let { stringResource(Res.string.telegram_password_hint, it) },
            isError = refused != null,
            onDone = { if (state.ready) events.onCheckPassword() },
        )
        StepNotes(state, shownElsewhere = true)
    }
    if (forgot) {
        AlertDialog(
            onDismissRequest = { forgot = false },
            title = { Text(stringResource(Res.string.telegram_password_forgot)) },
            text = { Text(stringResource(Res.string.telegram_password_forgot_text)) },
            confirmButton = { TextButton({ forgot = false }) { Text(stringResource(CoreRes.string.common_close)) } },
        )
    }
}
