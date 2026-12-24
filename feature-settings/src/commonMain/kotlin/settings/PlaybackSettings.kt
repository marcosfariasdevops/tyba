package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.gestures_scope_app
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.gestures_scope_system
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.links_remove
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.links_trusted_empty
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.GesturesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TrustedLinkDomains
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TrailingIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.links_trusted
import io.gitlab.marcosfariasdev.tyba.uicore.resources.pickers_auto
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val QUALITY_HEIGHTS = listOf(2160, 1440, 1080, 720, 480, 360, 240, 144)

@Composable
fun qualityOptions(): List<Pair<Quality, String>> = listOf(Quality.Auto to stringResource(CoreRes.string.pickers_auto)) + QUALITY_HEIGHTS.map { Quality.Max(it) to "${it}p" }

/** Playback › Video and audio. */
@Composable
fun PlaybackSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.QUALITY, shown) {
    ChoiceRow(Setting.playbackQuality, model.prefs, qualityOptions())
    Box(Modifier.testTag("audio-quality")) {
        ChoiceRow(Setting.playbackAudioQuality, model.prefs, audioQualityOptions())
    }
    SwitchRow(Setting.playbackMusicAudioOnly, model.prefs)
    SwitchRow(Setting.playbackAutoplay, model.prefs)
    if (model.offersAudioFilters) {
        SwitchRow(Setting.playbackSkipSilence, model.prefs)
        SwitchRow(Setting.playbackNormalizeVolume, model.prefs)
    }
    SwitchRow(Setting.playbackKeepAwake, model.prefs)
    Box(Modifier.testTag("comments-below")) { SwitchRow(Setting.distractionsComments, model.prefs) }
}

/** Feed & library › History; its per-source list is a page in place (docs/ui.md). */
@Composable
fun HistorySection(model: SettingsModel, shown: SettingsSection?, slots: SettingsSlots) {
    val page = LocalOpenPage.current
    val focus = LocalSettingFocus.current
    // why: a search hit on a per-source row opens the Per source page that holds it
    DisposableEffect(focus.target) {
        if (focus.target in PerSourceRows && page.value == null) page.value = InPlace.HISTORY_SOURCES_HIT
        onDispose {}
    }
    Section(SettingsSection.HISTORY, shown) {
        SwitchRow(Setting.playbackPauseHistory, model.prefs)
        slots.historyRows(model) { page.value = InPlace.HISTORY_SOURCES }
    }
}

/** Playback › Gestures. */
@Composable
fun GesturesSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.GESTURES, shown) {
    val all = rememberPref(model.prefs, GesturesPref)
    Box(Modifier.testTag("gestures-all")) {
        SwitchRow(Setting.gesturesEnabled, model.prefs)
    }
    Gesture.entries.forEach { gesture ->
        val setting = when (gesture) {
            Gesture.SWIPE_UP_FULLSCREEN -> Setting.gesturesSwipeUp
            Gesture.SWIPE_DOWN_EXIT_FULLSCREEN -> Setting.gesturesSwipeDown
            Gesture.SWIPE_DOWN_MINIMIZE -> Setting.gesturesMinimize
            Gesture.DRAG_BRIGHTNESS -> Setting.gesturesBrightness
            Gesture.DRAG_VOLUME -> Setting.gesturesVolume
            Gesture.DOUBLE_TAP_SEEK -> Setting.gesturesDoubleTap
            Gesture.HOLD_SPEED -> Setting.gesturesHoldSpeed
            Gesture.PINCH_ZOOM -> Setting.gesturesPinchZoom
        }
        Box(Modifier.testTag("gesture-${gesture.name}")) {
            SwitchRow(setting, model.prefs, enabled = all.value)
        }
    }
    if (model.offersSystemLevels) {
        val scopes = listOf(false to stringResource(SettingsRes.string.gestures_scope_app), true to stringResource(SettingsRes.string.gestures_scope_system))
        Box(Modifier.testTag("gestures-volume-scope")) {
            ChoiceRow(Setting.gesturesVolumeScope, model.prefs, scopes, enabled = all.value)
        }
        val brightness = rememberPref(model.prefs, SystemBrightnessPref)
        Box(Modifier.testTag("gestures-brightness-scope")) {
            ChoiceRow(Setting.gesturesBrightnessScope, scopes, brightness.value, enabled = all.value) { system ->
                brightness.set(system)
                if (system) model.requestSystemBrightness()
            }
        }
    }
}

/** Playback › Links: the domains whose links open without asking. */
@Composable
fun LinksSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.LINKS, shown) {
    val scope = rememberCoroutineScope()
    val trusted = rememberPref(model.prefs, TrustedLinkDomains).value
    if (trusted.isEmpty()) {
        SettingNote(stringResource(SettingsRes.string.links_trusted_empty))
    } else {
        SettingNote(stringResource(CoreRes.string.links_trusted))
        trusted.sorted().forEach { domain ->
            SettingRow(domain) {
                IconAction(Icons.Default.Close, stringResource(SettingsRes.string.links_remove, domain), { scope.launch { model.setLinkDomainTrusted(domain, false) } }, TrailingIcon)
            }
        }
    }
}

private val PerSourceRows = setOf(Setting.historySourceRecord, Setting.historySourceKeep, Setting.historySourceClear)
