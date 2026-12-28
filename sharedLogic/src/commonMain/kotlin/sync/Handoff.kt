package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.Opening
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.seeksByTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.dropWhile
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

private const val PUBLISH_STEP_MILLIS = 5_000L
private const val STORE_EVERY_MILLIS = 15_000L
private const val CATCH_UP_MILLIS = 3_000L

/**
 * Handoff (ADR 0007): tells the other devices what this one plays, takes up a peer's item paused when nothing plays here,
 * catches up to the peer's position when play is pressed, and pauses when another device starts playing.
 * Engine calls happen in the caller's coroutine, so run it on the player's thread.
 * [candidates]: the peer playbacks to take up from, one pass per value; the peers' live and stored playbacks by default ([handoffCandidates]).
 * [pauseRequests]: the count of peers that started playing; the sync service's by default.
 */
public class Handoff(
    private val sync: SyncService,
    private val watchTogether: WatchTogether,
    private val prefs: PrefStore,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    private val controller: PlayerController,
    private val candidates: Flow<List<RemotePlayback>> = handoffCandidates(sync.remote, prefs.pref(HandoffPref), sync.selection.handoff),
    private val pauseRequests: StateFlow<Long> = sync.pauseRequests,
) {
    /** The item taken up from a peer and not played here yet. */
    private var prepared: Prepared? = null

    /** The key of the last taken-up item the user closed or replaced before playing it: it is not taken up again until a peer plays something else. */
    private var dismissed: String? = null
    private var published: RemotePlayback? = null
    private var storedAt = 0L

    /** [before]: the key of what was on the player when it was asked for this item, and [shown]: the player has shown it since. */
    private data class Prepared(val key: String, val from: RemotePlayback, val handedOver: Boolean, val before: String?, val shown: Boolean = false)

    public suspend fun run(onEvent: suspend (HandoffEvent) -> Unit): Unit = coroutineScope {
        // why: read before any child starts, so a request that arrives before the collector below subscribes (the first child
        // can hold the thread on a Room call) is still seen; drop(1) took it for the baseline and the pause never happened
        // (#793)
        val seen = pauseRequests.value
        launch { combine(controller.nowPlaying, controller.engine.state) { np, s -> np?.takeUnless { it.passes(s.durationMillis) } to s }.collect { (np, s) -> onLocal(np, s.positionMillis, s.playing, s.started) } }
        launch {
            pauseRequests.dropWhile { it <= seen }.collect {
                if (watchTogether.session.value != null) return@collect
                if (!controller.playRequested) return@collect
                // why: through the controller, so an item that still loads is ready paused
                controller.setPlaying(false)
                val who = sync.remote.value.values.filter { it.playing }.maxByOrNull { it.atMillis }?.deviceName ?: return@collect
                onEvent(HandoffEvent.PlayingElsewhere(who))
            }
        }
        launch { candidates.collect { c -> takeUp(c)?.let { onEvent(HandoffEvent.Prepared(it)) } } }
    }

    private suspend fun onLocal(np: NowPlaying?, position: Long, playing: Boolean, started: Boolean) {
        val p = prepared
        if (p != null && np?.item?.key() == p.key) prepared = p.copy(shown = true)
        if (p != null && left(p, np, playing)) {
            // why: the peer's next Now must not bring back what the user closed
            dismissed = p.key
            prepared = null
        }
        if (p != null && np?.item?.key() == p.key && playing) {
            prepared = null
            val there = expected(p.from)
            if (watchTogether.session.value == null && np.item.type.seeksByTime && abs(there - position) > CATCH_UP_MILLIS) {
                controller.seekTo(there)
            }
        }
        if (prepared != null) return
        if (np == null || np.loading || np.error != null) return publish(null)
        if (!started) return
        val item = np.item.toWire()
        val last = published
        val changed = last == null || last.item != item || last.playing != playing || abs(last.positionMillis - position) >= PUBLISH_STEP_MILLIS
        if (!changed) return
        val now = clock()
        val next = RemotePlayback(sync.deviceId(), sync.name(), item, position, playing, now)
        publish(next)
        if (sync.selection.handoff.first() && (last?.playing != playing || now - storedAt >= STORE_EVERY_MILLIS)) {
            storedAt = now
            prefs.set(HandoffPref, next)
        }
    }

    /** Whether the user closed or replaced [p], when [np] is on the player. */
    private fun left(p: Prepared, np: NowPlaying?, playing: Boolean): Boolean {
        val key = np?.item?.key()
        return when {
            key == p.key -> false

            // why: a comic goes to the reader and never becomes nowPlaying, so an empty player does not mean the user left it
            p.handedOver -> np != null

            // why: the player takes a moment to show what it was asked for, and until then it tells what was there before (#2104)
            else -> p.shown || playing || key != p.before
        }
    }

    private fun publish(p: RemotePlayback?) {
        published = p
        sync.publish(p)
    }

    /** Loads the newest recent peer playback when nothing plays here; returns the peer's name when it did. */
    private suspend fun takeUp(candidates: List<RemotePlayback>): String? {
        if (watchTogether.session.value != null) return null
        val me = sync.deviceId()
        val now = clock()
        // why: a stored playback is dated on its writer's clock, which may be ahead of this one; a date ahead counts as now
        val newest = candidates.filter { it.deviceId != me && now - it.atMillis <= HANDOFF_WINDOW_MILLIS }.maxByOrNull { minOf(it.atMillis, now) } ?: return null
        val np = controller.nowPlaying.value
        val p = prepared
        val idle = np == null || (p != null && np.item.key() == p.key && !controller.engine.state.value.playing)
        if (!idle) return null
        val key = newest.item.toPlayItem().key()
        if (p?.key == key) {
            prepared = p.copy(from = newest)
            return null
        }
        if (key == dismissed) return null
        dismissed = null
        prepared = Prepared(key, newest, Opening.of(newest.item.toPlayItem()) != Opening.Play, before = np?.item?.key())
        // why: a comic has no time to seek to; the reader resumes its page from history
        val start = if (newest.item.type.seeksByTime) expected(newest) else null
        controller.prepare(newest.item.toPlayItem(), start)
        return newest.deviceName
    }

    /** Where the peer is now: its position, carried forward by the time since it was read while it plays. */
    private fun expected(p: RemotePlayback): Long {
        val at = p.positionMillis + if (p.playing) (clock() - p.atMillis).coerceAtLeast(0) else 0
        return p.item.durationSeconds?.let { at.coerceAtMost(it * 1000) } ?: at
    }
}

/**
 * What the take-up looks at (ADR 0007): the peers' live playbacks and the stored last one, while [on]. The stored one was read on
 * another clock and may be hours old, so it never counts as still playing, and a live playback of the same device replaces it.
 */
internal fun handoffCandidates(live: Flow<Map<String, RemotePlayback>>, stored: Flow<RemotePlayback?>, on: Flow<Boolean>): Flow<List<RemotePlayback>> = combine(live, stored, on) { l, s, handoff ->
    // why: a torrent is fetched only where the person picks it (ADR 0028), and taking one up would fetch and share it
    if (!handoff) emptyList() else (l.values + listOfNotNull(s?.takeIf { p -> l.values.none { it.deviceId == p.deviceId } }?.copy(playing = false))).filterNot { it.item.source == TORRENT_SOURCE }
}

private fun io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem.key() = "$source/$itemId"
