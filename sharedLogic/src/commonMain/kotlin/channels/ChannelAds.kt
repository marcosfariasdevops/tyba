package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okio.ByteString
import okio.IOException
import kotlin.time.Duration.Companion.seconds

/** How long an answer is used, as Telegram asks: what is reported of an older one does not count. */
internal const val AD_FRESH_MILLIS: Long = 5 * 60_000L

/**
 * An advertisement that the service behind a source has the app show. What happens to it is told to that service, and only that: each of these
 * throws an [IOException] when it cannot be told.
 */
public interface Ad {
    public val title: String
    public val text: String

    /** What the service has the button say; blank when it leaves that to the app. */
    public val button: String

    /** Where it leads, on the web. */
    public val url: String

    /** [url] is a page of the service itself, which the person need not be asked about. */
    public val ownPage: Boolean

    /** A still of what it shows, or null for one that is only words. */
    public val picture: ByteString?

    /** The service calls it a recommendation and not an ad. */
    public val recommended: Boolean

    /** The service that shows it. */
    public val shownBy: String

    /** What the service says of who pays for it, and of the ad; often empty. */
    public val about: List<String>
    public val canBeReported: Boolean

    /** All of its text was on screen. */
    public suspend fun seen()

    /** The person opened its [url]. */
    public suspend fun opened()

    /** Reports it to the service: without an [option] first, which asks for one when it wants to know why. */
    public suspend fun report(option: AdReportOption?): AdReport
}

/** One of the reasons that the service offers. */
public data class AdReportOption(val id: ByteString, val text: String)

/** What the service says to a report. */
public sealed interface AdReport {
    /** It wants one of [options] first. */
    public data class Ask(val title: String, val options: List<AdReportOption>) : AdReport

    public data object Done : AdReport

    /** The service shows this person no ads any more. */
    public data object NoMoreAds : AdReport

    /** Only who pays the service may do this. */
    public data object NeedsPayment : AdReport

    /** The ad is too old. */
    public data object TooOld : AdReport
}

/** A source whose service has the app show ads. */
public interface AdSource {
    /** Asks for the ad of a creator's page once it is collected, and keeps it valid for as long as it is; null for none. It never throws. */
    public fun inChannel(creatorId: String): Flow<Ad?>
}

// why: the service gives the same ad again, as another answer
private fun Ad.sameAs(other: Ad) = title == other.title && text == other.text && url == other.url

/** The ad at the end of a creator's page. Not thread-safe: call from one dispatcher (the UI's). */
public class ChannelAds internal constructor(private val scope: CoroutineScope, private val source: AdSource?, private val creatorId: String, private val clock: () -> Long) {
    private val asks = MutableStateFlow(0)
    private val reported = MutableStateFlow(emptyList<Ad>())
    private var askedAt = 0L

    /** Whether the source has ads at all. */
    public val any: Boolean get() = source != null
    private var seen: Ad? = null

    /** Asked for each time the page opens; null while there is none, or once the person reported it. */
    // why: a page that is only behind another one for a while keeps its ad, and one that stays there lets the service go
    @OptIn(ExperimentalCoroutinesApi::class)
    public val ad: StateFlow<Ad?> = combine(
        asks.flatMapLatest {
            askedAt = clock()
            source?.inChannel(creatorId) ?: flowOf(null)
        },
        reported,
    ) { ad, gone -> ad?.takeUnless { gone.any(it::sameAs) } }.stateIn(scope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    /** The place of the ad comes on screen: an answer that is too old by then is asked for again. */
    public fun arrive() {
        if (clock() - askedAt >= AD_FRESH_MILLIS) asks.value++
    }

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
        withTimeoutOrNull(ANSWER_WITHIN) { ad.report(option) }.also { if (it == AdReport.Done || it == AdReport.NoMoreAds) reported.value += ad }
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

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
        val ANSWER_WITHIN = 30.seconds
    }
}
