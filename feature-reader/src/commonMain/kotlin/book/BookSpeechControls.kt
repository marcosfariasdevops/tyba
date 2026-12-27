package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_audio_unavailable
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_empty
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_pause
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_play
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_speed
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_speed_value
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_starting
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_stop
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_timer
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_timer_chapter
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_timer_minutes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_timer_off
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_title
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_unavailable
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_voice_unavailable
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_close
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookReadAloudState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookSpeechSpeed
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookSpeechStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookSpeechTimer
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

fun BookSpeechStatus.message(): StringResource? = when (this) {
    BookSpeechStatus.STARTING -> ReaderRes.string.book_speech_starting
    BookSpeechStatus.UNAVAILABLE -> ReaderRes.string.book_speech_unavailable
    BookSpeechStatus.VOICE_UNAVAILABLE -> ReaderRes.string.book_speech_voice_unavailable
    BookSpeechStatus.AUDIO_UNAVAILABLE -> ReaderRes.string.book_speech_audio_unavailable
    BookSpeechStatus.EMPTY -> ReaderRes.string.book_speech_empty
    else -> null
}

@Composable
fun BookSpeechControls(
    state: BookReadAloudState,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onSpeed: (BookSpeechSpeed) -> Unit,
    onTimer: (BookSpeechTimer) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playing = state.status == BookSpeechStatus.PLAYING
    val starting = state.status == BookSpeechStatus.STARTING
    val active = playing || starting || state.status == BookSpeechStatus.PAUSED
    AdaptiveDialog(onDismiss = onClose, tag = "book-speech-controls") { padding ->
        Column(modifier.then(padding)) {
            Text(
                stringResource(ReaderRes.string.book_speech_title),
                Modifier.padding(bottom = Spacing.sm).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            ListItem(
                headlineContent = {
                    TextButton(if (playing) onPause else onPlay, enabled = !starting) {
                        Text(stringResource(if (playing) ReaderRes.string.book_speech_pause else ReaderRes.string.book_speech_play))
                    }
                },
                trailingContent = { TextButton(onStop, enabled = active) { Text(stringResource(ReaderRes.string.book_speech_stop)) } },
            )
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                state.status.message()?.let { message ->
                    ListItem(
                        headlineContent = { Text(stringResource(message)) },
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                SpeechOptions(stringResource(ReaderRes.string.book_speech_speed), BookSpeechSpeed.entries, state.speed, onSpeed) { speed ->
                    stringResource(ReaderRes.string.book_speech_speed_value, speed.multiplier.toString().removeSuffix(".0"))
                }
                SpeechOptions(stringResource(ReaderRes.string.book_speech_timer), BookSpeechTimer.entries, state.timer, onTimer) { timer ->
                    when (timer) {
                        BookSpeechTimer.OFF -> stringResource(ReaderRes.string.book_speech_timer_off)
                        BookSpeechTimer.CHAPTER -> stringResource(ReaderRes.string.book_speech_timer_chapter)
                        else -> stringResource(ReaderRes.string.book_speech_timer_minutes, checkNotNull(timer.minutes))
                    }
                }
            }
            TextButton(onClose, Modifier.align(Alignment.End)) { Text(stringResource(ReaderRes.string.reader_close)) }
        }
    }
}

@Composable
private fun <T> SpeechOptions(
    title: String,
    options: List<T>,
    selected: T,
    onSelection: (T) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (T) -> String,
) {
    Column(modifier.selectableGroup()) {
        ListItem(
            headlineContent = { Text(title, style = MaterialTheme.typography.titleSmall) },
            modifier = Modifier.semantics { heading() },
        )
        options.forEach { option ->
            val chosen = selected == option
            ListItem(
                headlineContent = { Text(label(option)) },
                modifier = Modifier.selectable(chosen, role = Role.RadioButton) { onSelection(option) },
                leadingContent = { RadioButton(selected = chosen, onClick = null) },
            )
        }
    }
}
