package io.gitlab.marcosfariasdev.tyba.sharedlogic.updates

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** The one background refresh that a platform keeps for the app and runs when it likes (iOS). */
public interface RefreshRequests {
    /** Whether a refresh waits. */
    public suspend fun isWaiting(): Boolean

    /** Asks for a refresh no sooner than [every] from now, in place of one that waits. The system may refuse. */
    public fun ask(every: BackgroundCheck)

    public fun cancel()
}

/**
 * Keeps a refresh asked for while [every] has an interval, and none while it is null. One that waits already keeps its time, or each start of the
 * app would put it off. Each change of [again] looks whether one still waits, since a person may allow later what the system refused before.
 */
public suspend fun RefreshRequests.keepAsked(every: Flow<BackgroundCheck?>, again: Flow<Int>) {
    var asked: BackgroundCheck? = null
    combine(every, again) { interval, _ -> interval }.collect { interval ->
        when {
            interval == null -> cancel()

            // why: a request of an earlier run may have another interval, which the one after it corrects
            (asked == null || asked == interval) && isWaiting() -> Unit

            else -> ask(interval)
        }
        asked = interval
    }
}
