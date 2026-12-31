package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** What a test of this device said of the time it takes for the subtitles of an [episode], null before one; and whether one [runs] or the last one [failed]. */
public data class DeviceSpeedState(public val episode: Duration? = null, public val runs: Boolean = false, public val failed: Boolean = false)

/** How long this device takes to translate subtitles, which the person can have tested before they choose it for them. */
public interface DeviceSpeed {
    public val state: Flow<DeviceSpeedState>

    /** Translates a few lines and works out from them how long an episode takes; it goes on when the screen that asked is left. */
    public fun test()
}

/** The milliseconds of the last test, kept on this device; empty before one. */
internal val DeviceSpeedPref: Pref<String> = stringPref("device.translation.subtitles.tested", PrefScope.DEVICE)

/** Takes the time of [translation] with the models the person has, and lines of its own; nothing of them is kept. */
internal class MeasuredDeviceSpeed(private val prefs: PrefStore, private val translation: DeviceTranslation, private val scope: CoroutineScope, private val time: TimeSource = TimeSource.Monotonic) : DeviceSpeed {
    private val now = MutableStateFlow(DeviceSpeedState())

    override val state: Flow<DeviceSpeedState> = combine(now, prefs.pref(DeviceSpeedPref)) { state, saved -> state.copy(episode = saved.toLongOrNull()?.milliseconds) }

    override fun test() {
        val before = now.value
        if (before.runs || !now.compareAndSet(before, DeviceSpeedState(runs = true))) return
        scope.launch {
            val episode = measure()
            if (episode != null) prefs.set(DeviceSpeedPref, episode.inWholeMilliseconds.toString())
            now.update { DeviceSpeedState(failed = episode == null) }
        }
    }

    /** The time an episode takes: the first line once, which waits for the models to load, and the pace of the others for all the rest; null where a line failed. */
    private suspend fun measure(): Duration? {
        val target = prefs.prefRows.filterNotNull().first().translationTarget()
        val source = translation.holdingsNow()?.let { translation.readyFor(target, it) } ?: return null
        val times = LINES.map { line ->
            val start = time.markNow()
            if (translation.translate(line, source, target) !is DeviceAnswer.Given) return null
            start.elapsedNow()
        }
        val pace = times.drop(1).fold(Duration.ZERO, Duration::plus) / (times.size - 1)
        return times.first() + pace * (EPISODE_LINES - 1)
    }
}

/** The lines of an episode of some twenty minutes. */
private const val EPISODE_LINES = 360

// why: written for the test, as long and as plain as the lines of a series are; read by the models of another language they take as long
private val LINES = listOf(
    "Good morning.", "Did you sleep well?", "Not really, the wind kept me awake.", "Then have some coffee before we leave.",
    "Where are we going?", "To the lighthouse, before the tide comes in.", "I thought nobody was allowed up there.", "Nobody is, but I still have the key.",
    "Your grandfather gave it to you?", "He left it in a box with my name on it.", "And you never told me?", "You never asked.",
    "Wait, did you hear that?", "It came from under the pier.", "Stay behind me and keep the light down.", "There is somebody in the boat.",
    "Hello? Are you all right?", "She is cold, but she is breathing.", "Help me carry her to the house.", "Careful, the steps are wet.",
    "Who do you think she is?", "I have never seen her in the village.", "Look at this, she was holding a map.", "Those are our islands.",
    "But this one does not exist.", "It did, a hundred years ago.", "You are not making any sense.", "Sit down, this will take a while.",
    "My grandfather used to tell a story about it.", "Every night he wrote something in his book.", "The last page was missing when we found it.", "Now I think I know where it went.",
)
