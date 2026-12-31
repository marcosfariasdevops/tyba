package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import kotlin.math.max

/** A tracker tyba pushes to (ADR 0005): its external id [scheme], its [title], the same in every language, and the fewest characters it searches for (0: no limit). */
public enum class TrackerService(public val scheme: String, public val title: String, private val clientId: Regex, public val minQuery: Int = 0) {
    ANILIST("anilist", "AniList", Regex("[0-9]{1,10}")),
    MAL("mal", "MyAnimeList", Regex("[0-9a-fA-F]{32}"), minQuery = 3),
    ;

    /** Whether [text] looks like the id this service gives a client. */
    public fun isClientId(text: String): Boolean = clientId.matches(text)
}

/** What one tracker list entry holds, as tyba sends it. Null fields are left as the tracker has them. */
public data class TrackerEntry(
    val status: TrackStatus,
    val score: Int?,
    val progress: Int,
    val repeats: Int,
    val startedOn: String?,
    val finishedOn: String?,
)

/**
 * One title of the user's lists on a tracker. [ids]: its ids by [TrackerService.scheme], the tracker's own with any other it knows. [page]: its page
 * there. [total]: how many entries it has, null when the tracker does not know.
 */
internal data class TrackerListed(val ids: Map<String, String>, val title: String, val page: String, val total: Int?, val notes: String, val entry: TrackerEntry)

/** A search result to link a work to (docs/library.md: picked by the user). */
public data class TrackerMatch(
    val id: String,
    val title: String,
    val alternative: String?,
    val year: Int?,
    val format: String?,
    val cover: String?,
    val total: Int?,
)

/** The tracker refused the token, or it expired: the user must sign in again. */
public class TrackerAuthException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** A tracker answered with an error that is not about the sign-in; [status] is the HTTP-like status when it gave one. */
public class TrackerApiException(message: String, public val status: Int?, cause: Throwable? = null) : Exception(message, cause)

/**
 * [work] as a tracker entry. [record], the tracker's own record from a Mihon import, is given only on the first push:
 * it fills a missing score or date and progress never drops below it.
 */
public fun trackerEntry(work: TrackedWork, record: TrackerRecord?): TrackerEntry = TrackerEntry(
    status = work.status,
    score = work.score ?: record?.let { recordScore(it.score) },
    progress = if (record == null) work.progress else max(work.progress, record.chaptersRead.toInt()),
    repeats = work.repeats,
    startedOn = work.startedOn ?: record?.startedOn,
    finishedOn = work.finishedOn ?: record?.finishedOn,
)

private fun recordScore(score: Double): Int? = when {
    score <= 0.0 -> null
    score <= 10.0 -> (score * 10).toInt()
    else -> score.toInt()
}?.coerceIn(0, 100)

/** A stable text of this entry to tell whether it changed since the last push (enum names, not hash codes). */
public fun TrackerEntry.fingerprint(): String = listOf(status.name, score, progress, repeats, startedOn, finishedOn).joinToString("|")
