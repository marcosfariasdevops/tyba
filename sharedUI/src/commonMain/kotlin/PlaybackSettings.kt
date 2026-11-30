package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GesturesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrustedLinkDomains
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.gesturePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setLinkDomainTrusted
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.KeepAwakePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MusicAudioOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NormalizeVolumePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.QualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SkipSilencePref
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_scope_app
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_scope_system
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.links_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.links_trusted
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.links_trusted_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pickers_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_scale
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val QUALITY_HEIGHTS = listOf(2160, 1440, 1080, 720, 480, 360, 240, 144)

@Composable
internal fun qualityOptions(): List<Pair<Quality, String>> = listOf(Quality.Auto to stringResource(Res.string.pickers_auto)) + QUALITY_HEIGHTS.map { Quality.Max(it) to "${it}p" }

@Composable
internal fun PlaybackSettings(library: Library, shown: SettingsSection?) {
    val scope = rememberCoroutineScope()
    // why: ADR 0061, the per-source history is a page in place, like the pages under Extensions; "" is its list, an id a source's page
    var sources by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = LocalSettingFocus.current
    DisposableEffect(focus.target) {
        if (focus.target in PerSourceRows && sources == null) sources = ""
        onDispose {}
    }
    sources?.let { open ->
        HistorySourcesPage(library, open.ifEmpty { null }, { sources = it.orEmpty() }, { sources = null })
        return
    }
    Section(SettingsSection.QUALITY, shown) {
        ChoiceRow(Setting.playbackQuality, library, qualityOptions())
        Box(Modifier.testTag("audio-quality")) {
            ChoiceRow(Setting.playbackAudioQuality, library, audioQualityOptions())
        }
        SwitchRow(Setting.playbackMusicAudioOnly, library)
        SwitchRow(Setting.playbackSkipSilence, library)
        SwitchRow(Setting.playbackNormalizeVolume, library)
        SwitchRow(Setting.playbackKeepAwake, library)
    }
    Section(SettingsSection.HISTORY, shown) {
        SwitchRow(Setting.playbackPauseHistory, library)
        HistoryKeepRow(library)
        HistorySourcesRow(library) { sources = "" }
        SwitchRow(Setting.trackingAuto, library)
        // why: a plain label, not a heading: ScreensSemanticsTest counts one heading per section
        Text(stringResource(Res.string.tracking_scale), Modifier.padding(start = Spacing.gutter, top = Spacing.lg, bottom = Spacing.xs), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        val scales = ScoreScale.entries.map { it to stringResource(it.label) }
        ChoiceRow(Setting.trackingScaleVideo, library, scales)
        ChoiceRow(Setting.trackingScalePodcast, library, scales)
        ChoiceRow(Setting.trackingScaleMusic, library, scales)
        ChoiceRow(Setting.trackingScaleComic, library, scales)
        ChoiceRow(Setting.trackingScaleBook, library, scales)
    }
    Section(SettingsSection.GESTURES, shown) {
        val all = rememberPref(library, GesturesPref)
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
            val brightness = rememberPref(library, SystemBrightnessPref)
            Box(Modifier.testTag("gestures-brightness-scope")) {
                ChoiceRow(Setting.gesturesBrightnessScope, scopes, brightness.value, enabled = all.value) { system ->
                    brightness.set(system)
                    if (system) levels.requestSystemBrightness()
                }
            }
        }
    }
    Section(SettingsSection.LINKS, shown) {
        val trusted = rememberPref(library, TrustedLinkDomains).value
        if (trusted.isEmpty()) {
            SettingNote(stringResource(Res.string.links_trusted_empty))
        } else {
            SettingNote(stringResource(Res.string.links_trusted))
            trusted.sorted().forEach { domain ->
                SettingRow(domain) {
                    IconButton({ scope.launch { library.setLinkDomainTrusted(domain, false) } }, TrailingIcon) {
                        Icon(Icons.Default.Close, stringResource(Res.string.links_remove, domain))
                    }
                }
            }
        }
    }
}

private val PerSourceRows = setOf(Setting.historySourceRecord, Setting.historySourceKeep, Setting.historySourceClear)
