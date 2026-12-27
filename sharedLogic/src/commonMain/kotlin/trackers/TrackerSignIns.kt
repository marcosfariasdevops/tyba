package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The sign-in to [service] that waits for the browser, or that [failed]. */
public data class SignInProgress(val service: TrackerService, val failed: Boolean = false)

/**
 * The one sign-in the app waits for: they share a port, so a new one takes the place of the last. It runs on [scope] and not on a page's, because
 * the person is in the browser meanwhile and a phone may drop the page.
 */
public class TrackerSignIns internal constructor(private val login: TrackerLogin, private val scope: CoroutineScope) {
    private val state = MutableStateFlow<SignInProgress?>(null)
    private var running: Deferred<Boolean>? = null

    /** Null when none waits and the last one did not fail. */
    public val current: StateFlow<SignInProgress?> = state.asStateFlow()

    /** Starts [TrackerLogin.signIn], which opens the page through [open]; the result says whether the account is connected. Call it, and [forget], from the main thread. */
    public fun start(service: TrackerService, clientId: String, open: (String) -> Boolean): Deferred<Boolean> {
        val before = running
        val waiting = SignInProgress(service)
        state.value = waiting
        return scope.async {
            before?.cancelAndJoin()
            // why: user-triggered (a tap); whatever the browser, the receiver or the tracker throws shows as a failed sign-in
            val connected = runCatchingExceptions { login.signIn(service, clientId, open) is TrackerLoginResult.SignedIn }.getOrDefault(false)
            // why: a sign-in that took this one's place already shows, and one to the same service looks the same
            ensureActive()
            state.compareAndSet(waiting, if (connected) null else waiting.copy(failed = true))
            connected
        }.also { running = it }
    }

    /**
     * Gives up a sign-in that waits whenever [lock] locks the app, for a platform that shows its page in a window over the app (iOS): the window
     * would stay usable above the lock screen (ADR 0012). Call it from the main thread; it does not return.
     */
    public suspend fun endWhenLocked(lock: StateFlow<LockState>) {
        lock.collect { if (it == LockState.LOCKED) forget() }
    }

    /** Gives up the sign-in that waits, or forgets that the last one failed. */
    public fun forget() {
        running?.cancel()
        state.value = null
    }
}
