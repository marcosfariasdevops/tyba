package io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFatal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FindKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingFind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SAME_PAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.adultSourcesShown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.browseSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.hostAllowed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.linkDomain
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifestOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.servedDomains
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.normalizeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.similarity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.totalEntries
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlin.random.Random

/** A source that may have some of the waiting works. [adult] ones are asked only while the age limit and SFW mode show them. [domains]: the sites it serves, when it can tell what a page of them is. */
private class AskedSource(val key: String, val extensionId: String, val sourceId: String?, val adult: Boolean, val searches: Boolean, val types: Set<ContentType>, val domains: List<String>) {
    fun knowsPage(link: String?): Boolean = domains.isNotEmpty() && link?.let(::linkDomain)?.let { hostAllowed(it, domains) } == true

    fun searchesFor(work: PendingWork): Boolean = searches && work.ids.isNotEmpty() && (types.isEmpty() || types.any { it.readable == work.type.readable })
}

/** Asks the installed sources for the waiting works, each source once for each work, and keeps what they have in `pending_finds`. [random]: where in the list each source starts. */
internal class WorkFinder(private val db: TybaDatabase, private val sourceCalls: SourceCalls, private val prefs: PrefStore, private val random: Random = Random.Default) {
    private val state = MutableStateFlow<Looking?>(null)
    val looking: StateFlow<Looking?> = state.asStateFlow()

    /** Asks every question that has no answer yet. A source that failed on a work is asked again the next time. */
    suspend fun look() {
        val installed = sources()
        // why: what a hidden source has stays, since the content gate hides the work by it
        db.pendingFinds().keepOnly(installed.map { it.key })
        val adult = adultSourcesShown(prefs.prefValue(MaxContentRatingPref), prefs.prefValue(SfwModePref))
        val sources = installed.filter { adult || !it.adult }
        val works = db.pendingWorks().listAll().sortedBy { it.title.lowercase() }
        val asked = db.pendingFinds().asked().toHashSet()
        val questions = sources.associateWith { s -> works.filter { FindKey(it.id, s.key) !in asked && (s.knowsPage(it.link) || s.searchesFor(it)) } }.filterValues { it.isNotEmpty() }
        if (questions.isEmpty()) return
        val round = Round(works, questions)
        val slots = Semaphore(AT_ONCE)
        try {
            coroutineScope {
                for ((source, wanted) in questions) launch { slots.withPermit { ask(source, wanted, round) } }
            }
        } finally {
            state.value = null
        }
    }

    /** Counts the works that have all their answers. */
    private inner class Round(works: List<PendingWork>, questions: Map<AskedSource, List<PendingWork>>) {
        private val lock = Mutex()
        private val left = questions.flatMap { (source, wanted) -> wanted.map { it.id to source.key } }.groupBy({ it.first }, { it.second }).mapValues { it.value.toMutableSet() }.toMutableMap()
        private val total = works.size
        private val extensions = questions.keys.map { it.extensionId }.distinct().size

        init {
            show()
        }

        suspend fun answered(work: PendingWork, source: AskedSource) = lock.withLock {
            val waits = left[work.id] ?: return@withLock
            waits -= source.key
            if (waits.isEmpty()) left -= work.id
            show()
        }

        private fun show() {
            state.value = Looking(extensions, total - left.size, total)
        }
    }

    private suspend fun ask(source: AskedSource, works: List<PendingWork>, round: Round) {
        // why: scheduled; an extension that does not open leaves its works unasked, for the next time, and an Error of its script must not end the jobs beside this one on every launch
        runCatchingContained {
            sourceCalls.callSource(source.extensionId, source.sourceId) { runtime ->
                // why: the round stops at a source that keeps failing, so one that always began at the first work would never get past three it cannot answer for
                val start = random.nextInt(works.size)
                var failures = 0
                for (work in works.drop(start) + works.take(start)) {
                    // why: a site that is down fails for every work, so the rest of a long list is not tried now
                    if (failures == MAX_FAILURES) break
                    // why: caught for each work and not logged, since a list can have hundreds that a source throws on
                    runCatchingContained { runtime.find(source, work) }.fold(
                        onSuccess = { find ->
                            failures = 0
                            db.pendingFinds().insertAll(listOf(find))
                        },
                        onFailure = { e ->
                            if (e.isFatal()) throw e
                            failures++
                        },
                    )
                    round.answered(work, source)
                }
            }
        }.onFailure { e ->
            if (e.isFatal()) throw e
            CrashReports.error("extension", e)
        }
        for (work in works) round.answered(work, source)
    }

    private suspend fun ExtensionRuntime.find(source: AskedSource, work: PendingWork): PendingFind {
        val link = work.link
        if (link != null && source.knowsPage(link)) {
            resolveUrl(link)?.takeIf { it.kind == UrlKind.SERIES && it.id.isNotBlank() }?.let { return found(source, work, series(it.id), SAME_PAGE) }
        }
        if (source.searchesFor(work)) {
            val title = normalizeText(work.title)
            // why: a search does not give the ids, and each series is one more request, so only the closest are opened
            val closest = search(work.title).items.filter { it.kind == ItemKind.SERIES && it.type.readable == work.type.readable }.distinctBy { it.id }
                .sortedByDescending { similarity(normalizeText(it.title), title) }.take(MAX_OPENED)
            val failed = mutableListOf<Throwable>()
            for (item in closest) {
                // why: one result that is gone says nothing of the others
                val series = runCatchingExceptions { series(item.id) }.onFailure { failed += it }.getOrNull() ?: continue
                work.ids.entries.firstOrNull { (scheme, id) -> series.externalIds[scheme] == id }?.let { return found(source, work, series, it.key) }
            }
            // why: the one that failed may be the work, so the source is asked for it again another time
            if (failed.isNotEmpty()) throw failed.first()
        }
        return PendingFind(work.id, source.key)
    }

    private fun found(source: AskedSource, work: PendingWork, series: Series, evidence: String) = PendingFind(
        work.id, source.key, series.id, series.title, series.url, series.poster, series.type, evidence,
        year = series.year, entries = series.totalEntries(), contentRating = series.contentRating,
    )

    /** Every installed source, those the age limit hides too. */
    private suspend fun sources(): List<AskedSource> {
        val granted = db.extensions().listGrants().groupBy({ it.extensionId }, { it.domain })
        return db.extensions().list().flatMap { e ->
            // why: a bundle that never names them has neither an id to compare nor a link it knows, so its runtime need not start
            val hasIds = "externalIds" in e.code
            val domains = if ("resolveUrl" in e.code) e.manifestOrNull()?.servedDomains(granted[e.id].orEmpty()).orEmpty() else emptyList()
            e.browseSources().map { s -> AskedSource(s.key, e.id, s.sourceId, s.adult, hasIds && Capability.SEARCH in s.capabilities, s.types, domains) }
        }
    }

    private companion object {
        /** Extensions asked at the same time. */
        const val AT_ONCE = 4

        /** After this many works in a row that a source fails on, the rest wait for the next time. */
        const val MAX_FAILURES = 3

        /** Results of one search whose ids are read. */
        const val MAX_OPENED = 3
    }
}
