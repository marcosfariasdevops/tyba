package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.pickers_normal
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop_clear
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop_set_a
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop_set_b
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_aspect_crop
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_aspect_fit
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_aspect_stretch
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_audio_original
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_loop
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_normalize_volume
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_quality
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_skip_silence
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_end_of_chapter
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_end_of_item
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_extend
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_minutes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_off
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_timer
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_speed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_speed_faster
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_speed_reset
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_speed_slower
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_background
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_delay
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_delay_reset
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_size
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume_boost_value
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AbLoop
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioChoice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OptionId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerCommand
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SPEEDS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleAppearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoScaleMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.speedLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.pickers_auto
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_audio_language
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_audio_only
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

/** One row of the options sheet. */
sealed interface OptRow {
    sealed interface Drillable : OptRow {
        val icon: ImageVector
        val label: String
        val value: String
    }

    /** [audio]: the choice is an audio track, drawn after its language's flag. */
    class Choice(val label: String, val selected: Boolean, val audio: AudioChoice? = null, val pick: () -> Unit)
    class Sub(
        override val icon: ImageVector,
        override val label: String,
        override val value: String,
        val choices: List<Choice>,
    ) : Drillable

    class CustomSub(
        override val icon: ImageVector,
        override val label: String,
        override val value: String,
        val content: @Composable (onDismiss: () -> Unit) -> Unit,
    ) : Drillable

    class Toggle(val icon: ImageVector, val label: String, val on: Boolean, val flip: () -> Unit) : OptRow
    class Act(val icon: ImageVector, val label: String, val run: () -> Unit) : OptRow
    data object Divider : OptRow
}

/** The control bar's one options surface: a bottom sheet on touch and compact windows, else a menu; a row with choices drills in. It opens on [start], one of the [rows], or on the list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerOptions(open: Boolean, onDismiss: () -> Unit, sheet: Boolean, rows: List<OptRow>, start: OptRow.Drillable? = null) {
    if (!open) return
    var sub by remember { mutableStateOf(start) }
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

/** Shared drill-in body used by [PlayerOptions] and the fullscreen/theater overlay panel. */
@Composable
fun PlayerOptionsBody(rows: List<OptRow>, onDismiss: () -> Unit, sub: OptRow.Drillable?, onSub: (OptRow.Drillable?) -> Unit) {
    when (sub) {
        null -> rows.forEach { r ->
            when (r) {
                is OptRow.Drillable -> DrillRow(r.icon, r.label, r.value) { onSub(r) }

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

        is OptRow.Sub -> {
            DrillHeader(sub.label) { onSub(null) }
            Column(Modifier.selectableGroup()) {
                sub.choices.forEach { c ->
                    ListItem(
                        headlineContent = { if (c.audio == null) Text(c.label) else LanguageText(c.audio.language, c.label) },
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

        is OptRow.CustomSub -> {
            DrillHeader(sub.label) { onSub(null) }
            sub.content(onDismiss)
        }
    }
}

@Composable
private fun DrillRow(icon: ImageVector, label: String, value: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, null) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(value, style = MaterialTheme.typography.labelLarge)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun DrillHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.nav_back)) }
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
}

private val SPEED_PRESETS = listOf(0.5f, 1f, 1.25f, 1.5f, 2f, 3f)
private val BOOST_PRESETS = listOf(1f, 1.25f, 1.5f, 2f)
private val SUB_SCALE_PRESETS = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f)
private val SUB_BG_PRESETS = listOf(0f, 0.5f, 0.65f, 0.85f, 1f)
private const val SPEED_STEP = 0.05f
private const val DELAY_STEP_MS = 250L

@Composable
fun ExpressiveSpeedPanel(currentSpeed: Float, onSpeed: (Float) -> Unit) {
    val minSpeed = SPEEDS.first()
    val maxSpeed = SPEEDS.last()
    val speedLabelText = stringResource(PlayerRes.string.player_speed)
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            FilledTonalIconButton(
                { onSpeed((currentSpeed - SPEED_STEP).coerceIn(minSpeed, maxSpeed)) },
                enabled = currentSpeed > minSpeed + 0.01f,
                modifier = Modifier.testTag("speed-slower"),
            ) {
                Icon(Icons.Default.Remove, stringResource(PlayerRes.string.player_speed_slower))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    speedLabel(currentSpeed),
                    Modifier.testTag("speed-readout"),
                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                )
                if (abs(currentSpeed - 1f) > 0.01f) {
                    TextButton({ onSpeed(1f) }) { Text(stringResource(PlayerRes.string.player_speed_reset)) }
                }
            }
            FilledTonalIconButton(
                { onSpeed((currentSpeed + SPEED_STEP).coerceIn(minSpeed, maxSpeed)) },
                enabled = currentSpeed < maxSpeed - 0.01f,
                modifier = Modifier.testTag("speed-faster"),
            ) {
                Icon(Icons.Default.Add, stringResource(PlayerRes.string.player_speed_faster))
            }
        }
        Slider(
            value = currentSpeed.coerceIn(minSpeed, maxSpeed),
            onValueChange = { onSpeed((it * 20f).roundToInt() / 20f) },
            valueRange = minSpeed..maxSpeed,
            steps = ((maxSpeed - minSpeed) / SPEED_STEP).roundToInt() - 1,
            modifier = Modifier.fillMaxWidth().testTag("speed-slider").semantics { contentDescription = speedLabelText },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            SPEED_PRESETS.forEach { preset ->
                val selected = abs(currentSpeed - preset) < 0.02f
                FilterChip(
                    selected = selected,
                    onClick = { onSpeed(preset) },
                    label = { Text(speedLabel(preset)) },
                    modifier = Modifier.testTag("speed-chip-${speedLabel(preset)}"),
                )
            }
        }
    }
}

