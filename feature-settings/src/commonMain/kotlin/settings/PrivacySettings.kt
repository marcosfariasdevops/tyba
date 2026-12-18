package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.privacy_search_clear_action
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.privacy_search_clear_confirm
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.privacy_search_cleared
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_wireguard_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Privacy: its sections on one page, with WireGuard a page of its own opened from Network. [section] is the page a search result or a deep link
 * opens; [slots] draws the App lock rows, which are the lock feature's.
 */
@Composable
fun PrivacySettings(model: SettingsModel, slots: SettingsSlots, shown: SettingsSection?, section: SettingsSection? = null) {
    var wireGuard by rememberSaveable(section) { mutableStateOf(section == SettingsSection.WIREGUARD) }
    if (wireGuard) {
        SubPage(stringResource(CoreRes.string.net_wireguard_title), { wireGuard = false }) { WireGuardRows(model) }
        return
    }
    Section(SettingsSection.APP_LOCK, shown) {
        slots.lockRows(model)
        SecretsRow(model)
    }
    Section(SettingsSection.SEARCH_PRIVACY, shown) { SearchPrivacyRows(model) }
    Section(SettingsSection.NETWORK, shown) { NetworkRows(model) { wireGuard = true } }
}

@Composable
private fun SearchPrivacyRows(model: SettingsModel) {
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    SwitchRow(Setting.privacySearchHistory, model.prefs)
    SwitchRow(Setting.privacySearchSuggestions, model.prefs)
    SettingRow(Setting.privacySearchClear, onClick = { confirm = true })
    if (confirm) {
        ConfirmDialog(
            stringResource(SettingsRes.string.privacy_search_clear_confirm),
            stringResource(SettingsRes.string.privacy_search_clear_action),
            onConfirm = {
                scope.launch {
                    model.clearSearchHistory()
                    notices.show(getString(SettingsRes.string.privacy_search_cleared))
                }
            },
            onDismiss = { confirm = false },
            destructive = true,
        )
    }
}
