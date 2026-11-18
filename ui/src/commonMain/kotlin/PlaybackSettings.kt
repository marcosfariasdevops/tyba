package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.core.library.Gesture
import io.gitlab.marcosfariasdev.tyba.core.library.GestureSettings
import io.gitlab.marcosfariasdev.tyba.core.library.gestures
import io.gitlab.marcosfariasdev.tyba.core.library.setGestureEnabled
import io.gitlab.marcosfariasdev.tyba.core.library.setGesturesEnabled
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.historyPaused
import io.gitlab.marcosfariasdev.tyba.core.library.setHistoryPaused
import io.gitlab.marcosfariasdev.tyba.core.player.DEFAULT_QUALITY
import io.gitlab.marcosfariasdev.tyba.core.player.APP_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.core.player.CAPTIONS_SETTING
import io.gitlab.marcosfariasdev.tyba.core.player.AUDIO_SETTING
import io.gitlab.marcosfariasdev.tyba.core.player.ORIGINAL_AUDIO
import io.gitlab.marcosfariasdev.tyba.core.library.Setting
import io.gitlab.marcosfariasdev.tyba.ui.player.displayLanguage
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.core.player.defaultQuality
import io.gitlab.marcosfariasdev.tyba.core.player.musicAudioOnly
import io.gitlab.marcosfariasdev.tyba.core.player.setMusicAudioOnly
import io.gitlab.marcosfariasdev.tyba.core.player.setDefaultQuality
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// why: the languages most platforms caption, translate or dub into; the app's own language is always offered first
private val CAPTION_LANGUAGES = listOf("ar", "de", "en", "es", "fr", "hi", "id", "it", "ja", "ko", "nl", "pl", "pt", "ru", "sv", "th", "tr", "uk", "vi", "zh")

private val QUALITY_HEIGHTS = listOf(2160, 1440, 1080, 720, 480, 360, 240, 144)

@Composable
internal fun qualityOptions(): List<Pair<Quality, String>> =
    listOf(Quality.Auto to stringResource(Res.string.pickers_auto)) + QUALITY_HEIGHTS.map { Quality.Max(it) to "${it}p" }

@Composable
internal fun PlaybackSettings(library: Library, shown: SettingsSection?) {
    val scope = rememberCoroutineScope()
    val quality by remember { library.defaultQuality() }.collectAsState(DEFAULT_QUALITY)
    val paused by remember { library.historyPaused() }.collectAsState(false)
    val captions by remember { library.db.settings().observe(CAPTIONS_SETTING) }.collectAsState(null)

    Section(SettingsSection.QUALITY, shown) {
        ChoiceRow(stringResource(Res.string.playback_quality), stringResource(Res.string.playback_quality_hint), qualityOptions(), quality) {
            scope.launch { library.setDefaultQuality(it) }
        }
        val music by remember { library.musicAudioOnly() }.collectAsState(false)
        SwitchRow(stringResource(Res.string.playback_music_audio_only), stringResource(Res.string.playback_music_audio_only_hint), music) {
            scope.launch { library.setMusicAudioOnly(it) }
        }
    }
    Section(SettingsSection.AUDIO, shown) {
        val audio by remember { library.db.settings().observe(AUDIO_SETTING) }.collectAsState(null)
        // why: the player saves the track's full tag (pt-BR); the row lists primary languages
        val current = audio.orEmpty().let { if (it == ORIGINAL_AUDIO) it else it.substringBefore('-').substringBefore('_').lowercase() }
        val languages = (CAPTION_LANGUAGES + listOfNotNull(current.takeIf { it.isNotEmpty() && it != ORIGINAL_AUDIO })).distinct()
        val options = listOf("" to stringResource(Res.string.playback_audio_auto), ORIGINAL_AUDIO to stringResource(Res.string.playback_audio_original)) +
            languages.map { it to displayLanguage(it) }.sortedBy { it.second }
        ChoiceRow(stringResource(Res.string.playback_audio), stringResource(Res.string.playback_audio_hint), options, current) {
            scope.launch { if (it.isEmpty()) library.db.settings().delete(AUDIO_SETTING) else library.db.settings().put(Setting(AUDIO_SETTING, it)) }
        }
    }
    Section(SettingsSection.CAPTIONS, shown) {
        val app = java.util.Locale.getDefault().language
        val options = listOf("" to stringResource(Res.string.common_off), APP_LANGUAGE to stringResource(Res.string.playback_captions_app, displayLanguage(app))) +
            CAPTION_LANGUAGES.map { it to displayLanguage(it) }.sortedBy { it.second }
        ChoiceRow(stringResource(Res.string.playback_captions), stringResource(Res.string.playback_captions_hint), options, captions.orEmpty()) {
            scope.launch { if (it.isEmpty()) library.db.settings().delete(CAPTIONS_SETTING) else library.db.settings().put(Setting(CAPTIONS_SETTING, it)) }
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
                scope.launch { library.setGesturesEnabled(it) }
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
                    scope.launch { library.setGestureEnabled(gesture, it) }
                }
            }
        }
    }
}
