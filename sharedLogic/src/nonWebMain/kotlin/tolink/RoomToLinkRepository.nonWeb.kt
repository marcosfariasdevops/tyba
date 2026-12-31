package io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFatal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingFind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SAME_PAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.adultSourcesShown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.browseSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.recountImported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.saveImported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withoutFinished
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.homeKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** [ToLinkRepository] over the tables. Koin builds it in `repositoryModule`. */
internal class RoomToLinkRepository(
    private val db: TybaDatabase,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    sourceCalls: SourceCalls,
    private val prefs: PrefStore,
    private val mediaLinks: MediaLinkRepository,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher]. */
    private val defaultDispatcher: CoroutineDispatcher,
) : ToLinkRepository {
    private val finder = WorkFinder(db, sourceCalls, prefs)

    override val looking: StateFlow<Looking?> = finder.looking

    /** The keys of the installed sources, each extension's in the order of its manifest. */
    private val sources: Flow<List<String>> = db.extensions().observeInstalled().map { exts -> exts.flatMap { it.browseSources() }.map { it.key } }.distinctUntilChanged()

    override fun works(): Flow<List<WaitingWork>> = combine(db.pendingWorks().observeAll(), db.pendingFinds().observeFound(), sources, mediaLinks.sourceOrder()) { works, finds, installed, order ->
        val extensions = order.withIndex().associate { (i, id) -> id to i }
        val rank = installed.withIndex().associate { (i, key) -> key to i }
        val found = finds.filter { it.source in rank }.sortedWith(compareBy<PendingFind>({ extensions[it.extensionId] ?: Int.MAX_VALUE }, { rank[it.source] })).groupBy { it.workId }
        works.sortedBy { it.title.lowercase() }.map { work ->
            val lines = work.refused.lines().toSet()
            val (refused, offered) = found[work.id].orEmpty().distinctBy { it.extensionId to it.seriesId }.partition { refusedLine(it.extensionId, it.seriesId) in lines }
            WaitingWork(work, offered.map { it.toFind() }, refused.map { it.toFind() })
        }
    }.distinctUntilChanged().flowOn(defaultDispatcher)

    private fun PendingFind.toFind() = WorkFind(
        LinkTarget(extensionId, seriesId, type, title, url, poster, entries),
        source,
        if (evidence == SAME_PAGE) FindEvidence.SamePage else FindEvidence.SameId(evidence),
        year,
        contentRating,
    )

    override suspend fun run() {
        val adult = combine(prefs.pref(MaxContentRatingPref), prefs.pref(SfwModePref)) { max, sfw -> adultSourcesShown(max, sfw) }.distinctUntilChanged()
        // why: a link takes its work off the list and starts the round again, which goes on where it was, since every answer is kept
        combine(sources, db.pendingWorks().observeIds().distinctUntilChanged(), adult) { _, _, _ -> }.collectLatest {
            // why: loop-bound: a round that fails must not end the ones after it, nor the start-up jobs that run beside this one
            runCatchingContained { finder.look() }.onFailure { e ->
                if (e.isFatal()) throw e
                CrashReports.error("tolink", e)
            }
        }
    }

    override suspend fun isSaved(source: String, seriesId: String): Boolean = db.workSources().homeKey(source, seriesId).let { db.tracked().has(it.source, it.seriesId) }

    override suspend fun link(targets: Map<String, LinkTarget>): LinkedWorks = write {
        val now = clock()
        val waiting = waitingRows(db, targets.keys)
        val saved = waiting.map { rows ->
            val target = targets.getValue(rows.work.id)
            val home = db.workSources().homeKey(target.source, target.seriesId)
            val progress = db.tracked().get(home.source, home.seriesId)?.progress ?: 0
            val key = WorkKey(target.source, target.seriesId)
            // why: read for each, since two of the works can be one series
            saveImported(db, key, rows.importedAs(target, progress, now).withoutFinished(db, key), now)
        }
        val rows = recountImported(db, saved.map { it.row }).associateBy { WorkKey(it.source, it.seriesId) }
        takeOffList(db, waiting.map { it.work.id })
        LinkedWorks(waiting.zip(saved) { w, s -> LinkedWork(w, s, rows.getValue(WorkKey(s.row.source, s.row.seriesId))) })
    }

    override suspend fun undo(linked: LinkedWorks) {
        write {
            val same = linked.works.filter { it.row == db.tracked().get(it.row.source, it.row.seriesId) }
            // why: the last first, since each one's old row is what the ones before it left
            for (link in same.asReversed()) {
                val (source, seriesId) = link.row.run { source to seriesId }
                val saved = link.saved
                if (saved.old == null) db.tracked().delete(source, seriesId) else db.tracked().upsert(saved.old)
                db.pendingProgress().delete(saved.marks)
                saved.ids.forEach { db.externalIds().delete(it.localKey, it.scheme) }
                saved.oldIds.forEach { db.externalIds().put(it) }
                if (saved.records.isNotEmpty()) {
                    db.trackerRecords().deleteForWork(source, seriesId)
                    db.trackerRecords().upsertAll(saved.oldRecords)
                }
            }
            putBackOnList(db, same.map { it.waiting })
        }
    }

    override suspend fun refuse(ids: Set<String>): RefusedFinds = write {
        val finds = waitingRows(db, ids).filter { rows -> rows.finds.any { it.seriesId.isNotEmpty() } }
        val before = finds.associate { it.work.id to it.work.refused }
        db.pendingWorks().upsertAll(
            finds.map { rows ->
                val lines = rows.finds.filter { it.seriesId.isNotEmpty() }.map { refusedLine(it.extensionId, it.seriesId) }
                rows.work.withRefused((rows.work.refused.lines().filter { it.isNotEmpty() } + lines).distinct().joinToString("\n"))
            },
        )
        RefusedFinds(before)
    }

    override suspend fun offerAgain(refused: RefusedFinds) {
        write { db.pendingWorks().upsertAll(waitingRows(db, refused.before.keys).map { it.work.withRefused(refused.before.getValue(it.work.id)) }) }
    }

    private fun PendingWork.withRefused(lines: String) = copy(refused = lines, updatedAtMillis = clock())

    override suspend fun remove(id: String): RemovedWork? = write { waitingRows(db, listOf(id)).firstOrNull()?.also { takeOffList(db, listOf(id)) }?.let(::RemovedWork) }

    override suspend fun restore(removed: RemovedWork) {
        write { putBackOnList(db, listOf(removed.rows)) }
    }

    private suspend fun <R> write(block: suspend () -> R): R = db.useWriterConnection { tx -> tx.immediateTransaction { block() } }
}
