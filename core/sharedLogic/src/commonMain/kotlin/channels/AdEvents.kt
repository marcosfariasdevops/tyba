package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okio.IOException
import kotlin.time.Duration.Companion.seconds

private val ANSWER_WITHIN = 30.seconds

/** Tells the service behind an ad what the person did with it, wherever that ad is shown. Not thread-safe: call from one dispatcher (the UI's). */
public abstract class AdEvents internal constructor(private val scope: CoroutineScope) {
    private var seen: Ad? = null

    /** The person reported [ad], which goes from the screen; the service shows them [noMore] at all when it says so. */
    protected abstract fun gone(ad: Ad, noMore: Boolean)

    /** All of the text of [ad] is on screen; only the first time counts. */
    public fun onSeen(ad: Ad) {
        if (seen === ad) return
        seen = ad
        tell { ad.seen() }
    }

    public fun onOpened(ad: Ad): Unit = tell { ad.opened() }

    /** See [Ad.report]; null when the service could not be told. */
    public suspend fun report(ad: Ad, option: AdReportOption?): AdReport? = try {
        // why: a service that lost its connection meanwhile may keep the report and answer nothing
        withTimeoutOrNull(ANSWER_WITHIN) { ad.report(option) }.also { if (it == AdReport.Done || it == AdReport.NoMoreAds) gone(ad, noMore = it == AdReport.NoMoreAds) }
    } catch (_: IOException) {
        null
    }

    private fun tell(what: suspend () -> Unit) {
        scope.launch {
            try {
                what()
            } catch (_: IOException) {
                // why: an ad that the service does not hear of is no matter of the person's
            }
        }
    }
}
