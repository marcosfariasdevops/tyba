package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomCover
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSourceLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.coverRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import okio.ByteString.Companion.toByteString

private val WorkSourceLink.key get() = WorkKey(source, seriesId)
private val WorkSourceLink.home get() = WorkKey(homeSource, homeSeriesId)

/**
 * Makes every source point at a home that points at itself (ADR 0030), inside the caller's transaction. Joins and removals made on two devices,
 * or here and in a backup, can leave a chain, a cycle or a home that is gone: [workHomes] settles the first two, and the sources of a missing home
 * take the first of them that is saved, else the first. What is saved under a home that is one no more fills what the new one lacks. It writes only what the rows say, with no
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
            db.workSources().get(home.source, home.seriesId)?.let { shareSaved(db, old, it) }
        }.onFailure { CrashReports.error("works", it) }
    }
}

// why: a work joined to a home that was removed elsewhere has what is saved of it under its own old home, which need not be the first
private suspend fun nextHome(db: TybaDatabase, sources: List<WorkSourceLink>): WorkKey {
    val sorted = sources.sortedWith(compareBy({ it.position }, { it.source }, { it.seriesId }))
    return (sorted.firstOrNull { db.tracked().has(it.source, it.seriesId) } ?: sorted.first()).key
}

/**
 * Fills what is saved under [home] with what is saved under [from], whose rows stay: the row in the lists, the grouping with the own volumes, the
 * covers, and the tracker ids and records. Stamped [now], or with the times the rows have.
 */
internal suspend fun shareSaved(db: TybaDatabase, from: WorkKey, home: WorkSource, now: Long? = null) {
    shareTracked(db, from, home, now)
    shareGroups(db, from, home, now)
    if (db.customCovers().storedAt(home.source, home.seriesId) == null) copyCover(db, from.source to from.seriesId, home.source to home.seriesId, now)
    shareTrackers(db, from, home, now)
}

// why: the two together, since own volumes win over a block size: volumes of one source beside a size of the other would hide it
private suspend fun shareGroups(db: TybaDatabase, from: WorkKey, home: WorkSource, now: Long?) {
    if (db.seriesGrouping().among(home.source, listOf(home.seriesId)).isNotEmpty() || db.customVolumes().list(home.source, home.seriesId).isNotEmpty()) return
    copyGroups(db, from, home, now)
}

/** Copies the grouping and the own volumes of [from], with the volumes' covers, to [home]. */
internal suspend fun copyGroups(db: TybaDatabase, from: WorkKey, home: WorkSource, now: Long?) {
    db.seriesGrouping().upsertAll(db.seriesGrouping().among(from.source, listOf(from.seriesId)).map { it.copy(source = home.source, seriesId = home.seriesId, updatedAtMillis = now ?: it.updatedAtMillis) })
    for (volume in db.customVolumes().list(from.source, from.seriesId)) {
        val copy = volume.copy(source = home.source, seriesId = home.seriesId, updatedAtMillis = now ?: volume.updatedAtMillis)
        db.customVolumes().upsert(copy)
        copyCover(db, volume.source to volume.coverRef, copy.source to copy.coverRef, now)
    }
}

private suspend fun copyCover(db: TybaDatabase, from: Pair<String, String>, to: Pair<String, String>, now: Long?) {
    val (source, ref) = from
    val image = db.customCovers().image(source, ref)?.takeUnless { isFrame(db, source, ref, it) } ?: return
    db.customCovers().upsert(CustomCover(to.first, to.second, image, now ?: checkNotNull(db.customCovers().storedAt(source, ref))))
}

/** Whether [image] is the frame of its video that a torrent got as its cover by itself (docs/torrents.md), which stands for no other source. */
internal suspend fun isFrame(db: TybaDatabase, source: String, ref: String, image: ByteArray): Boolean = source == TORRENT_SOURCE && db.torrents().frame(ref) == image.toByteString().sha256().hex()

private suspend fun shareTrackers(db: TybaDatabase, from: WorkKey, home: WorkSource, now: Long?) {
    val key = LocalKeys.tracked(home.source, home.seriesId)
    val own = db.externalIds().of(key).associate { it.scheme to it.id }
    for (id in db.externalIds().of(LocalKeys.tracked(from.source, from.seriesId))) {
        if (id.scheme !in own) db.externalIds().put(id.copy(localKey = key, updatedAtMillis = now ?: id.updatedAtMillis))
    }
    val recorded = db.trackerRecords().forWork(home.source, home.seriesId).map { it.service }.toSet()
    // why: a record of another title than the one the home is linked to would be sent to that one
    val records = db.trackerRecords().forWork(from.source, from.seriesId).filter { it.service !in recorded && own.getOrElse(it.service) { it.remoteId } == it.remoteId }
    db.trackerRecords().upsertAll(records.map { it.copy(source = home.source, seriesId = home.seriesId, updatedAtMillis = now ?: it.updatedAtMillis) })
}

private suspend fun shareTracked(db: TybaDatabase, from: WorkKey, home: WorkSource, now: Long?) {
    val other = db.tracked().get(from.source, from.seriesId) ?: return
    val own = db.tracked().get(home.source, home.seriesId)
    val next = own?.filledFrom(other) ?: other.movedTo(home)
    if (next != own) db.tracked().upsert(next.copy(updatedAtMillis = now ?: maxOf(next.updatedAtMillis, other.updatedAtMillis)))
}

/** This row as the one of [home], with the title and link that source gives. */
internal fun TrackedWork.movedTo(home: WorkSource): TrackedWork = copy(source = home.source, seriesId = home.seriesId, title = home.name, url = home.url, poster = home.poster ?: poster)

// why: the two sources list the same entries, so the further progress is the least the work can have; a join and every later change in history count the entries ([finishedEntries])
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