@Composable
fun VolumeBoostPanel(currentBoost: Float, onBoost: (Float) -> Unit) {
    val pct = (currentBoost * 100f).roundToInt()
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            stringResource(PlayerRes.string.player_volume_boost_value, pct),
            Modifier.align(Alignment.CenterHorizontally).testTag("boost-readout"),
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
        )
        Slider(
            value = currentBoost.coerceIn(1f, 2f),
            onValueChange = { onBoost(((it * 20f).roundToInt() / 20f).coerceIn(1f, 2f)) },
            valueRange = 1f..2f,
            steps = 19,
            modifier = Modifier.fillMaxWidth().testTag("boost-slider"),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            BOOST_PRESETS.forEach { preset ->
                val presetPct = (preset * 100f).roundToInt()
                FilterChip(
                    selected = abs(currentBoost - preset) < 0.02f,
                    onClick = { onBoost(preset) },
                    label = { Text(stringResource(PlayerRes.string.player_volume_boost_value, presetPct)) },
                    modifier = Modifier.testTag("boost-chip-$presetPct"),
                )
            }
        }
    }
}

@Composable
fun AbLoopPanel(
    loop: AbLoop,
    positionMillis: Long,
    onSetA: () -> Unit,
    onSetB: () -> Unit,
    onClear: () -> Unit,
) {
    val aTime = formatTime(loop.startMillis ?: positionMillis)
    val bTime = formatTime(loop.endMillis ?: positionMillis)
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        FilledTonalButton(onSetA, Modifier.fillMaxWidth().testTag("ab-set-a")) {
            Text(stringResource(PlayerRes.string.player_ab_loop_set_a, aTime))
        }
        FilledTonalButton(onSetB, Modifier.fillMaxWidth().testTag("ab-set-b")) {
            Text(stringResource(PlayerRes.string.player_ab_loop_set_b, bTime))
        }
        if (loop.startMillis != null || loop.endMillis != null) {
            OutlinedButton(onClear, Modifier.fillMaxWidth().testTag("ab-clear")) {
                Text(stringResource(PlayerRes.string.player_ab_loop_clear))
            }
        }
    }
}

