package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_cap_value
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_connection
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_needs_route
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_needs_wifi
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_off_note
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_ratio_double
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_ratio_five
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_ratio_half
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_ratio_none
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_ratio_same
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_route_down
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_sharing
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_through_doh
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_through_proxy
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_through_tunnel
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.torrents_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentAccess
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsOnPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionScopeLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val SPACE_GB = listOf(2, 5, 10, 20, 50, 100)
private val RATIOS = listOf(
    0.0 to SettingsRes.string.torrents_ratio_none,
    0.5 to SettingsRes.string.torrents_ratio_half,
    1.0 to SettingsRes.string.torrents_ratio_same,
    2.0 to SettingsRes.string.torrents_ratio_double,
    5.0 to SettingsRes.string.torrents_ratio_five,
)

/** Downloads & storage › Torrents (ADR 0028): on or off, with what the network lets them do now, then the connection, and the space and the sharing. */
@Composable
fun TorrentRows(model: SettingsModel) {
    val available = model.torrentAccess != null
    val on = rememberPref(model.prefs, TorrentsOnPref).value && available
    SectionScopeLine(SettingsSection.TORRENTS)
    SettingsGroup {
        Box(Modifier.testTag("torrents-switch")) { SwitchRow(Setting.torrentsOn, model.prefs, enabled = available) }
        torrentNote(model, on)?.let { SettingNote(stringResource(it), Modifier.testTag("torrents-note")) }
    }
    SectionHeader(stringResource(SettingsRes.string.torrents_connection), GroupInset)
    SettingsGroup {
        SwitchRow(Setting.torrentsRoutedOnly, model.prefs, enabled = on)
        SwitchRow(Setting.torrentsWifi, model.prefs, enabled = on)
    }
    SectionHeader(stringResource(SettingsRes.string.torrents_sharing), GroupInset)
    SettingsGroup {
        ChoiceRow(Setting.torrentsSpace, model.prefs, SPACE_GB.map { it * 1_000_000_000L to stringResource(SettingsRes.string.dlset_cap_value, it) }, enabled = on)
        ChoiceRow(Setting.torrentsRatio, model.prefs, RATIOS.map { (ratio, label) -> ratio to stringResource(label) }, enabled = on)
    }
}

/** What stands under the switch; null when torrents are [on] and the network leaves them alone. */
@Composable
private fun torrentNote(model: SettingsModel, on: Boolean): StringResource? {
    val access by (model.torrentAccess ?: flowOf(null)).collectAsStateWithLifecycle(null)
    val tunnel = rememberPref(model.prefs, TunnelOnPref).value
    val proxy = rememberPref(model.prefs, ProxyPref).value != null
    return when {
        model.torrentAccess == null -> SettingsRes.string.torrents_unavailable

        !on -> SettingsRes.string.torrents_off_note

        else -> when (access) {
            // why: a resolver alone hides no address, so only the tunnel and a proxy are said to
            TorrentAccess.FEWER_PEOPLE -> if (tunnel) {
                SettingsRes.string.torrents_through_tunnel
            } else if (proxy) {
                SettingsRes.string.torrents_through_proxy
            } else {
                SettingsRes.string.torrents_through_doh
            }

            TorrentAccess.NEEDS_WIFI -> SettingsRes.string.torrents_needs_wifi

            TorrentAccess.NEEDS_ROUTE -> SettingsRes.string.torrents_needs_route

            TorrentAccess.ROUTE_DOWN -> SettingsRes.string.torrents_route_down

            TorrentAccess.OPEN, null -> null
        }
    }
}
