package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile

// why: iOS lets an app that leaves the screen run about 30 s more when it asks; what is left after the grace is for the goodbyes
private const val GRACE_MILLIS = 20_000L

/** How long the device sync that [SyncHost.deviceSyncAllowed] stops may take to begin closing. */
private const val CLOSING_MILLIS = 3_000L

/** How long what goes through another device waits for its own to connect after a return to the screen, before it tries and says that it did not. */
private const val RELAY_WAIT_MILLIS = 15_000L

/** Work that goes through another device, which has no way out while device sync is closed. */
public interface RelayedWork {
    /** Stops it, as if it had not started, until [goOnRelayed]. */
    public suspend fun holdRelayed()

    /** Device sync is back: lets go on what has a device to go through now, and keeps the rest waiting. Called again whenever a device offers to relay, or no longer does. */
    public suspend fun goOnWhereRelayed()
    public suspend fun goOnRelayed()
}

/**
 * Device sync and watch together on a platform that suspends the app soon after it leaves the screen (iOS, docs/sync.md): they are
 * closed with a goodbye before that, since a suspended app answers nobody and loses its listening sockets.
 */
public class OffScreenSync(
    private val host: SyncHost,
    private val sync: SyncService,
    private val watch: WatchTogether,
    private val relayed: RelayedWork,
    private val graceMillis: Long = GRACE_MILLIS,
    private val relayWaitMillis: Long = RELAY_WAIT_MILLIS,
) {
    // why: what [during] closes must not end after what a return to the screen starts
    private val changing = Mutex()

    @Volatile private var on = true

    /** True while [during] works, which closes both itself. */
    private var working = false

    /**
     * Closes both once the app has not been [needed] (on screen, or playing) for the grace, and lets device sync run again when it is.
     * What is [relayed] stops before that and goes on after it; the caller starts it held.
     * [stayAwake] asks the platform not to suspend the app until the function it returns is called.
     */
    public suspend fun run(needed: Flow<Boolean>, stayAwake: () -> () -> Unit) {
        var restart = false
        needed.distinctUntilChanged().collectLatest { isNeeded ->
            on = isNeeded
            if (isNeeded) {
                // why: waits for a closing that is under way
                changing.withLock {}
                host.deviceSyncAllowed.value = true
                // why: every member is due now, whatever failed before the app slept
                sync.networkChanged()
                // why: with no network the listener may not open, and a failure that got out would end this for as long as the app runs
                if (restart) runCatchingContained { sync.start() }.onFailure { CrashReports.error("sync", it) }
                restart = false
                // why: a source may go through one device alone, so the first that relays does not end the wait
                withTimeoutOrNull(relayWaitMillis) { sync.offers.collect { relayed.goOnWhereRelayed() } }
                relayed.goOnRelayed()
                return@collectLatest
            }
            val sleep = stayAwake()
            try {
                delay(graceMillis)
                // why: an app that comes back while this runs starts again from the end of it, not from half of it
                withContext(NonCancellable) {
                    holdRelayed()
                    restart = changing.withLock { !working && closeAll() } || restart
                }
            } finally {
                sleep()
            }
        }
    }

    /** Runs [work], for which the platform woke the app off the screen, with device sync up, and closes it again unless the app is needed by then. */
    public suspend fun <T> during(work: suspend () -> T): T {
        // why: waits for a closing that is under way
        changing.withLock { working = true }
        try {
            // why: a sync that cannot start only means that the work does without it
            if (!on) runCatchingContained { sync.start() }
            return work()
        } finally {
            withContext(NonCancellable) {
                changing.withLock {
                    working = false
                    if (!on) {
                        holdRelayed()
                        host.deviceSyncAllowed.value = false
                        watch.end()
                        // why: the switch may have been off all along, so nothing but this would close it
                        sync.stop()
                    }
                }
            }
        }
    }

    // why: a failure that got out would leave sync open, and end [run] for as long as the app runs
    private suspend fun holdRelayed() {
        runCatchingContained { relayed.holdRelayed() }.onFailure { CrashReports.error("sync", it) }
    }

    /** True when a server ran that [SyncHost.deviceSyncAllowed] does not govern: with sync off, an open pairing dialog holds one. */
    private suspend fun closeAll(): Boolean {
        host.deviceSyncAllowed.value = false
        watch.end()
        withTimeoutOrNull(CLOSING_MILLIS) { sync.boundPort.first { it == null } }
        val pairing = sync.isRunning
        // why: also waits for a stop that is under way
        sync.stop()
        return pairing
    }
}
