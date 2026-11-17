package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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

private fun categoryLabel(c: SegmentCategory): StringResource = when (c) {
    SegmentCategory.SPONSOR -> Res.string.playback_segment_sponsor
    SegmentCategory.INTRO -> Res.string.playback_segment_intro
    SegmentCategory.OUTRO -> Res.string.playback_segment_outro
    SegmentCategory.SELFPROMO -> Res.string.playback_segment_selfpromo
    SegmentCategory.INTERACTION -> Res.string.playback_segment_interaction
    SegmentCategory.PREVIEW -> Res.string.playback_segment_preview
    SegmentCategory.FILLER -> Res.string.playback_segment_filler
}

private fun actionLabel(a: SegmentAction): StringResource = when (a) {
    SegmentAction.SKIP -> Res.string.playback_skip
    SegmentAction.ASK -> Res.string.playback_ask
    SegmentAction.IGNORE -> Res.string.playback_ignore
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSettings(library: Library) {
    val scope = rememberCoroutineScope()
    val quality by library.defaultQuality().collectAsState(DEFAULT_QUALITY)
    val actions by library.segmentActions().collectAsState(emptyMap())
    val paused by library.historyPaused().collectAsState(false)
    var menu by remember { mutableStateOf(false) }
    val auto = stringResource(Res.string.pickers_auto)
    fun label(q: Quality) = if (q is Quality.Max) "${q.height}p" else auto

    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.playback_title), style = MaterialTheme.typography.titleMedium)
        ListItem(
            headlineContent = { Text(stringResource(Res.string.playback_quality)) },
            supportingContent = { Text(stringResource(Res.string.playback_quality_hint)) },
            trailingContent = {
                TextButton(onClick = { menu = true }) { Text(label(quality)) }
                DropdownMenu(menu, { menu = false }) {
                    (listOf(Quality.Auto) + QUALITY_HEIGHTS.map { Quality.Max(it) }).forEach { q ->
                        DropdownMenuItem(text = { Text(label(q)) }, onClick = { menu = false; scope.launch { library.setDefaultQuality(q) } })
                    }
                }
            },
        )
        ListItem(
            headlineContent = { Text(stringResource(Res.string.playback_segments)) },
            supportingContent = { Text(stringResource(Res.string.playback_segments_hint)) },
        )
        SegmentCategory.entries.forEach { c ->
            val current = actions[c] ?: SegmentAction.SKIP
            ListItem(
                headlineContent = { Text(stringResource(categoryLabel(c))) },
                trailingContent = {
                    SingleChoiceSegmentedButtonRow {
                        SegmentAction.entries.forEachIndexed { i, a ->
                            SegmentButton(i, SegmentAction.entries.size, current == a, { scope.launch { library.setSegmentAction(c, a) } }, stringResource(actionLabel(a)))
                        }
                    }
                },
            )
        }
        ListItem(
            headlineContent = { Text(stringResource(Res.string.playback_pause_history)) },
            supportingContent = { Text(stringResource(Res.string.playback_pause_history_hint)) },
            trailingContent = { Switch(paused, { scope.launch { library.setHistoryPaused(it) } }) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun androidx.compose.material3.SingleChoiceSegmentedButtonRowScope.SegmentButton(
    index: Int, count: Int, selected: Boolean, onClick: () -> Unit, text: String,
) = SegmentedButton(selected, onClick, SegmentedButtonDefaults.itemShape(index, count)) { Text(text) }
