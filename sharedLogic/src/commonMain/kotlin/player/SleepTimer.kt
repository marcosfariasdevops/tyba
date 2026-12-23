package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The durations the player's menu offers, in minutes. */
public val SLEEP_MINUTES: List<Int> = listOf(5, 10, 15, 30, 45, 60)

public sealed interface SleepState {
    public data object Off : SleepState

    /** Counting down; [remainingMillis] is rounded up to the second. */
    public data class Counting(val remainingMillis: Long) : SleepState

    /** Pauses when the current item ends instead of moving on. */
    public data object EndOfItem : SleepState

    /** Volume is going down; playback pauses when it reaches zero. */
    public data object Fading : SleepState
}

/**
 * Pauses playback after a while, fading the volume out first. Time comes from [now] and [delay], so a test
 * drives both with one virtual clock. Every engine call runs in [scope] (the main thread). [pause] is how the player pauses once the time is up:
 * the engine may still hold the item before the one that loads.
 */
public class SleepTimer(
    private val engine: PlayerEngine,
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val fadeMillis: Long = 10_000,
    private val tickMillis: Long = 1_000,
    private val pause: () -> Unit = engine::pause,
) {
    private val _state = MutableStateFlow<SleepState>(SleepState.Off)
    public val state: StateFlow<SleepState> = _state.asStateFlow()
    private var job: Job? = null
    private var deadline = 0L
    private var fadeFrom: Float? = null

    /** Starts a countdown of [minutes], replacing a running timer (the menu's way to restart it). */
    public fun start(minutes: Int): Unit = countdown(minutes * 60_000L)

    /** Adds [minutes] to a running countdown; starts one when there is none. */
    public fun extend(minutes: Int) {
        val s = _state.value
        countdown((if (s is SleepState.Counting) remaining() else 0L) + minutes * 60_000L)
    }

    public fun endOfItem() {
        stop()
        _state.value = SleepState.EndOfItem
    }

    public fun cancel(): Unit = stop().also { _state.value = SleepState.Off }

    /** The controller calls this when an item ends. True: the timer was waiting for it, so playback pauses here and the queue stays put. */
    internal fun itemEnded(): Boolean {
        if (_state.value != SleepState.EndOfItem) return false
        _state.value = SleepState.Off
        engine.pause()
        return true
    }

    private fun remaining(): Long = (deadline - now()).coerceAtLeast(0)

    private fun countdown(millis: Long) {
        stop()
        deadline = now() + millis
        _state.value = SleepState.Counting(roundUp(millis))
        job = scope.launch {
            while (true) {
                val left = remaining()
                if (left <= 0) break
                _state.value = SleepState.Counting(roundUp(left))
                delay(minOf(tickMillis, left))
            }
            fade()
        }
    }

    private suspend fun fade() {
        _state.value = SleepState.Fading
        val s = engine.state.value
        if (s.playing && !s.muted && fadeMillis > 0) {
            val from = s.volume
            fadeFrom = from
            val end = now() + fadeMillis
            while (true) {
                val left = end - now()
                if (left <= 0) break
                engine.setVolume(from * left / fadeMillis)
                delay(minOf(FADE_STEP_MILLIS, left))
            }
        }
        pause()
        restoreVolume()
        _state.value = SleepState.Off
    }

    private fun restoreVolume() {
        fadeFrom?.let { engine.setVolume(it) }
        fadeFrom = null
    }

    private fun stop() {
        job?.cancel()
        job = null
        // why: a cancel in mid-fade must not leave the player quiet
        restoreVolume()
    }

    private fun roundUp(millis: Long): Long = (millis + 999) / 1000 * 1000

    private companion object {
        const val FADE_STEP_MILLIS = 200L
    }
}
