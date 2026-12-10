package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OptionId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerCommand
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.speedLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pickers_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pickers_normal
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_audio_language
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_audio_only
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_audio_original
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_loop
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_normalize_volume
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_quality
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_skip_silence
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_sleep_end_of_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_sleep_end_of_item
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_sleep_extend
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_sleep_minutes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_sleep_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_sleep_timer
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_speed
import org.jetbrains.compose.resources.stringResource

/** One row of the options sheet. */
internal sealed interface OptRow {
    class Choice(val label: String, val selected: Boolean, val pick: () -> Unit)
    class Sub(val icon: ImageVector, val label: String, val value: String, val choices: List<Choice>) : OptRow
    class Toggle(val icon: ImageVector, val label: String, val on: Boolean, val flip: () -> Unit) : OptRow
    class Act(val icon: ImageVector, val label: String, val run: () -> Unit) : OptRow
    data object Divider : OptRow
}

/** The control bar's one options surface: a bottom sheet on touch and compact windows, else a menu; a row with choices drills in. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerOptions(open: Boolean, onDismiss: () -> Unit, sheet: Boolean, rows: List<OptRow>) {
    if (!open) return
    var sub by remember { mutableStateOf<OptRow.Sub?>(null) }
    val body: @Composable ColumnScope.() -> Unit = {
        PlayerOptionsBody(rows, onDismiss, sub, { sub = it })
    }
    if (sheet) {
        ModalBottomSheet(onDismiss) { Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = Spacing.xxl), content = body) }
    } // why: Material's menu is at most 280dp wide and keeps its own shape
    else {
        DropdownMenu(true, onDismiss) { Column(Modifier.width(280.dp), content = body) }
    }
}

/** Shared drill-in body used by [PlayerOptions] and the fullscreen/theater side drawer. */
@Composable
internal fun PlayerOptionsBody(rows: List<OptRow>, onDismiss: () -> Unit, sub: OptRow.Sub?, onSub: (OptRow.Sub?) -> Unit) {
    if (sub == null) {
        rows.forEach { r ->
            when (r) {
                is OptRow.Sub -> ListItem(
                    headlineContent = { Text(r.label) },
                    leadingContent = { Icon(r.icon, null) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(r.value, style = MaterialTheme.typography.labelLarge)
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onSub(r) },
                )

                is OptRow.Toggle -> ListItem(
                    headlineContent = { Text(r.label) },
                    leadingContent = { Icon(r.icon, null) },
                    trailingContent = { Switch(r.on, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.toggleable(r.on, role = Role.Switch) { r.flip() },
                )

                is OptRow.Act -> ListItem(
                    headlineContent = { Text(r.label) },
                    leadingContent = { Icon(r.icon, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable {
                        onDismiss()
                        r.run()
                    },
                )

                OptRow.Divider -> HorizontalDivider(Modifier.padding(vertical = Spacing.xs))
            }
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ onSub(null) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nav_back)) }
            Text(sub.label, style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.selectableGroup()) {
            sub.choices.forEach { c ->
                ListItem(
                    headlineContent = { Text(c.label) },
                    leadingContent = { RadioButton(c.selected, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.selectable(c.selected, role = Role.RadioButton) {
                        c.pick()
                        onDismiss()
                    },
                )
            }
        }
    }
}

/** What a menu row shows for [command]: "Auto", "720p", "Normal", "1.25×", the audio name, "Off", "10 minutes", "End of item", "+5 minutes". */
@Composable
internal fun choiceLabel(command: PlayerCommand, audiobook: Boolean = false): String = when (command) {
    is PlayerCommand.SetQuality -> when (val q = command.quality) {
        Quality.Auto -> stringResource(Res.string.pickers_auto)
        is Quality.Max -> "${q.height}p"
    }

    is PlayerCommand.SetSpeed -> if (command.speed == 1f) stringResource(Res.string.pickers_normal) else speedLabel(command.speed)

    is PlayerCommand.SetAudio -> command.choice.let { ch ->
        ch.label ?: if (ch.original) stringResource(Res.string.player_audio_original, languageLabel(ch.language)) else languageLabel(ch.language)
    }

    PlayerCommand.SleepOff -> stringResource(Res.string.player_sleep_off)

    is PlayerCommand.SleepIn -> stringResource(Res.string.player_sleep_minutes, command.minutes)

    // why: ADR 0148, an audiobook's item ends at each chapter
    PlayerCommand.SleepAtEnd -> stringResource(if (audiobook) Res.string.player_sleep_end_of_chapter else Res.string.player_sleep_end_of_item)

    is PlayerCommand.SleepExtend -> stringResource(Res.string.player_sleep_extend, command.minutes)

    is PlayerCommand.SetAudioOnly, is PlayerCommand.SetSkipSilence, is PlayerCommand.SetNormalizeVolume, is PlayerCommand.SetLoop -> ""
}

internal fun optionIcon(id: OptionId): ImageVector = when (id) {
    OptionId.QUALITY -> Icons.Default.HighQuality
    OptionId.SPEED -> Icons.Default.Speed
    OptionId.AUDIO_LANGUAGE -> Icons.Default.RecordVoiceOver
    OptionId.SLEEP_TIMER -> Icons.Default.Bedtime
    OptionId.AUDIO_ONLY -> Icons.Default.Headphones
    OptionId.SKIP_SILENCE -> Icons.Default.GraphicEq
    OptionId.NORMALIZE_VOLUME -> Icons.Default.Equalizer
    OptionId.LOOP -> Icons.Default.Repeat
}

@Composable
internal fun optionTitle(id: OptionId): String = stringResource(
    when (id) {
        OptionId.QUALITY -> Res.string.player_quality
        OptionId.SPEED -> Res.string.player_speed
        OptionId.AUDIO_LANGUAGE -> Res.string.player_audio_language
        OptionId.SLEEP_TIMER -> Res.string.player_sleep_timer
        OptionId.AUDIO_ONLY -> Res.string.player_audio_only
        OptionId.SKIP_SILENCE -> Res.string.player_skip_silence
        OptionId.NORMALIZE_VOLUME -> Res.string.player_normalize_volume
        OptionId.LOOP -> Res.string.player_loop
    },
)
