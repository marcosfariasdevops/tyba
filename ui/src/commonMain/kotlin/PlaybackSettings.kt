package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.core.library.Gesture
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.setLinkDomainTrusted
import io.gitlab.marcosfariasdev.tyba.core.library.TrustedLinkDomains
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import io.gitlab.marcosfariasdev.tyba.core.library.GesturesPref
import io.gitlab.marcosfariasdev.tyba.core.library.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.core.library.gesturePref
import io.gitlab.marcosfariasdev.tyba.core.player.AudioQualityPref
import io.gitlab.marcosfariasdev.tyba.core.player.MusicAudioOnlyPref
import io.gitlab.marcosfariasdev.tyba.core.player.NormalizeVolumePref
import io.gitlab.marcosfariasdev.tyba.core.player.SkipSilencePref
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.core.player.QualityPref
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val QUALITY_HEIGHTS = listOf(2160, 1440, 1080, 720, 480, 360, 240, 144)

@Composable
internal fun qualityOptions(): List<Pair<Quality, String>> =
    listOf(Quality.Auto to stringResource(Res.string.pickers_auto)) + QUALITY_HEIGHTS.map { Quality.Max(it) to "${it}p" }

@Composable
internal fun PlaybackSettings(library: Library, shown: SettingsSection?) {
    val scope = rememberCoroutineScope()
    Section(SettingsSection.QUALITY, shown) {
        val quality = rememberPref(library, QualityPref)
        ChoiceRow(stringResource(Res.string.playback_quality), stringResource(Res.string.playback_quality_hint), qualityOptions(), quality.value) { quality.set(it) }
        val audioQuality = rememberPref(library, AudioQualityPref)
        Box(Modifier.testTag("audio-quality")) {
            ChoiceRow(stringResource(Res.string.playback_audio_quality), stringResource(Res.string.playback_audio_quality_hint), audioQualityOptions(), audioQuality.value) { audioQuality.set(it) }
        }
        val music = rememberPref(library, MusicAudioOnlyPref)
        SwitchRow(stringResource(Res.string.playback_music_audio_only), stringResource(Res.string.playback_music_audio_only_hint), music.value) { music.set(it) }
        val skipSilence = rememberPref(library, SkipSilencePref)
        SwitchRow(stringResource(Res.string.playback_skip_silence), stringResource(Res.string.playback_skip_silence_hint), skipSilence.value) { skipSilence.set(it) }
        val normalize = rememberPref(library, NormalizeVolumePref)
        SwitchRow(stringResource(Res.string.playback_normalize_volume), stringResource(Res.string.playback_normalize_volume_hint), normalize.value) { normalize.set(it) }
    }
    Section(SettingsSection.HISTORY, shown) {
        val paused = rememberPref(library, HistoryPausedPref)
        SwitchRow(stringResource(Res.string.playback_pause_history), stringResource(Res.string.playback_pause_history_hint), paused.value) { paused.set(it) }
    }
    Section(SettingsSection.GESTURES, shown) {
        val all = rememberPref(library, GesturesPref)
        Box(Modifier.testTag("gestures-all")) {
            SwitchRow(stringResource(Res.string.gestures_enabled), stringResource(Res.string.gestures_enabled_hint), all.value) { all.set(it) }
        }
        Gesture.entries.forEach { gesture ->
            val (title, hint) = when (gesture) {
                Gesture.SWIPE_UP_FULLSCREEN -> Res.string.gestures_swipe_up to null
                Gesture.SWIPE_DOWN_EXIT_FULLSCREEN -> Res.string.gestures_swipe_down to null
                Gesture.DRAG_VOLUME -> Res.string.gestures_volume to Res.string.gestures_volume_hint
                Gesture.DOUBLE_TAP_SEEK -> Res.string.gestures_double_tap to Res.string.gestures_double_tap_hint
            }
            val on = rememberPref(library, gesturePref(gesture))
            Box(Modifier.testTag("gesture-${gesture.name}")) {
                SwitchRow(stringResource(title), hint?.let { stringResource(it) }, on.value, enabled = all.value) { on.set(it) }
            }
        }
    }
    Section(SettingsSection.LINKS, shown) {
        val trusted = rememberPref(library, TrustedLinkDomains).value
        if (trusted.isEmpty()) SettingNote(stringResource(Res.string.links_trusted_empty))
        else {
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

/** Playback settings, searched from Settings. */
internal val PlaybackSearch = listOf(
    SettingEntry(SettingsSection.QUALITY, Res.string.playback_quality, Res.string.playback_quality_hint),
    SettingEntry(SettingsSection.QUALITY, Res.string.playback_audio_quality, Res.string.playback_audio_quality_hint),
    SettingEntry(SettingsSection.QUALITY, Res.string.playback_music_audio_only, Res.string.playback_music_audio_only_hint),
    SettingEntry(SettingsSection.QUALITY, Res.string.playback_skip_silence, Res.string.playback_skip_silence_hint),
    SettingEntry(SettingsSection.QUALITY, Res.string.playback_normalize_volume, Res.string.playback_normalize_volume_hint),
    SettingEntry(SettingsSection.HISTORY, Res.string.playback_pause_history, Res.string.playback_pause_history_hint),
    SettingEntry(SettingsSection.GESTURES, Res.string.gestures_enabled, Res.string.gestures_enabled_hint),
    SettingEntry(SettingsSection.GESTURES, Res.string.gestures_swipe_up),
    SettingEntry(SettingsSection.GESTURES, Res.string.gestures_swipe_down),
    SettingEntry(SettingsSection.GESTURES, Res.string.gestures_volume, Res.string.gestures_volume_hint),
    SettingEntry(SettingsSection.GESTURES, Res.string.gestures_double_tap, Res.string.gestures_double_tap_hint),
    SettingEntry(SettingsSection.LINKS, Res.string.links_title, Res.string.links_trusted),
)
