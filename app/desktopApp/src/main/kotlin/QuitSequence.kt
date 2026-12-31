package io.gitlab.marcosfariasdev.tyba.desktop

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Quitting the app while a session of type [S] (a watch-together session) may run, with no Compose or window: [quit] lets [ask] take
 * the session that needs the user's confirmation first (a host's, whose guests the quit drops) and returns; otherwise it ends the
 * session and exits through [finish]. [active] is read at each step, since the session can end or be replaced meanwhile.
 */
class QuitSequence<S : Any>(
    private val active: () -> S?,
    private val ask: (S) -> Boolean,
    private val end: suspend (S) -> Unit,
    private val exit: () -> Unit,
) {
    private val quitting = AtomicBoolean(false)

    /** Asks first when [ask] takes the active session; otherwise quits at once. */
    suspend fun quit() {
        val session = active()
        if (session != null && ask(session)) return
        finish(session)
    }

    /**
     * Ends [expected] (the session the quit was asked for, or null for none) and exits. Does nothing while another quit runs or when
     * [expected] is no longer the active session; stays open when a new session replaced it during the goodbye.
     */
    suspend fun finish(expected: S?) {
        if (active() !== expected || !quitting.compareAndSet(false, true)) return
        if (expected != null) end(expected)
        // why: the session may have been replaced while sending its goodbye
        val remaining = active()
        if (remaining == null || remaining === expected) exit() else quitting.set(false)
    }
}
