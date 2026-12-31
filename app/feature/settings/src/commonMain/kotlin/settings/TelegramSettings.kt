package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.telegram_connected_as
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramSessionPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.settingHint
import org.jetbrains.compose.resources.stringResource

/** Integrations › Telegram: the row that opens the account's own page, where it is connected and its channels are picked (docs/telegram.md). */
@Composable
fun TelegramSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.TELEGRAM, shown) {
    val account = rememberPref(model.prefs, TelegramSessionPref).value?.account
    val navigator = LocalShell.current.nav
    NavRow(Setting.telegram, if (account == null) settingHint(Setting.telegram) else stringResource(SettingsRes.string.telegram_connected_as, account.name), navigator::openTelegram)
}