@Composable
fun SubtitleTuningSection(
    appearance: SubtitleAppearance,
    delayMillis: Long,
    delayRange: LongRange,
    onScale: (Float) -> Unit,
    onBgAlpha: (Float) -> Unit,
    onDelay: (Long) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(stringResource(PlayerRes.string.player_subtitle_size), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            SUB_SCALE_PRESETS.forEach { preset ->
                val pct = (preset * 100f).roundToInt()
                FilterChip(
                    selected = abs(appearance.scale - preset) < 0.05f,
                    onClick = { onScale(preset) },
                    label = { Text(stringResource(PlayerRes.string.player_volume_boost_value, pct)) },
                    modifier = Modifier.testTag("sub-scale-$pct"),
                )
            }
        }
        Text(stringResource(PlayerRes.string.player_subtitle_background), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            SUB_BG_PRESETS.forEach { preset ->
                val pct = (preset * 100f).roundToInt()
                FilterChip(
                    selected = abs(appearance.backgroundAlpha - preset) < 0.05f,
                    onClick = { onBgAlpha(preset) },
                    label = { Text(stringResource(PlayerRes.string.player_volume_boost_value, pct)) },
                    modifier = Modifier.testTag("sub-bg-$pct"),
                )
            }
        }
        Text(stringResource(PlayerRes.string.player_subtitle_delay), style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            FilledTonalIconButton(
                { onDelay((delayMillis - DELAY_STEP_MS).coerceIn(delayRange.first, delayRange.last)) },
                enabled = delayMillis > delayRange.first,
                modifier = Modifier.testTag("sub-delay-minus"),
            ) {
                Icon(Icons.Default.Remove, "-0.25 s")
            }
            Text(
                formatDelaySeconds(delayMillis),
                Modifier.weight(1f).testTag("sub-delay-readout"),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            )
            FilledTonalIconButton(
                { onDelay((delayMillis + DELAY_STEP_MS).coerceIn(delayRange.first, delayRange.last)) },
                enabled = delayMillis < delayRange.last,
                modifier = Modifier.testTag("sub-delay-plus"),
            ) {
                Icon(Icons.Default.Add, "+0.25 s")
            }
            if (delayMillis != 0L) {
                TextButton({ onDelay(0L) }, Modifier.testTag("sub-delay-reset")) {
                    Text(stringResource(PlayerRes.string.player_subtitle_delay_reset))
                }
            }
        }
    }
}

fun formatDelaySeconds(delayMillis: Long): String {
    val sign = when {
        delayMillis > 0L -> "+"
        delayMillis < 0L -> "-"
        else -> ""
    }
    val hundredths = (abs(delayMillis) / 10L).toInt()
    val whole = hundredths / 100
    val frac = hundredths % 100
    return "$sign$whole.${frac.toString().padStart(2, '0')} s"
}

@Composable
fun scaleModeLabel(mode: VideoScaleMode): String = stringResource(
    when (mode) {
        VideoScaleMode.FIT -> PlayerRes.string.player_aspect_fit
        VideoScaleMode.CROP -> PlayerRes.string.player_aspect_crop
        VideoScaleMode.STRETCH -> PlayerRes.string.player_aspect_stretch
    },
)

/** What a menu row shows for [command]: "Auto", "720p", "Normal", "1.25×", the audio name, "Off", "10 minutes", "End of item", "+5 minutes". */
@Composable
fun choiceLabel(command: PlayerCommand, audiobook: Boolean = false): String = when (command) {
    is PlayerCommand.SetQuality -> when (val q = command.quality) {
        Quality.Auto -> stringResource(CoreRes.string.pickers_auto)
        is Quality.Max -> "${q.height}p"
    }

    is PlayerCommand.SetSpeed -> if (command.speed == 1f) stringResource(PlayerRes.string.pickers_normal) else speedLabel(command.speed)

    is PlayerCommand.SetAudio -> command.choice.let { ch ->
        ch.label ?: if (ch.original) stringResource(PlayerRes.string.player_audio_original, languageLabel(ch.language)) else languageLabel(ch.language)
    }

    PlayerCommand.SleepOff -> stringResource(PlayerRes.string.player_sleep_off)

    is PlayerCommand.SleepIn -> stringResource(PlayerRes.string.player_sleep_minutes, command.minutes)

    // why: docs/library.md, an audiobook's item ends at each chapter
    PlayerCommand.SleepAtEnd -> stringResource(if (audiobook) PlayerRes.string.player_sleep_end_of_chapter else PlayerRes.string.player_sleep_end_of_item)

    is PlayerCommand.SleepExtend -> stringResource(PlayerRes.string.player_sleep_extend, command.minutes)

    is PlayerCommand.SetAudioOnly, is PlayerCommand.SetSkipSilence, is PlayerCommand.SetNormalizeVolume, is PlayerCommand.SetLoop -> ""
}

fun optionIcon(id: OptionId): ImageVector = when (id) {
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
fun optionTitle(id: OptionId): String = stringResource(
    when (id) {
        OptionId.QUALITY -> PlayerRes.string.player_quality
        OptionId.SPEED -> PlayerRes.string.player_speed
        OptionId.AUDIO_LANGUAGE -> CoreRes.string.player_audio_language
        OptionId.SLEEP_TIMER -> PlayerRes.string.player_sleep_timer
        OptionId.AUDIO_ONLY -> CoreRes.string.player_audio_only
        OptionId.SKIP_SILENCE -> PlayerRes.string.player_skip_silence
        OptionId.NORMALIZE_VOLUME -> PlayerRes.string.player_normalize_volume
        OptionId.LOOP -> PlayerRes.string.player_loop
    },
)
