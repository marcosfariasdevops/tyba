package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.core.player.Track
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun languageLabel(tag: String?): String =
    if (tag.isNullOrBlank()) stringResource(Res.string.pickers_unknown_language)
    else java.util.Locale.forLanguageTag(tag).getDisplayLanguage().replaceFirstChar { it.uppercase() }

@Composable
private fun PickerMenu(expanded: Boolean, onDismiss: () -> Unit, entries: List<Triple<String, Boolean, () -> Unit>>) {
    DropdownMenu(expanded, onDismiss) {
        entries.forEach { (label, current, pick) ->
            DropdownMenuItem(
                text = { Text(label) },
                onClick = { pick(); onDismiss() },
                modifier = Modifier.semantics { selected = current },
                trailingIcon = if (current) ({ Icon(Icons.Default.Check, null) }) else null,
            )
        }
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

@Composable
fun SubtitleMenu(expanded: Boolean, onDismiss: () -> Unit, tracks: List<Track>, selected: String?, onPick: (String?) -> Unit) {
    val off = stringResource(Res.string.common_off)
    val labels = tracks.map { it.label ?: languageLabel(it.language) }
    PickerMenu(
        expanded, onDismiss,
        listOf(Triple(off, selected == null) { onPick(null) }) +
            tracks.mapIndexed { i, t -> Triple(labels[i], t.id == selected) { onPick(t.id) } },
    )
}

@Composable
fun SpeedMenu(expanded: Boolean, onDismiss: () -> Unit, speeds: List<Float>, current: Float, onPick: (Float) -> Unit) {
    val normal = stringResource(Res.string.pickers_normal)
    PickerMenu(
        expanded, onDismiss,
        speeds.map { s -> Triple(if (s == 1f) normal else "${s.toString().removeSuffix(".0")}×", s == current) { onPick(s) } },
    )
}
