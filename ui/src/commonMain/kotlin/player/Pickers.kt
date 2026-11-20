package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.core.player.SLEEP_MINUTES
import io.gitlab.marcosfariasdev.tyba.core.player.SleepState
import io.gitlab.marcosfariasdev.tyba.core.player.SleepTimer
import io.gitlab.marcosfariasdev.tyba.core.player.Track
import io.gitlab.marcosfariasdev.tyba.ui.ScrollMenu
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

internal fun displayLanguage(tag: String): String =
    java.util.Locale.forLanguageTag(tag).getDisplayLanguage().ifEmpty { tag }.replaceFirstChar { it.uppercase() }

@Composable
internal fun languageLabel(tag: String?): String =
    if (tag.isNullOrBlank()) stringResource(Res.string.pickers_unknown_language) else displayLanguage(tag)

@Composable
private fun PickerMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    entries: List<Triple<String, Boolean, () -> Unit>>,
    footer: @Composable ColumnScope.() -> Unit = {},
) {
    ScrollMenu(expanded, onDismiss, entries.indexOfFirst { it.second }) {
        entries.forEach { (label, current, pick) ->
            DropdownMenuItem(
                text = { Text(label) },
                onClick = { pick(); onDismiss() },
                modifier = Modifier.semantics { selected = current },
                trailingIcon = if (current) ({ Icon(Icons.Default.Check, null) }) else null,
            )
        }
        footer()
    }
}

@Composable
fun QualityMenu(expanded: Boolean, onDismiss: () -> Unit, heights: List<Int>, current: Quality, onPick: (Quality) -> Unit) {
    val auto = stringResource(Res.string.pickers_auto)
    PickerMenu(
        expanded, onDismiss,
        listOf(Triple(auto, current == Quality.Auto) { onPick(Quality.Auto) }) +
            heights.sortedDescending().map { h -> Triple("${h}p", current == Quality.Max(h)) { onPick(Quality.Max(h)) } },
    )
}

data class AudioOption(val id: String, val label: String)

@Composable
fun AudioMenu(expanded: Boolean, onDismiss: () -> Unit, options: List<AudioOption>, selected: String?, onPick: (AudioOption) -> Unit) =
    PickerMenu(expanded, onDismiss, options.map { o -> Triple(o.label, o.id == selected) { onPick(o) } })

/** [onTranslate]: opens the machine-translation languages; null when the source offers none. */
@Composable
fun SubtitleMenu(expanded: Boolean, onDismiss: () -> Unit, tracks: List<Track>, selected: String?, onPick: (String?) -> Unit, onTranslate: (() -> Unit)? = null) {
    val off = stringResource(Res.string.common_off)
    val labels = tracks.map { it.label ?: languageLabel(it.language) }
    PickerMenu(
        expanded, onDismiss,
        listOf(Triple(off, selected == null) { onPick(null) }) +
            tracks.mapIndexed { i, t -> Triple(labels[i], t.id == selected) { onPick(t.id) } },
    ) {
        if (onTranslate != null) DropdownMenuItem(
            text = { Text(stringResource(Res.string.player_subtitles_translate)) },
            onClick = onTranslate,
            leadingIcon = { Icon(Icons.Default.Translate, null) },
            trailingIcon = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
        )
    }
}

/** Machine-translation targets, the app's language first, then by name. */
@Composable
fun TranslateMenu(expanded: Boolean, onDismiss: () -> Unit, languages: List<String>, current: String?, onPick: (String) -> Unit) {
    val mine = java.util.Locale.getDefault().language
    val sorted = languages.map { it to displayLanguage(it) }
        .sortedWith(compareBy<Pair<String, String>> { it.first.substringBefore('-') != mine }.thenBy { it.second })
    PickerMenu(expanded, onDismiss, sorted.map { (tag, name) -> Triple(name, tag == current) { onPick(tag) } })
}

@Composable
fun SpeedMenu(expanded: Boolean, onDismiss: () -> Unit, speeds: List<Float>, current: Float, onPick: (Float) -> Unit) {
    val normal = stringResource(Res.string.pickers_normal)
    PickerMenu(
        expanded, onDismiss,
        speeds.map { s -> Triple(if (s == 1f) normal else "${s.toString().removeSuffix(".0")}×", s == current) { onPick(s) } },
    )
}

@Composable
fun SleepMenu(expanded: Boolean, onDismiss: () -> Unit, state: SleepState, timer: SleepTimer) {
    val extend = 5
    PickerMenu(
        expanded, onDismiss,
        buildList {
            add(Triple(stringResource(Res.string.player_sleep_off), state == SleepState.Off) { timer.cancel() })
            SLEEP_MINUTES.forEach { m -> add(Triple(stringResource(Res.string.player_sleep_minutes, m), false) { timer.start(m) }) }
            add(Triple(stringResource(Res.string.player_sleep_end_of_item), state == SleepState.EndOfItem) { timer.endOfItem() })
            if (state is SleepState.Counting) add(Triple(stringResource(Res.string.player_sleep_extend, extend), false) { timer.extend(extend) })
        },
    )
}
