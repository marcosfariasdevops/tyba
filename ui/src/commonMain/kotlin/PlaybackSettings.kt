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
import io.gitlab.marcosfariasdev.tyba.core.player.KeepAwakePref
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
        ChoiceRow(Setting.playbackQuality, qualityOptions(), quality.value) { quality.set(it) }
        val audioQuality = rememberPref(library, AudioQualityPref)
        Box(Modifier.testTag("audio-quality")) {
            ChoiceRow(Setting.playbackAudioQuality, audioQualityOptions(), audioQuality.value) { audioQuality.set(it) }
        }
        val music = rememberPref(library, MusicAudioOnlyPref)
        SwitchRow(Setting.playbackMusicAudioOnly, music.value) { music.set(it) }
        val skipSilence = rememberPref(library, SkipSilencePref)
        SwitchRow(Setting.playbackSkipSilence, skipSilence.value) { skipSilence.set(it) }
        val normalize = rememberPref(library, NormalizeVolumePref)
        SwitchRow(Setting.playbackNormalizeVolume, normalize.value) { normalize.set(it) }
        val keepAwake = rememberPref(library, KeepAwakePref)
        SwitchRow(Setting.playbackKeepAwake, keepAwake.value) { keepAwake.set(it) }
    }
    Section(SettingsSection.HISTORY, shown) {
        val paused = rememberPref(library, HistoryPausedPref)
        SwitchRow(Setting.playbackPauseHistory, paused.value) { paused.set(it) }
    }
    Section(SettingsSection.GESTURES, shown) {
        val all = rememberPref(library, GesturesPref)
        Box(Modifier.testTag("gestures-all")) {
            SwitchRow(Setting.gesturesEnabled, all.value) { all.set(it) }
        }
        Gesture.entries.forEach { gesture ->
            val setting = when (gesture) {
                Gesture.SWIPE_UP_FULLSCREEN -> Setting.gesturesSwipeUp
                Gesture.SWIPE_DOWN_EXIT_FULLSCREEN -> Setting.gesturesSwipeDown
                Gesture.DRAG_VOLUME -> Setting.gesturesVolume
                Gesture.DOUBLE_TAP_SEEK -> Setting.gesturesDoubleTap
            }
            val on = rememberPref(library, gesturePref(gesture))
            Box(Modifier.testTag("gesture-${gesture.name}")) {
                SwitchRow(setting, on.value, enabled = all.value) { on.set(it) }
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
