package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsPage
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_account
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_account_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_account_here
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_api_key
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_api_key_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_choose
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_chosen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_none_chosen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_plain_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_reads
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_reads_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_sign_out
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_sign_out_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_sign_out_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_sign_out_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The connected account: its channels, what Tyba does with it, and the way out. */
@Composable
internal fun TelegramAccountPage(page: TelegramPage.Account, state: TelegramUiState, events: TelegramEvents, onChooseChannels: () -> Unit) = SettingsPage {
    var reading by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    SettingsGroup {
        SettingRow(page.name, stringResource(Res.string.telegram_account_here), Modifier.testTag("telegram-account"), leading = { Avatar(page.name, null, size = AccountPicture) })
        refusalText(state)?.let { SettingNote(it, color = MaterialTheme.colorScheme.error) }
        if (state.plainText) SettingNote(stringResource(Res.string.telegram_plain_text), color = MaterialTheme.colorScheme.error)
    }
    SectionHeader(stringResource(Res.string.telegram_account_channels), inset = GroupInset)
    SettingsGroup {
        NavRow(stringResource(Res.string.telegram_choose), if (page.picked == 0) stringResource(Res.string.telegram_none_chosen) else pluralStringResource(Res.plurals.telegram_chosen, page.picked, page.picked), onChooseChannels)
    }
    SectionHeader(stringResource(Res.string.telegram_account), inset = GroupInset)
    SettingsGroup {
        NavRow(stringResource(Res.string.telegram_reads), stringResource(Res.string.telegram_reads_hint)) { reading = true }
        SettingRow(stringResource(Res.string.telegram_sign_out), stringResource(Res.string.telegram_sign_out_hint), Modifier.testTag("telegram-sign-out"), onClick = { leaving = true }, enabled = !state.busy)
    }
    if (page.keyId != null) {
        SectionHeader(stringResource(Res.string.telegram_api_key), inset = GroupInset)
        SettingsGroup { NavRow(stringResource(Res.string.telegram_key_title), stringResource(Res.string.telegram_api_key_hint, page.keyId.toString()), events.onEditKey) }
    }
    if (reading) {
        AdaptiveDialog(
            stringResource(Res.string.telegram_reads),
            { reading = false },
            confirmButton = { TextButton({ reading = false }) { Text(stringResource(CoreRes.string.common_close)) } },
            tag = "telegram-facts",
        ) { Column(Modifier.verticalScroll(rememberScrollState())) { TelegramFacts() } }
    }
    if (leaving) {
        ConfirmDialog(
            stringResource(Res.string.telegram_sign_out_title),
            stringResource(Res.string.telegram_sign_out),
            onConfirm = events.onSignOut,
            onDismiss = { leaving = false },
            text = stringResource(Res.string.telegram_sign_out_text),
            destructive = true,
            icon = Icons.AutoMirrored.Filled.Logout,
        )
    }
}

private val AccountPicture = 56.dp
