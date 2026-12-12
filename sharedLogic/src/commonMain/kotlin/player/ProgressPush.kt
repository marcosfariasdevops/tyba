package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

// why: a source server is not asked on every local save (every few seconds while playing), only at this pace and at each pause, stop or chapter end
internal const val PUSH_EVERY_MILLIS: Long = 60_000L

/** When the player tells an audiobook's source where the listening stands (docs/library.md): at most every [everyMillis] while playing, and always when [due] is forced. */
internal class ProgressPush(private val everyMillis: Long = PUSH_EVERY_MILLIS) {
    private var last: Long? = null

    /** Whether to push now, at [now]; [force] (a pause, a stop, a chapter's end) always pushes. A push restarts the wait. */
    fun due(now: Long, force: Boolean): Boolean {
        val l = last
        if (!force && l != null && now - l < everyMillis) return false
        last = now
        return true
    }
}
