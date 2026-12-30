package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.SpokenText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceInput
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceStep
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTyping
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What writes down speech in the text fields (docs/voice-typing.md); null while it is off or this device cannot, and then no field has a microphone. */
val LocalVoiceTyping = staticCompositionLocalOf<VoiceTyping?> { null }

/** A text field as voice typing sees it: [read] gives its text and its cursor, [write] changes both. */
@Stable
class SpokenField internal constructor(private val scope: CoroutineScope, private val read: () -> Pair<String, Int>, private val write: (String, Int) -> Unit) : VoiceInput {
    private var spoken: SpokenText? = null

    /** Whether what voice typing says of this field stands over the page ([FloatingVoicePanel]), as for a search bar, and not under the field. */
    var floats: Boolean by mutableStateOf(false)
        internal set

    override fun begin() {
        val (text, cursor) = read()
        spoken = SpokenText(text, cursor)
    }

    override fun say(text: String) {
        val now = spoken ?: return
        now.say(text)
        write(now.text, now.cursor)
    }

    internal fun press(voice: VoiceTyping, appLanguage: String) {
        scope.launch { voice.press(this@SpokenField, appLanguage) }
    }

    /** The field now holds [text], which voice typing may not have written: goes on around what the person typed, and stops when they changed what was said. */
    internal fun changed(text: String, voice: VoiceTyping?) {
        val now = spoken ?: return
        if (text == now.text || now.follow(text)) return
        spoken = null
        voice?.takeOver(this)
    }
}

/** The [SpokenField] of a field, whose microphone closes when the field leaves the screen or the app the foreground. */
@Composable
private fun rememberSpokenField(key: Any, read: () -> Pair<String, Int>, write: (String, Int) -> Unit): SpokenField {
    val scope = rememberCoroutineScope()
    val voice = LocalVoiceTyping.current
    val field = remember(key) { SpokenField(scope, read, write) }
    // why: also when voice typing is turned off while the field listens
    DisposableEffect(field, voice) { onDispose { voice?.leave(field) } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (voice != null && voice.session.value?.input === field) voice.stop() }
    return field
}

/** How voice typing stands for [field]; null while it has nothing to say of it. */
@Composable
internal fun rememberVoiceStep(voice: VoiceTyping, field: SpokenField): VoiceStep? {
    val session by voice.session.collectAsStateWithLifecycle()
    return session?.takeIf { it.input === field }?.step
}

/** The text and the cursor of a field whose text the screen holds as a string, and what is spoken into it. */
@Stable
class FieldText internal constructor(text: String) {
    // why: the cursor of a field nobody touched is at its end, where someone who only speaks goes on
    private var held by mutableStateOf(TextFieldValue(text, TextRange(text.length)))

    /** The texts given to the screen that it did not give back yet. */
    private val sent = ArrayDeque<String>()
    private var known = text
    internal var onText: (String) -> Unit = {}
    internal var onChanged: (String) -> Unit = {}

    /** What the field shows, given the [text] the screen holds. */
    fun shown(text: String): TextFieldValue = if (held.text == text) held else held.copy(text = text, composition = null)

    internal fun cursor(): Pair<String, Int> = held.text to held.selection.max

    /** The person typed, or moved the cursor. */
    fun typed(value: TextFieldValue) {
        val news = value.text != held.text
        held = value
        if (!news) return
        onChanged(value.text)
        give(value.text)
    }

    internal fun spoken(text: String, cursor: Int) {
        held = TextFieldValue(text, TextRange(cursor))
        give(text)
    }

    private fun give(text: String) {
        sent += text
        onText(text)
    }

    /** The screen now holds [text]: its answer to what it was given, or a change of its own. */
    internal fun settle(text: String) {
        val answer = text in sent
        // why: a screen may answer only the last of several texts
        if (answer) repeat(sent.indexOf(text) + 1) { sent.removeFirst() }
        // why: a text the screen refused is never answered
        if (held.text == text) sent.clear()
        // why: the text of before is no news, since an answer may take a while
        if (text == known) return
        known = text
        if (answer) return
        if (held.text != text) held = TextFieldValue(text, TextRange(held.selection.max.coerceAtMost(text.length)))
        onChanged(text)
    }
}

/** A field that a string can be typed or spoken into: its [text] and its [voice]. */
@Stable
class TextAndVoice internal constructor(val text: FieldText, val voice: SpokenField)

@Composable
fun rememberTextAndVoice(value: String, onValueChange: (String) -> Unit): TextAndVoice {
    val text = remember { FieldText(value) }
    val field = rememberSpokenField(text, text::cursor, text::spoken)
    val voice by rememberUpdatedState(LocalVoiceTyping.current)
    SideEffect {
        text.onText = onValueChange
        text.onChanged = { field.changed(it, voice) }
        text.settle(value)
    }
    return remember(text, field) { TextAndVoice(text, field) }
}

/** The [SpokenField] of a field whose text Material keeps in [state]; it [floats] while the field is a bar of the page, not of an open search view. */
@Composable
fun rememberSpokenField(state: TextFieldState, floats: Boolean = false): SpokenField {
    val field = rememberSpokenField(
        state,
        read = { state.text.toString() to state.selection.max },
        write = { text, cursor ->
            state.edit {
                replace(0, length, text)
                selection = TextRange(cursor)
            }
        },
    )
    val voice by rememberUpdatedState(LocalVoiceTyping.current)
    SideEffect { field.floats = floats }
    LaunchedEffect(field) { snapshotFlow { state.text.toString() }.collect { field.changed(it, voice) } }
    return field
}

/**
 * The field's text as Material keeps it: what the user types goes to [onTyped], and [query] is written into it only where the app changed it
 * on its own, or made something else of the typed text. Its own echo is never written back, which would undo a key typed since.
 */
@Composable
fun rememberQueryState(query: () -> String, onTyped: (String) -> Unit): TextFieldState {
    val state = remember { TextFieldState(query()) }
    val read by rememberUpdatedState(query)
    val typed by rememberUpdatedState(onTyped)
    LaunchedEffect(state) {
        // why: the query both sides last agreed on; only a value other than it is news
        var known = state.text.toString()
        launch {
            snapshotFlow { read() }.collect {
                if (it != known) {
                    known = it
                    state.setTextAndPlaceCursorAtEnd(it)
                }
            }
        }
        snapshotFlow { state.text.toString() }.collect { text ->
            if (text == known) return@collect
            typed(text)
            known = read()
            if (known != text && state.text.toString() == text) state.setTextAndPlaceCursorAtEnd(known)
        }
    }
    return state
}
