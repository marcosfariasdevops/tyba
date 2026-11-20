package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.core.library.Gesture
import io.gitlab.marcosfariasdev.tyba.core.library.GestureSettings
import io.gitlab.marcosfariasdev.tyba.core.library.gestures
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.setLinkDomainTrusted
import io.gitlab.marcosfariasdev.tyba.core.library.trustedLinkDomains
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import io.gitlab.marcosfariasdev.tyba.core.library.GesturesPref
import io.gitlab.marcosfariasdev.tyba.core.library.gesturePref
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.library.historyPaused
import io.gitlab.marcosfariasdev.tyba.core.library.setHistoryPaused
import io.gitlab.marcosfariasdev.tyba.core.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.core.extension.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.core.player.DEFAULT_QUALITY
import io.gitlab.marcosfariasdev.tyba.core.player.defaultAudioQuality
import io.gitlab.marcosfariasdev.tyba.core.player.setDefaultAudioQuality
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.core.player.defaultQuality
import io.gitlab.marcosfariasdev.tyba.core.player.musicAudioOnly
import io.gitlab.marcosfariasdev.tyba.core.player.setMusicAudioOnly
import io.gitlab.marcosfariasdev.tyba.core.player.setDefaultQuality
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
    val quality by remember { library.defaultQuality() }.collectAsState(DEFAULT_QUALITY)
    val paused by remember { library.historyPaused() }.collectAsState(false)

    Section(SettingsSection.QUALITY, shown) {
        ChoiceRow(stringResource(Res.string.playback_quality), stringResource(Res.string.playback_quality_hint), qualityOptions(), quality) {
            scope.launch { library.setDefaultQuality(it) }
        }
        val audioQuality by remember { library.defaultAudioQuality() }.collectAsState(AudioQuality.HIGH)
        Box(Modifier.testTag("audio-quality")) {
            ChoiceRow(stringResource(Res.string.playback_audio_quality), stringResource(Res.string.playback_audio_quality_hint), audioQualityOptions(), audioQuality) {
                scope.launch { library.setDefaultAudioQuality(it) }
            }
        }
        val music by remember { library.musicAudioOnly() }.collectAsState(false)
        SwitchRow(stringResource(Res.string.playback_music_audio_only), stringResource(Res.string.playback_music_audio_only_hint), music) {
            scope.launch { library.setMusicAudioOnly(it) }
        }
    }
    Section(SettingsSection.COMMENTS, shown) {
        val below = rememberPref(library, CommentsBelowPref)
        Box(Modifier.testTag("comments-below")) {
            SwitchRow(stringResource(Res.string.playback_comments_below), stringResource(Res.string.playback_comments_below_hint), below.value) { below.set(it) }
        }
    }
    Section(SettingsSection.HISTORY, shown) {
        SwitchRow(stringResource(Res.string.playback_pause_history), stringResource(Res.string.playback_pause_history_hint), paused) {
            scope.launch { library.setHistoryPaused(it) }
        }
    }
    Section(SettingsSection.GESTURES, shown) {
        val g by remember { library.gestures() }.collectAsState(GestureSettings())
        Box(Modifier.testTag("gestures-all")) {
            SwitchRow(stringResource(Res.string.gestures_enabled), stringResource(Res.string.gestures_enabled_hint), g.enabled) {
                scope.launch { library.set(GesturesPref, it) }
            }
        }
        Gesture.entries.forEach { gesture ->
            val (title, hint) = when (gesture) {
                Gesture.SWIPE_UP_FULLSCREEN -> Res.string.gestures_swipe_up to null
                Gesture.SWIPE_DOWN_EXIT_FULLSCREEN -> Res.string.gestures_swipe_down to null
                Gesture.DRAG_VOLUME -> Res.string.gestures_volume to Res.string.gestures_volume_hint
            }
            Box(Modifier.testTag("gesture-${gesture.name}")) {
                SwitchRow(stringResource(title), hint?.let { stringResource(it) }, gesture !in g.off, enabled = g.enabled) {
                    scope.launch { library.set(gesturePref(gesture), it) }
                }
            }
        }
    }
    Section(SettingsSection.LINKS, shown) {
        val trusted by remember { library.trustedLinkDomains() }.collectAsState(emptySet())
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
