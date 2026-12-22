package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.privacy_search_clear_action
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.privacy_search_clear_confirm
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.privacy_search_cleared
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_content
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_rating
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Privacy & security › App lock: the lock's rows are the lock feature's ([slots]), then how the saved secrets are kept. */
@Composable
fun AppLockSection(model: SettingsModel, shown: SettingsSection?, slots: SettingsSlots) = Section(SettingsSection.APP_LOCK, shown) {
    slots.lockRows(model)
    SecretsRow(model)
}

/** Privacy & security › Search. */
@Composable
fun SearchPrivacySection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.SEARCH_PRIVACY, shown) { SearchPrivacyRows(model) }

/** Privacy & security's way to the content rating, whose rows live in Content & languages. */
@Composable
fun ContentRatingLink(onOpen: () -> Unit) = SettingsGroup {
    NavRow(stringResource(CoreRes.string.settings_section_rating), stringResource(CoreRes.string.settings_cat_content), Icons.Default.FilterAlt, onOpen)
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
