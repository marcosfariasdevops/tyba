package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.FoldedTitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.linkPairKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.isFilm

/** One source of a [Work], with what is known of it here. */
public data class WorkMember(val key: WorkKey, val name: String, val url: String, val poster: String?)

/**
 * A work the app has something of: its [sources], the preferred one first, and its row in the lists ([saved]), null when it is only followed or
 * in a media link. [type] is null while no entry of it told it. What is saved of it is under [home].
 */
public data class Work(val home: WorkKey, val sources: List<WorkMember>, val type: ContentType?, val saved: TrackedWork?) {
    val title: String get() = saved?.title ?: main.name

    /** The home's own details. */
    private val main: WorkMember get() = sources.firstOrNull { it.key == home } ?: sources.first()

    /** This work to join or to add a source to; null while its type is not known. */
    val info: WorkSourceInfo? get() = type?.let { WorkSourceInfo(main.key, main.name, main.url, main.poster, it) }
}

/** Why two works look like one, the strongest first. */
public enum class WorkEvidence {
    /** They are in one media link. */
    MEDIA_LINK,

    /** They have one id on a tracker or in another catalogue. */
    CATALOGUE_ID,

    /** Their titles are similar. */
    TITLE,
}

/** Two works of one type that look like the same work (ADR 0030), with why. Joining keeps the row of [into]: the one saved first. */
public data class WorkSuggestion(val into: Work, val other: Work, val evidence: Set<WorkEvidence>)

/** What decides which works look alike. */
internal class WorkPool(
    private val works: List<Work>,
    private val links: MediaLinks,
    ids: List<ExternalId>,
    /** The [linkPairKey]s of the pairs the user keeps apart. */
    private val separate: Set<String>,
) {
    private val idsByKey = ids.groupBy({ it.localKey }) { it.scheme to it.id }

    // why: a page that asks for its one work compares nothing
    private val traits by lazy(LazyThreadSafetyMode.NONE) { works.map(::Traits) }

    private inner class Traits(val work: Work) {
        val titles = (listOf(work.title) + work.sources.map { it.name }).distinct().map(::FoldedTitle)
        val links = work.sources.flatMap { this@WorkPool.links.of(it.key.member) }.mapTo(HashSet()) { it.id }
        val ids = work.sources.flatMap { idsByKey[LocalKeys.tracked(it.key.source, it.key.seriesId)].orEmpty() + idsByKey[LocalKeys.member(it.key.member)].orEmpty() }.toSet()

        fun evidence(other: Traits): Set<WorkEvidence> = buildSet {
            if (links.any { it in other.links }) add(WorkEvidence.MEDIA_LINK)
            if (ids.any { it in other.ids }) add(WorkEvidence.CATALOGUE_ID)
            if (titles.any { mine -> other.titles.any(mine::same) }) add(WorkEvidence.TITLE)
        }
    }

    /** The work that [key] is a source of; null when the app has nothing of it. */
    fun find(key: WorkKey): Work? = works.firstOrNull { it.has(key) }

    /** The works that look like another, each pair once, with their types still to compare. [kept]: those the user keeps apart, else the others. */
    fun alike(kept: Boolean = false): List<Alike> {
        if (kept && separate.isEmpty()) return emptyList()
        return traits.flatMapIndexed { i, a -> traits.subList(i + 1, traits.size).mapNotNull { b -> alike(a, b, kept) } }
    }

    /** The works that look like the one [key] is a source of, which comes first in each pair. */
    fun alike(key: WorkKey): List<Alike> {
        val (own, others) = traits.partition { it.work.has(key) }
        return own.flatMap { a -> others.mapNotNull { b -> alike(a, b) } }
    }

    private fun alike(a: Traits, b: Traits, kept: Boolean = false): Alike? = a.evidence(b).takeIf { it.isNotEmpty() && apart(a.work, b.work) == kept }?.let { Alike(a.work, b.work, it) }

    // why: by every source of the two, so the answer holds when one of them is taken out or another is added
    private fun apart(a: Work, b: Work): Boolean = separate.isNotEmpty() && separateKeys(a, b).any { it in separate }
}

/** Two works with [evidence] of being one, whatever their types. */
internal data class Alike(val a: Work, val b: Work, val evidence: Set<WorkEvidence>)

internal fun Work.has(key: WorkKey): Boolean = sources.any { it.key == key }

internal val WorkKey.member: MemberKey get() = MemberKey(source, SubscriptionKind.SERIES, seriesId)

/** How "keep separate" is remembered: each source of [a] with each one of [b]. */
internal fun separateKeys(a: Work, b: Work): List<String> = a.sources.flatMap { x -> b.sources.map { y -> linkPairKey(SubKey(x.key.source, x.key.seriesId), SubKey(y.key.source, y.key.seriesId)) } }

/** The works of what is saved ([rowsOfLists]), followed ([follows]), [joined] and in the media [links], each once. A saved film is none of them: it is one video, which no series is the same as. */
internal fun worksOf(rowsOfLists: List<TrackedWork>, follows: List<Subscription>, joined: List<WorkSource>, links: MediaLinks): List<Work> {
    val tracked = rowsOfLists.filterNot { it.isFilm }
    val homes = joined.associate { WorkKey(it.source, it.seriesId) to WorkKey(it.homeSource, it.homeSeriesId) }
    val rows = tracked.associateBy { WorkKey(it.source, it.seriesId) }
    val followed = follows.filter { it.kind == SubscriptionKind.SERIES }.map { WorkMember(WorkKey(it.source, it.creatorId), it.name, it.url.orEmpty(), it.avatar) }
    val linked = links.links.flatMap { it.members }.filter { it.key.kind == SubscriptionKind.SERIES && !it.key.isReference }
        .map { WorkMember(WorkKey(it.key.source, it.key.refId), it.name, it.member.url.orEmpty(), it.avatar) }
    val saved = tracked.map { WorkMember(WorkKey(it.source, it.seriesId), it.title, it.url, it.poster) }
    val sources = joined.sortedWith(compareBy({ it.position }, { it.source }, { it.seriesId })).map { WorkMember(WorkKey(it.source, it.seriesId), it.name, it.url, it.poster) }
    val types = joined.associate { WorkKey(it.source, it.seriesId) to it.type }
    return (sources + saved + followed + linked).distinctBy { it.key }.groupBy { homes[it.key] ?: it.key }
        .map { (home, members) -> Work(home, members, rows[home]?.type ?: types[members.first().key], rows[home]) }
}

private val savedFirst = compareBy<Work>({ it.saved?.addedAtMillis ?: Long.MAX_VALUE }, { -it.sources.size }, { it.home.source }, { it.home.seriesId })

/** This pair as a suggestion to join; null when the two are not of one type, or have only their titles in common on one source, where they are two works. */
internal fun Alike.suggestion(): WorkSuggestion? {
    if (a.type == null || a.type != b.type) return null
    val sources = b.sources.map { it.key.source }
    if (evidence == setOf(WorkEvidence.TITLE) && a.sources.any { it.key.source in sources }) return null
    val (into, other) = listOf(a, b).sortedWith(savedFirst)
    return WorkSuggestion(into, other, evidence)
}

/** Whether this pair is one story in two formats. A tracker numbers its series and its comics apart, so one id says nothing of the two. */
internal val Alike.related: Boolean get() = a.type != null && b.type != null && a.type != b.type && evidence.any { it != WorkEvidence.CATALOGUE_ID }
