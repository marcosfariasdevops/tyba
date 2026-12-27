package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop_off
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop_pending
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop_range
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_comments
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_end_chapter_label
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_end_label
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_off
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume_boost
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume_boost_value
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AbLoop
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ControlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerCommand
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SleepState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

// why: the video's Options and the audio page's offer the same settings, so each row is built here once

/** What the sleep timer shows: the time left, or the end it waits for; an audiobook's item ends at each chapter (docs/library.md). */
@Composable
fun sleepTimerLabel(sleep: SleepState, audiobook: Boolean): String = when (sleep) {
    SleepState.Off -> stringResource(PlayerRes.string.player_sleep_off)
    is SleepState.Counting -> formatTime(sleep.remainingMillis)
    SleepState.EndOfItem -> stringResource(if (audiobook) PlayerRes.string.player_sleep_end_chapter_label else PlayerRes.string.player_sleep_end_label)
    SleepState.Fading -> formatTime(0)
}

/** The A-B loop's span ("1:00 – 2:00"), its start alone while the end is not set, or Off. */
@Composable
fun abLoopLabel(loop: AbLoop): String {
    val start = loop.startMillis ?: return stringResource(PlayerRes.string.player_ab_loop_off)
    val end = loop.endMillis
    return if (end != null && end > start) stringResource(PlayerRes.string.player_ab_loop_range, formatTime(start), formatTime(end)) else stringResource(PlayerRes.string.player_ab_loop_pending, formatTime(start))
}

@Composable
fun speedOption(row: OptionRow.Menu, c: ControlState, es: EngineState, controller: PlayerController): OptRow.CustomSub = OptRow.CustomSub(optionIcon(row.id), optionTitle(row.id), c.speedLabel) { ExpressiveSpeedPanel(es.speed, controller::setSpeed) }

/** The row of a menu that is a list of choices, which shows [value], or the choice picked without one. */
@Composable
fun choicesOption(row: OptionRow.Menu, audiobook: Boolean, controller: PlayerController, value: String? = null): OptRow.Sub {
    val choices = row.choices.map { ch -> OptRow.Choice(choiceLabel(ch.command, audiobook), ch.checked, (ch.command as? PlayerCommand.SetAudio)?.choice) { controller.perform(ch.command) } }
    return OptRow.Sub(optionIcon(row.id), optionTitle(row.id), value ?: choices.firstOrNull { it.selected }?.label.orEmpty(), choices)
}

@Composable
fun toggleOption(row: OptionRow.Toggle, controller: PlayerController): OptRow.Toggle = OptRow.Toggle(optionIcon(row.id), optionTitle(row.id), row.on) { controller.perform(row.command) }

/** How timed comments and chat are drawn, one of [offered]. */
@Composable
fun commentsOption(mode: CommentsMode, onMode: (CommentsMode) -> Unit, offered: List<CommentsMode> = CommentsMode.entries): OptRow.Sub = OptRow.Sub(
    Icons.AutoMirrored.Filled.Comment,
    stringResource(PlayerRes.string.player_comments),
    stringResource(commentsModeLabel(mode)),
    offered.map { m -> OptRow.Choice(stringResource(commentsModeLabel(m)), m == mode) { onMode(m) } },
)

@Composable
fun volumeBoostOption(c: ControlState, controller: PlayerController): OptRow.CustomSub = OptRow.CustomSub(
    Icons.AutoMirrored.Filled.VolumeUp,
    stringResource(PlayerRes.string.player_volume_boost),
    stringResource(PlayerRes.string.player_volume_boost_value, (c.volumeBoost * 100f).roundToInt()),
) { VolumeBoostPanel(c.volumeBoost, controller::setVolumeBoost) }

@Composable
fun abLoopOption(loop: AbLoop, es: EngineState, controller: PlayerController): OptRow.CustomSub = OptRow.CustomSub(Icons.Default.Repeat, stringResource(PlayerRes.string.player_ab_loop), abLoopLabel(loop)) {
    AbLoopPanel(loop, es.positionMillis, onSetA = { controller.setLoopStart() }, onSetB = { controller.setLoopEnd() }, onClear = controller::clearAbLoop)
}
