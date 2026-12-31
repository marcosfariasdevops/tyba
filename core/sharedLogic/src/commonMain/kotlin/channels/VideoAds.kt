package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.ZERO
import kotlin.time.Duration.Companion.milliseconds

/** An [ad] over a video: the person can close it [closesAfter] that long on screen, and it goes by itself after [goesAfter]. */
public data class VideoAd(val ad: Ad, val closesAfter: Duration, val goesAfter: Duration)

/** The [ads] of one video, in their order: the first comes [startDelay] into it, and each further one [betweenDelay] after the last one went. */
public data class VideoAdBreaks(val ads: List<VideoAd>, val startDelay: Duration, val betweenDelay: Duration)

/** The [ad] on screen now, which can be closed in [closesIn] seconds, or at once with 0. */
public data class ShownAd(val ad: Ad, val closesIn: Int)

/**
 * The ads over the video of [playing], in the times that its service sets. Every one of those counts only while the video is watched ([watched]), so a
 * pause stops them all. Not thread-safe: call from one dispatcher (the UI's).
 */
public class VideoAds internal constructor(scope: CoroutineScope, private val sources: (source: String) -> AdSource?, playing: Flow<PlayItem?>, private val clock: () -> Long) : AdEvents(scope) {
    private val watching = MutableStateFlow(false)
    private val showing = MutableStateFlow<ShownAd?>(null)
    private var noMore = false

    /** The ad to show over the video; it stays through a pause, for as long as its service knows of it. */
    public val shown: StateFlow<ShownAd?> = showing.asStateFlow()

    init {
        scope.launch {
            playing.map { it?.let { item -> item.source to item.itemId } }.distinctUntilChanged().collectLatest { video -> video?.let { (source, item) -> over(source, item) } }
        }
    }

    /** Whether the video plays in fullscreen now, the only place where it has ads. */
    public fun watched(now: Boolean) {
        watching.value = now
    }

    /** The person closes the ad on screen, once that is allowed. */
    public fun close() {
        if (showing.value?.closesIn == 0) showing.value = null
    }

    override fun gone(ad: Ad, noMore: Boolean) {
        if (showing.value?.ad === ad) showing.value = null
        this.noMore = this.noMore || noMore
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun over(source: String, item: String) {
        val ads = sources(source) ?: return
        val run = Run()
        do {
            // why: most videos never reach fullscreen, and their service need not hear of those
            watching.first { it }
            if (noMore) return
            // why: the answer stays in collection until its ads are over, as its service knows them only for so long
            // why: a cancelled mapLatest can end without a value before the coroutine around it does, and first() would throw then
            val more = ads.inVideo(item).mapLatest { it != null && run.show(it) }.firstOrNull()
        } while (more == true)
    }

    /** What one video had so far. */
    private inner class Run {
        private val had = mutableListOf<Ad>()
        private var waited = false

        /** Shows [breaks] until they are over, or until the answer is too old for another one or the person left the video: true then, to ask again. */
        suspend fun show(breaks: VideoAdBreaks): Boolean {
            val since = clock()
            while (!noMore) {
                val next = breaks.ads.firstOrNull { new -> had.none(new.ad::sameAs) } ?: break
                if (!waited) {
                    if (!whileWatched(if (had.isEmpty()) breaks.startDelay else breaks.betweenDelay) { true }) return true
                    waited = true
                }
                if (clock() - since >= AD_FRESH_MILLIS) return true
                waited = false
                had += next.ad
                if (!show(next)) return true
            }
            return false
        }

        private suspend fun show(next: VideoAd): Boolean {
            showing.value = ShownAd(next.ad, seconds(next.closesAfter))
            return try {
                whileWatched(maxOf(next.closesAfter, next.goesAfter)) { past ->
                    val there = showing.value?.ad === next.ad
                    if (there) showing.value = ShownAd(next.ad, seconds(next.closesAfter - past))
                    there
                }
            } finally {
                if (showing.value?.ad === next.ad) showing.value = null
            }
        }
    }

    /**
     * Lets [time] of watching go by, and says how much did after each bit of it to [goesOn], which can end it. False once nobody watched for as long as an
     * answer is good: its service is then let go.
     */
    private suspend fun whileWatched(time: Duration, goesOn: (past: Duration) -> Boolean): Boolean {
        var past = ZERO
        while (past < time) {
            if (!watching.value) withTimeoutOrNull(AD_FRESH_MILLIS) { watching.first { it } } ?: return false
            delay(BIT)
            // why: a pause within the bit gives it back
            if (watching.value) past += BIT
            if (!goesOn(past)) return true
        }
        return true
    }

    // why: the last second counts as one until it is over
    private fun seconds(left: Duration): Int = if (left <= ZERO) 0 else ((left.inWholeMilliseconds + MILLIS - 1) / MILLIS).toInt()

    private companion object {
        val BIT = 250.milliseconds
        const val MILLIS = 1_000L
    }
}
