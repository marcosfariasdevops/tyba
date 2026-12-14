package io.gitlab.marcosfariasdev.tyba.sharedui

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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GesturesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrustedLinkDomains
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setLinkDomainTrusted
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistoryKeepRow
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistorySourcesRow
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_scope_app
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_scope_system
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.links_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.links_trusted
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.links_trusted_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pickers_auto
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val QUALITY_HEIGHTS = listOf(2160, 1440, 1080, 720, 480, 360, 240, 144)

@Composable
internal fun qualityOptions(): List<Pair<Quality, String>> = listOf(Quality.Auto to stringResource(Res.string.pickers_auto)) + QUALITY_HEIGHTS.map { Quality.Max(it) to "${it}p" }

/** Watching & listening › Playback. */
@Composable
internal fun PlaybackSection(library: Library, shown: SettingsSection?) = Section(SettingsSection.QUALITY, shown) {
    ChoiceRow(Setting.playbackQuality, library, qualityOptions())
    Box(Modifier.testTag("audio-quality")) {
        ChoiceRow(Setting.playbackAudioQuality, library, audioQualityOptions())
    }
    SwitchRow(Setting.playbackMusicAudioOnly, library)
    SwitchRow(Setting.playbackSkipSilence, library)
    SwitchRow(Setting.playbackNormalizeVolume, library)
    SwitchRow(Setting.playbackKeepAwake, library)
    Box(Modifier.testTag("comments-below")) { SwitchRow(Setting.distractionsComments, library) }
}

/** Library & feed › History; its per-source list is a page in place (docs/ui.md). */
@Composable
internal fun HistorySection(library: Library, shown: SettingsSection?) {
    val page = LocalOpenPage.current
    val focus = LocalSettingFocus.current
    // why: a search hit on a per-source row opens the Per source page that holds it
    DisposableEffect(focus.target) {
        if (focus.target in PerSourceRows && page.value == null) page.value = InPlace.HISTORY_SOURCES
        onDispose {}
    }
    Section(SettingsSection.HISTORY, shown) {
        SwitchRow(Setting.playbackPauseHistory, library)
        HistoryKeepRow(library)
        HistorySourcesRow(library) { page.value = InPlace.HISTORY_SOURCES }
    }
}

/** Watching & listening › Gestures. */
@Composable
internal fun GesturesSection(library: Library, shown: SettingsSection?) = Section(SettingsSection.GESTURES, shown) {
    val all = rememberPref(library.prefs, GesturesPref)
    Box(Modifier.testTag("gestures-all")) {
        SwitchRow(Setting.gesturesEnabled, library)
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
            SwitchRow(setting, library, enabled = all.value)
        }
    }
    val levels = LocalPlayerUi.current.platform.levels
    if (levels.offersSystem) {
        val scopes = listOf(false to stringResource(Res.string.gestures_scope_app), true to stringResource(Res.string.gestures_scope_system))
        Box(Modifier.testTag("gestures-volume-scope")) {
            ChoiceRow(Setting.gesturesVolumeScope, library, scopes, enabled = all.value)
        }
        val brightness = rememberPref(library.prefs, SystemBrightnessPref)
        Box(Modifier.testTag("gestures-brightness-scope")) {
            ChoiceRow(Setting.gesturesBrightnessScope, scopes, brightness.value, enabled = all.value) { system ->
                brightness.set(system)
                if (system) levels.requestSystemBrightness()
            }
        }
    }
}

/** Watching & listening › Links: the domains whose links open without asking. */
@Composable
internal fun LinksSection(library: Library, shown: SettingsSection?) = Section(SettingsSection.LINKS, shown) {
    val scope = rememberCoroutineScope()
    val trusted = rememberPref(library.prefs, TrustedLinkDomains).value
    if (trusted.isEmpty()) {
        SettingNote(stringResource(Res.string.links_trusted_empty))
    } else {
        SettingNote(stringResource(Res.string.links_trusted))
        trusted.sorted().forEach { domain ->
            SettingRow(domain) {
                IconAction(Icons.Default.Close, stringResource(Res.string.links_remove, domain), { scope.launch { library.setLinkDomainTrusted(domain, false) } }, TrailingIcon)
            }
        }
    }
}

private val PerSourceRows = setOf(Setting.historySourceRecord, Setting.historySourceKeep, Setting.historySourceClear)
