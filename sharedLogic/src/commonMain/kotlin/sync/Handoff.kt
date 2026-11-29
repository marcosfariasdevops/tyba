package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Opening
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.seeksByTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The last playback of any device, synced, so a device that opens later still finds what another one played
 * even when that one is closed by then. Written only while sync is on.
 */
public val HandoffPref: Pref<RemotePlayback?> = Pref(
    "handoff.last",
    PrefScope.SYNCED,
    null,
    { it?.let { p -> wireJson.encodeToString(RemotePlayback.serializer(), p) }.orEmpty() },
    { runCatching { wireJson.decodeFromString(RemotePlayback.serializer(), it) }.getOrNull() },
)

public sealed interface HandoffEvent {
    /** This device took up what [deviceName] played, paused. */
    public data class Prepared(val deviceName: String) : HandoffEvent

    /** Another device started playing, so this one paused. */
    public data class PlayingElsewhere(val deviceName: String) : HandoffEvent
}

public const val HANDOFF_WINDOW_MILLIS: Long = 6 * 60 * 60 * 1000L

// why: atMillis is the sender's clock, so a peer slightly ahead of this device must not look like it played in the future
private const val CLOCK_SKEW_MILLIS = 5 * 60 * 1000L
private const val PUBLISH_STEP_MILLIS = 5_000L
private const val STORE_EVERY_MILLIS = 15_000L
private const val CATCH_UP_MILLIS = 3_000L

/**
 * Handoff (ADR 0028): tells the other devices what this one plays, takes up a peer's item paused when nothing plays here,
 * catches up to the peer's position when play is pressed, and pauses when another device starts playing.
 * Engine calls happen in the caller's coroutine, so run it on the player's thread.
 */
public class Handoff(private val library: Library, private val controller: PlayerController) {
    private val sync get() = library.deviceSync

    /** The item taken up from a peer and not played here yet. */
    private var prepared: Prepared? = null
    private var published: RemotePlayback? = null
    private var storedAt = 0L

    /**
     * The peer playbacks the last take-up pass looked at, set once that pass is done.
     * why: a test cannot tell "nothing happened" from "not looked at yet" without it; nothing in production reads it.
     */
    internal val evaluated = MutableStateFlow<List<RemotePlayback>?>(null)

    private data class Prepared(val key: String, val from: RemotePlayback, val handedOver: Boolean)

    public suspend fun run(onEvent: suspend (HandoffEvent) -> Unit): Unit = coroutineScope {
        launch { combine(controller.nowPlaying, controller.engine.state) { np, s -> np to s }.collect { (np, s) -> onLocal(np, s.positionMillis, s.playing, s.started) } }
        launch {
            sync.pauseRequests.drop(1).collect {
                if (!controller.engine.state.value.playing) return@collect
                controller.engine.pause()
                val who = sync.remote.value.values.filter { it.playing }.maxByOrNull { it.atMillis }?.deviceName ?: return@collect
                onEvent(HandoffEvent.PlayingElsewhere(who))
            }
        }
        launch {
            // why: a stored playback was read on another clock and may be hours old, so it never counts as still playing
            combine(sync.remote, library.pref(HandoffPref), sync.selection.handoff) { live, stored, handoff ->
                if (handoff) live.values + listOfNotNull(stored?.copy(playing = false)) else emptyList()
            }.collect { candidates ->
                takeUp(candidates)?.let { onEvent(HandoffEvent.Prepared(it)) }
                evaluated.value = candidates
            }
        }
    }

    private suspend fun onLocal(np: NowPlaying?, position: Long, playing: Boolean, started: Boolean) {
        val p = prepared
        // why: a comic goes to the reader and never becomes nowPlaying, so an empty player does not mean the user left it
        if (p != null && np?.item?.key() != p.key && !(p.handedOver && np == null)) prepared = null
        if (p != null && np?.item?.key() == p.key && playing) {
            prepared = null
            val there = expected(p.from)
            if (np.item.type.seeksByTime && abs(there - position) > CATCH_UP_MILLIS) controller.seekTo(there)
        }
        if (prepared != null) return
        if (np == null || np.loading || np.error != null) return publish(null)
        if (!started) return
        val item = np.item.toWire()
        val last = published
        val changed = last == null || last.item != item || last.playing != playing || abs(last.positionMillis - position) >= PUBLISH_STEP_MILLIS
        if (!changed) return
        val now = library.clock()
        val next = RemotePlayback(sync.identity().id, sync.name(), item, position, playing, now)
        publish(next)
        if (sync.selection.handoff.first() && (last?.playing != playing || now - storedAt >= STORE_EVERY_MILLIS)) {
            storedAt = now
            library.set(HandoffPref, next)
        }
    }

    private fun publish(p: RemotePlayback?) {
        published = p
        sync.publish(p)
    }

    /** Loads the newest recent peer playback when nothing plays here; returns the peer's name when it did. */
    private suspend fun takeUp(candidates: List<RemotePlayback>): String? {
        val me = sync.identity().id
        val now = library.clock()
        val newest = candidates.filter { it.deviceId != me && now - it.atMillis in -CLOCK_SKEW_MILLIS..HANDOFF_WINDOW_MILLIS }.maxByOrNull { it.atMillis } ?: return null
        val np = controller.nowPlaying.value
        val p = prepared
        val idle = np == null || (p != null && np.item.key() == p.key && !controller.engine.state.value.playing)
        if (!idle) return null
        val key = newest.item.toPlayItem().key()
        if (p?.key == key) {
            prepared = p.copy(from = newest)
            return null
        }
        prepared = Prepared(key, newest, Opening.of(newest.item.toPlayItem()) != Opening.Play)
        // why: a comic has no time to seek to; the reader resumes its page from history
        val start = if (newest.item.type.seeksByTime) expected(newest) else null
        controller.prepare(newest.item.toPlayItem(), start)
        return newest.deviceName
    }

    /** Where the peer is now: its position, carried forward by the time since it was read while it plays. */
    private fun expected(p: RemotePlayback): Long {
        val at = p.positionMillis + if (p.playing) (library.clock() - p.atMillis).coerceAtLeast(0) else 0
        return p.item.durationSeconds?.let { at.coerceAtMost(it * 1000) } ?: at
    }
}

private fun io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem.key() = "$source/$itemId"
