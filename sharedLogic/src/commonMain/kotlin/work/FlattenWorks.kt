package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSourceLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags

private val WorkSourceLink.key get() = WorkKey(source, seriesId)
private val WorkSourceLink.home get() = WorkKey(homeSource, homeSeriesId)

/**
 * Makes every source point at a home that points at itself (ADR 0030), inside the caller's transaction. Joins and removals made on two devices,
 * or here and in a backup, can leave a chain, a cycle or a home that is gone: [workHomes] settles the first two, and the sources of a missing home
 * take the first of them that is saved, else the first. What is saved under a home that is one no more goes into the new one's row. It writes only what the rows say, with no
 * time of its own, so every device writes the same.
 */
internal suspend fun flattenWorks(db: TybaDatabase) {
    val links = db.workSources().links().associateBy { it.key }
    val homes = workHomes(links.mapValues { it.value.home })
    val first = links.values.groupBy { homes.getValue(it.key) }.mapValues { (home, sources) -> if (home in links) home else nextHome(db, sources) }
    val moved = links.values.map { it to first.getValue(homes.getValue(it.key)) }.filter { (link, home) -> link.home != home }
    for ((link, home) in moved) db.workSources().setHome(link.source, link.seriesId, home.source, home.seriesId)
    val joined = moved.map { (link, home) -> link.home to home }.filter { (old, _) -> old in links }.distinct()
    for ((old, home) in joined.sortedWith(compareBy({ it.first.source }, { it.first.seriesId }))) {
        // why: a type or status from a newer app that Room's reader throws for costs this merge, not the peer's whole batch
        runCatchingContained {
            db.workSources().get(home.source, home.seriesId)?.let { shareTracked(db, old, it) }
        }.onFailure { CrashReports.error("works", it) }
    }
}

// why: a work joined to a home that was removed elsewhere has what is saved of it under its own old home, which need not be the first
private suspend fun nextHome(db: TybaDatabase, sources: List<WorkSourceLink>): WorkKey {
    val sorted = sources.sortedWith(compareBy({ it.position }, { it.source }, { it.seriesId }))
    return (sorted.firstOrNull { db.tracked().has(it.source, it.seriesId) } ?: sorted.first()).key
}

/** Fills what is saved under [home] with what is saved under [from], whose row stays; stamped [now], or with the later of the two times. */
internal suspend fun shareTracked(db: TybaDatabase, from: WorkKey, home: WorkSource, now: Long? = null) {
    val other = db.tracked().get(from.source, from.seriesId) ?: return
    val own = db.tracked().get(home.source, home.seriesId)
    val next = own?.filledFrom(other) ?: other.movedTo(home)
    if (next != own) db.tracked().upsert(next.copy(updatedAtMillis = now ?: maxOf(next.updatedAtMillis, other.updatedAtMillis)))
}

/** This row as the one of [home], with the title and link that source gives. */
internal fun TrackedWork.movedTo(home: WorkSource): TrackedWork = copy(source = home.source, seriesId = home.seriesId, title = home.name, url = home.url, poster = home.poster ?: poster)

// why: the two sources list the same entries, so the further progress is the least the work can have; adding them would count entries twice
private fun TrackedWork.filledFrom(other: TrackedWork): TrackedWork = copy(
    poster = poster ?: other.poster,
    score = score ?: other.score,
    progress = maxOf(progress, other.progress),
    total = total ?: other.total,
    ongoing = ongoing ?: other.ongoing,
    repeats = maxOf(repeats, other.repeats),
    startedOn = listOfNotNull(startedOn, other.startedOn).minOrNull(),
    finishedOn = finishedOn ?: other.finishedOn,
    notes = appended(notes, other.notes),
).withTags(tagList + other.tagList)

// why: by paragraph, so a source joined again, or on two devices, does not repeat its notes
private fun appended(own: String, other: String): String {
    val known = own.split(PARAGRAPH).toSet()
    return (listOf(own) + other.split(PARAGRAPH).filter { it !in known }).filter { it.isNotBlank() }.joinToString(PARAGRAPH)
}

private const val PARAGRAPH = "\n\n"
