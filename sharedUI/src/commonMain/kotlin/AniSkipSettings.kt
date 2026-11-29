package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.integrationServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.setIntegrationServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.aniskip_privacy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.integrations_server
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.segments_categories_hint
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AniSkipSettings(library: Library, shown: SettingsSection?) {
    val enabled = rememberPref(library, IntegrationSwitch.ANISKIP.pref)
    val server = remember { library.integrationServer(IntegrationServer.ANISKIP) }.collectAsState(IntegrationServer.ANISKIP.default).value

    SettingNote(stringResource(Res.string.aniskip_privacy))

    Section(SettingsSection.ANISKIP, shown) {
        SwitchRow(Setting.aniskipEnable, library)
        ServerField(stringResource(Res.string.integrations_server), server, IntegrationServer.ANISKIP.default, enabled.value) {
            library.setIntegrationServer(IntegrationServer.ANISKIP, it)
        }
        SettingNote(stringResource(Res.string.segments_categories_hint))
        SegmentRows(library, listOf(SegmentCategory.INTRO, SegmentCategory.OUTRO, SegmentCategory.RECAP))
    }
}
