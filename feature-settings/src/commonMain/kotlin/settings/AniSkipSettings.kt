package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.aniskip_privacy
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.integrations_server
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.segments_categories_hint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import org.jetbrains.compose.resources.stringResource

@Composable
fun AniSkipSettings(model: SettingsModel, shown: SettingsSection?) {
    val enabled = rememberPref(model.prefs, IntegrationSwitch.ANISKIP.pref)
    val server = remember { model.integrationServer(IntegrationServer.ANISKIP) }.collectAsStateWithLifecycle(IntegrationServer.ANISKIP.default).value

    SettingNote(stringResource(SettingsRes.string.aniskip_privacy))

    Section(SettingsSection.ANISKIP, shown) {
        SwitchRow(Setting.aniskipEnable, model.prefs)
        ServerField(stringResource(SettingsRes.string.integrations_server), server, IntegrationServer.ANISKIP.default, enabled.value) {
            model.setIntegrationServer(IntegrationServer.ANISKIP, it)
        }
        SettingNote(stringResource(SettingsRes.string.segments_categories_hint))
        SegmentRows(model, listOf(SegmentCategory.INTRO, SegmentCategory.OUTRO, SegmentCategory.RECAP))
    }
}
