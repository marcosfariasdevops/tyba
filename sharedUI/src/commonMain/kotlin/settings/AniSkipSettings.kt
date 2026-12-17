package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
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
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.aniskip_privacy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.integrations_server
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.segments_categories_hint
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AniSkipSettings(model: SettingsModel, shown: SettingsSection?) {
    val enabled = rememberPref(model.prefs, IntegrationSwitch.ANISKIP.pref)
    val server = remember { model.integrationServer(IntegrationServer.ANISKIP) }.collectAsStateWithLifecycle(IntegrationServer.ANISKIP.default).value

    SettingNote(stringResource(Res.string.aniskip_privacy))

    Section(SettingsSection.ANISKIP, shown) {
        SwitchRow(Setting.aniskipEnable, model.prefs)
        ServerField(stringResource(Res.string.integrations_server), server, IntegrationServer.ANISKIP.default, enabled.value) {
            model.setIntegrationServer(IntegrationServer.ANISKIP, it)
        }
        SettingNote(stringResource(Res.string.segments_categories_hint))
        SegmentRows(model, listOf(SegmentCategory.INTRO, SegmentCategory.OUTRO, SegmentCategory.RECAP))
    }
}
