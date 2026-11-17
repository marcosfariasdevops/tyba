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
import io.gitlab.marcosfariasdev.tyba.core.player.SegmentAction
import io.gitlab.marcosfariasdev.tyba.core.player.defaultQuality
import io.gitlab.marcosfariasdev.tyba.core.player.segmentActions
import io.gitlab.marcosfariasdev.tyba.core.player.setDefaultQuality
import io.gitlab.marcosfariasdev.tyba.core.player.setSegmentAction
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val QUALITY_HEIGHTS = listOf(2160, 1440, 1080, 720, 480, 360, 240, 144)

@Composable
internal fun qualityOptions(): List<Pair<Quality, String>> =
    listOf(Quality.Auto to stringResource(Res.string.pickers_auto)) + QUALITY_HEIGHTS.map { Quality.Max(it) to "${it}p" }

private fun categoryLabel(c: SegmentCategory): StringResource = when (c) {
    SegmentCategory.SPONSOR -> Res.string.segment_sponsor
    SegmentCategory.INTRO -> Res.string.segment_intro
    SegmentCategory.OUTRO -> Res.string.segment_outro
    SegmentCategory.SELFPROMO -> Res.string.segment_selfpromo
    SegmentCategory.INTERACTION -> Res.string.segment_interaction
    SegmentCategory.PREVIEW -> Res.string.segment_preview
    SegmentCategory.FILLER -> Res.string.segment_filler
}

private fun actionLabel(a: SegmentAction): StringResource = when (a) {
    SegmentAction.SKIP -> Res.string.player_skip
    SegmentAction.ASK -> Res.string.playback_ask
    SegmentAction.IGNORE -> Res.string.playback_ignore
}

@Composable
fun PlaybackSettings(library: Library) {
    val scope = rememberCoroutineScope()
    val quality by remember { library.defaultQuality() }.collectAsState(DEFAULT_QUALITY)
    val actions by remember { library.segmentActions() }.collectAsState(emptyMap())
    val paused by remember { library.historyPaused() }.collectAsState(false)
    val segmentOptions = SegmentAction.entries.map { it to stringResource(actionLabel(it)) }

    SectionHeader(stringResource(Res.string.player_quality))
    ChoiceRow(stringResource(Res.string.playback_quality), stringResource(Res.string.playback_quality_hint), qualityOptions(), quality) {
        scope.launch { library.setDefaultQuality(it) }
    }
    SectionHeader(stringResource(Res.string.playback_segments))
    SettingNote(stringResource(Res.string.playback_segments_hint))
    SegmentCategory.entries.forEach { c ->
        ChoiceRow(stringResource(categoryLabel(c)), options = segmentOptions, selected = actions[c] ?: SegmentAction.SKIP) {
            scope.launch { library.setSegmentAction(c, it) }
        }
    }
    SectionHeader(stringResource(Res.string.history_title))
    SwitchRow(stringResource(Res.string.playback_pause_history), stringResource(Res.string.playback_pause_history_hint), paused) {
        scope.launch { library.setHistoryPaused(it) }
    }
}
