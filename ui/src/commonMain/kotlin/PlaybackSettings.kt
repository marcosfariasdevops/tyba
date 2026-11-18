package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.historyPaused
import io.gitlab.marcosfariasdev.tyba.core.library.setHistoryPaused
import io.gitlab.marcosfariasdev.tyba.core.player.DEFAULT_QUALITY
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.core.player.defaultQuality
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
    }
    Section(SettingsSection.HISTORY, shown) {
        SwitchRow(stringResource(Res.string.playback_pause_history), stringResource(Res.string.playback_pause_history_hint), paused) {
            scope.launch { library.setHistoryPaused(it) }
        }
    }
}
