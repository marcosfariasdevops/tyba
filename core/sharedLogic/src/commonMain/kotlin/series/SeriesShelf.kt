package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SeriesGrouping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.chapterRanges
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.workLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/** Whether a shelf needs every chapter, and how walking them went (docs/library.md). */
public enum class ShelfWalk { NOT_NEEDED, WALKING, DONE, FAILED }

/** What a volume is called; the UI turns it into words. */
public sealed interface VolumeTitle {
    /** An own volume's title, or the source's section title. */
    public data class Named(val text: String) : VolumeTitle

    /** "Volume N" in the series' terms: a volume number, a block's place, or a source section without a title (its number, else its place where no section has a number). */
    public data class Numbered(val number: Int) : VolumeTitle

    /** The chapters no volume holds, or a source section with neither title nor number beside numbered ones ("Other chapters"), counted by [number] when there are several. */
    public data class Other(val number: Int? = null) : VolumeTitle
}

/**
 * What a block holds of a series whose numbers start again in every section: from its [first] to its [last] numbered entry ("S1 E9–S2 E8"). An entry with
 * no section number goes by its section's name, [firstIn] and [lastIn] ("Finale E1–E8"); [lastIn] is null in the section of [first].
 */
public data class EntrySpan(val first: EntryRef, val last: EntryRef, val firstIn: VolumeTitle? = null, val lastIn: VolumeTitle? = null)

/** One volume as the shelf shows it. */
public data class ShelfVolume(
    val volume: Volume,
    val title: VolumeTitle,
    /** The own volume behind it; null for every other kind. */
    val custom: CustomVolume?,
    /** Its chapters loaded so far, in order, each with its entry ref: all of them, except a source volume's, which page in ([SeriesShelf.more]). */
    val chapters: List<Item>,
    /** Null until a source volume's first page arrives; true once every chapter is known (every page arrived without an error). */
    val complete: Boolean?,
    /** A source volume has another page. */
    val more: Boolean,
    val error: String?,
    /** Its chapter count when known: the chapters once complete, else the section's entry count. */
    val count: Int?,
    /** Its chapter numbers as ranges ("1-5, 7"), once complete; null for a block that has a [span]. */
    val numbers: String?,
    /** Chapters read to the end and whether one is part read, from history. */
    val finished: Int,
    val started: Boolean,
    /** The cover art: a source section's thumbnail, else its first chapter's; null means the series poster. Own covers are the UI's (docs/library.md). */
    val art: String?,
    /** Its chapters as rows: the translations of one entry together, over every page loaded so far (ADR 0019). */
    val entries: List<EntryTranslations>,
    /** Typed cause of [error] while in memory; cleared on success and retry. */
    val errorCause: Throwable? = null,
    /** [SeriesShelf.rest] is loading its remaining pages. */
    val loadingRest: Boolean = false,
    /** What a block holds where its numbers alone do not say it; null elsewhere. */
    val span: EntrySpan? = null,
) {
    val id: String get() = volume.id
}

/** What a shelved series' page draws. */
public data class ShelfState(
    val volumes: List<ShelfVolume> = emptyList(),
    /** The volume whose chapters are listed. */
    val open: ShelfVolume? = null,
    /** The volume the user chose, to keep across a recreation of the page; null when the shelf picked [open] itself. */
    val chosen: String? = null,
    val walk: ShelfWalk = ShelfWalk.NOT_NEEDED,
    val walkError: String? = null,
    /** The first openable chapter as the source lists it: what Read starts with nothing to continue. */
    val first: Item? = null,
    /** The own volumes, by position, also while the walk runs (for Move to volume and Restore source volumes). */
    val custom: List<CustomVolume> = emptyList(),
    /** Chapters picked on the page, in the order picked; empty when none or when the shelf is not selectable. */
    val selected: List<String> = emptyList(),
    /** History of every chapter the shelf knows and of the one to continue, by item id. */
    val progress: Map<String, HistoryEntry> = emptyMap(),
    /** The work's own grouping (ADR 0019); null when it follows the global setting. */
    val grouping: SeriesGrouping? = null,
    /** The groups the source sets, also while blocks or own volumes show in their place; null when it sets none, or while that is not known ([groupsKnown]). */
    val sourceGroups: SourceGroups? = null,
    /** [sourceGroups] is the whole answer: false during a walk and, for a source of one section, whose entries alone say its groups, after a failed one. */
    val groupsKnown: Boolean = false,
    /** The global per-group size pref's value, which the Organize dialog names. */
    val blockSize: Int = VolumeBlockPref.default,
    /** Typed cause of [walkError] while in memory; cleared on success and retry. */
    val walkErrorCause: Throwable? = null,
    /** The entry the page goes on with, by item id: the one part read or watched, else the next one; null with nothing to continue. */
    val continuing: String? = null,
) {
    /** Rows picked: an entry counts once however many of its translations are selected. */
    val selectedEntries: Int get() = picked.size

    /** The picked entries, one per row: the open volume's, and those that went to another volume when the walk split the one they were picked in. */
    val picked: List<EntryTranslations> get() {
        if (selected.isEmpty()) return emptyList()
        val ids = selected.toSet()
        return volumes.flatMap { v -> v.entries.filter { e -> e.itemIds.any { it in ids } } }
    }

    /** Entries read to the end, over every volume. */
    val finished: Int get() = volumes.sumOf { it.finished }

    /** How many entries the work has; null while one volume's count is not known. */
    val total: Int? get() {
        val counts = volumes.map { it.count }
        return if (counts.isEmpty() || null in counts) null else counts.filterNotNull().sum()
    }

    /** The work has no chapters at all: every volume is known and empty. */
    val noEntries: Boolean get() = volumes.isEmpty() || volumes.all { it.complete == true && it.chapters.isEmpty() && !it.more }
}

private class ShelfPage(
    val walk: SectionWalk,
    val generation: Int,
    val error: String?,
    val errorCause: Throwable? = null,
    val continuationFailed: Boolean = false,
)

private data class Raw(
    val custom: List<CustomVolume> = emptyList(),
    val blockSize: Int = VolumeBlockPref.default,
    val grouping: SeriesGrouping? = null,
    val continuing: PlayItem? = null,
    val reads: Map<String, SectionReads> = emptyMap(),
    val progress: Map<String, HistoryEntry> = emptyMap(),
    val pages: Map<String, ShelfPage> = emptyMap(),
    val walked: List<Item>? = null,
    val walk: ShelfWalk = ShelfWalk.NOT_NEEDED,
    val walkError: String? = null,
    val walkErrorCause: Throwable? = null,
    val chosen: String? = null,
    val selected: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    /** The volumes whose remaining pages [SeriesShelf.rest] is loading. */
    val resting: Set<String> = emptySet(),
)

/**
 * A series' shelf (docs/library.md), a comic's volumes or a video series' seasons: every volume, the open one, the walk of every chapter when volumes need it, each volume's chapters,
 * title inputs and reads, and the chapters Download volume queues. Not thread-safe: call from one dispatcher (the UI's).
 */
@OptIn(ExperimentalCoroutinesApi::class)
public class SeriesShelf internal constructor(
    private val scope: CoroutineScope,
    private val entries: SeriesRepository,
    private val prefs: PrefStore,
    private val source: String,
    private val series: Series,
    chosen: String?,
    private val selectable: Boolean,
) {
    private val raw = MutableStateFlow(Raw(chosen = chosen))
    private var generation = 0
    private var walkJob: Job? = null
    private val fetching = mutableMapOf<String, Pair<Int, Job>>()
    private val paging = mutableMapOf<String, Job>()

    /** Told each volume [open] chooses, before [state] says so. */
    internal var onOpen: (String) -> Unit = {}

    /** What to draw. */
    public val state: StateFlow<ShelfState> = raw.map { shelfOf(it) }.stateIn(scope, SharingStarted.Eagerly, shelfOf(raw.value))

    init {
        scope.launch {
            combine(prefs.pref(workLanguagesPref(source, series.id)), prefs.pref(ReadingLanguagesPref)) { _, _ -> entries.languageOrder(source, series.id, series.languages) }
                .distinctUntilChanged()
                .collect { o -> raw.update { it.copy(languages = o) } }
        }
        scope.launch { entries.customVolumes(source, series.id).collect { c -> raw.update { it.copy(custom = c) } } }
        scope.launch { prefs.pref(blockPrefOf(series.type)).collect { b -> raw.update { it.copy(blockSize = b) } } }
        scope.launch { entries.grouping(source, series.id).collect { g -> raw.update { it.copy(grouping = g) } } }
        scope.launch { entries.seriesContinue(source, series.id).collect { c -> raw.update { it.copy(continuing = c?.item?.takeIf { item -> item.source == source }) } } }
        scope.launch { entries.sectionReads(source, series.id).collect { r -> raw.update { it.copy(reads = r) } } }
        scope.launch {
            raw.map { r -> knownIds(r) }.distinctUntilChanged().flatMapLatest { ids -> entries.progress(source, ids) }
                .collect { p -> raw.update { it.copy(progress = p) } }
        }
        scope.launch { raw.map { needsWalk(it) }.distinctUntilChanged().collect { needed -> if (needed) startWalk() else stopWalk() } }
        // why: chapters can be picked while the walk runs, and the volume they were in is then replaced; the one that holds them now is the chosen one, also once the selection ends
        scope.launch {
            state.collect { s ->
                val open = s.open?.id
                if (s.selected.isNotEmpty() && open != null && open != s.chosen) raw.update { if (it.chosen == s.chosen) it.copy(chosen = open) else it }
            }
        }
        series.sections.firstOrNull()?.let { fetch(it) }
        scope.launch {
            state.map { s -> s.open?.takeIf { it.volume.kind == VolumeKind.SOURCE }?.id }.distinctUntilChanged().filterNotNull().collect { id ->
                series.sections.firstOrNull { it.id == id }?.let { fetch(it) }
            }
        }
    }

    /** Lists volume [id]; ignored while chapters are selected (a selection is of the open volume's chapters). */
    public fun open(id: String) {
        if (raw.value.selected.isNotEmpty()) return
        raw.update { it.copy(chosen = id) }
        onOpen(id)
    }

    /** Loads the next page of source volume [id]; a failure keeps what was loaded and sets its error. */
    public fun more(id: String) {
        // why: the walk of every chapter reads the same pages, so a page asked for beside it would load twice
        if (raw.value.walk == ShelfWalk.WALKING) return
        pending(id)?.let { fetchMore(id, it) }
    }

    /**
     * Loads the pages source volume [id] has left, one after another, saying so meanwhile ([ShelfVolume.loadingRest]). A failure stops it, keeps what was
     * loaded and sets its error. One call loads at most [WALK_TO_END_MAX_PAGES] pages, so a source that never ends does not hold the page; the volume then
     * still says it has [more][ShelfVolume.more], and another call goes on from there.
     */
    public fun rest(id: String): Unit = rest(id, WALK_TO_END_MAX_PAGES)

    /** [rest] with a smaller cap, for tests. */
    internal fun rest(id: String, maxPages: Int) {
        if (raw.value.walk == ShelfWalk.WALKING || id in raw.value.resting) return
        raw.update { it.copy(resting = it.resting + id) }
        scope.launch {
            try {
                var page = pending(id)
                var pages = 0
                while (page != null && pages++ < maxPages) {
                    fetchMore(id, page).join()
                    // why: a page a refresh replaced, or one that did not land, must not be asked for again and again
                    page = pending(id)?.takeIf { it !== page }
                }
            } finally {
                raw.update { it.copy(resting = it.resting - id) }
            }
        }
    }

    /** The loaded part of volume [id] when it has another page and no failure. */
    private fun pending(id: String): ShelfPage? = raw.value.pages[id]?.takeIf { it.walk.cursor != null && it.error == null }

    /** Retries source volume [id]'s failed page, keeping the rest and clearing the stale error. */
    public fun retry(id: String) {
        val page = raw.value.pages[id] ?: return
        if (page.error == null) return
        val cleared = ShelfPage(page.walk, page.generation, null)
        raw.update { r -> r.copy(pages = r.pages + (id to cleared)) }
        if (page.continuationFailed) {
            fetchMore(id, cleared)
        } else {
            series.sections.firstOrNull { it.id == id }?.let { fetch(it, retry = true) }
        }
    }

    /** Retries the full walk when volumes need it and it failed, independently of any volume page. */
    public fun retryWalk() {
        if (raw.value.walk == ShelfWalk.FAILED && needsWalk(raw.value)) startWalk(retry = true)
    }

    /** Retries what failed of volume [id]'s page: its own page and the walk of every chapter. */
    public fun retryAll(id: String) {
        val asked = raw.value.pages[id]?.error != null
        retry(id)
        // why: the page is on its way again, so the walk waits for it instead of asking once more
        if (raw.value.walk == ShelfWalk.FAILED && needsWalk(raw.value)) startWalk(retry = !asked)
    }

    // why: a pending page belongs to this page and reload generation; a refresh or replacement must win
    private fun fetchMore(id: String, page: ShelfPage): Job {
        paging[id]?.let { return it }
        val requestGeneration = generation
        // why: started once it is listed, so a page that lands at once cannot leave its finished job behind
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val next = runCatchingExceptions {
                    ShelfPage(page.walk.more(), page.generation, null)
                }.getOrElse { e ->
                    ShelfPage(page.walk, page.generation, e.errorText(), e, continuationFailed = true)
                }
                val current = raw.value.pages[id]
                if (current === page && generation == requestGeneration) setPage(id, next)
            } finally {
                paging -= id
            }
        }
        paging[id] = job
        job.start()
        return job
    }

    /** Fetches again: the open and the first source volume's pages and, when needed, the walk. Returns when they have answered. */
    public suspend fun reload() {
        generation++
        val jobs = mutableListOf<Job>()
        series.sections.firstOrNull()?.let { jobs += fetch(it) }
        state.value.open?.takeIf { it.volume.kind == VolumeKind.SOURCE }?.let { v -> series.sections.firstOrNull { it.id == v.id }?.let { jobs += fetch(it) } }
        if (needsWalk(raw.value)) jobs += startWalk()
        jobs.joinAll()
    }

    /** Picks or unpicks chapter [itemId]; does nothing when the shelf is not selectable. */
    public fun toggle(itemId: String) {
        if (!selectable) return
        raw.update { it.selecting(if (itemId in it.selected) it.selected - itemId else it.selected + itemId) }
    }

    /** Picks or unpicks every translation of [entry]; does nothing when the shelf is not selectable. */
    public fun toggle(entry: EntryTranslations) {
        if (!selectable) return
        raw.update {
            val ids = entry.itemIds
            it.selecting(if (ids.any { id -> id in it.selected }) it.selected - ids.toSet() else it.selected + ids.filter { id -> id !in it.selected })
        }
    }

    /** Picks every one of [rows] too; does nothing when the shelf is not selectable. */
    public fun pick(rows: List<EntryTranslations>) {
        if (!selectable) return
        raw.update { r -> r.selecting((r.selected + rows.flatMap { it.itemIds }).distinct()) }
    }

    // why: picking chapters chooses their volume, or marking them read would move the page on to the volume to continue with
    private fun Raw.selecting(ids: List<String>): Raw = copy(selected = ids, chosen = chosen ?: state.value.open?.id)

    public fun clearSelection() {
        raw.update { if (it.selected.isEmpty()) it else it.copy(selected = emptyList()) }
    }

    /** The openable chapters Download volume queues for volume [id]: a source volume's walked to its end ([SectionWalk.toEnd]), else its chapters. */
    public suspend fun toDownload(id: String): List<PlayItem> {
        val v = state.value.volumes.firstOrNull { it.id == id } ?: return emptyList()
        val chapters = if (v.volume.kind == VolumeKind.SOURCE) {
            val s = series.sections.firstOrNull { it.id == id } ?: return emptyList()
            SectionWalk(entries, source, refOf(s), series = series).toEnd().items
        } else {
            v.chapters
        }
        return chapters.filter { it.openable }.map { it.toPlayItem(source) }
    }

    private fun refOf(s: Section) = EntryRef(series.id, series.title, s.id, s.number)

    // why: docs/library.md, a source's sections are used as they are; a single section, the user's own volumes or blocks forced over the sections need every chapter
    private fun needsWalk(r: Raw): Boolean = series.sections.size <= 1 || r.custom.isNotEmpty() || forced(r)

    private fun forced(r: Raw): Boolean = r.grouping?.overSource == true

    // why: the entry to continue may be in a volume that is not loaded, and the page still says where it goes on
    private fun knownIds(r: Raw): List<String> = ((series.sections.flatMap { s -> r.pages[s.id]?.walk?.items.orEmpty() } + r.walked.orEmpty()).map { it.id } + listOfNotNull(r.continuing?.itemId)).distinct()

    private fun setPage(id: String, page: ShelfPage) {
        raw.update { it.copy(pages = it.pages + (id to page)) }
    }

    private fun startWalk(retry: Boolean = false): Job {
        walkJob?.cancel()
        // why: a reload keeps the volumes it already has while the chapters are walked again
        raw.update { if (it.walked != null) it.copy(walkError = null, walkErrorCause = null) else it.copy(walk = ShelfWalk.WALKING, walkError = null, walkErrorCause = null) }
        val job = scope.launch {
            runCatchingExceptions {
                val all = everyChapter(retry)
                raw.update { it.copy(walk = ShelfWalk.DONE, walked = all, walkError = null, walkErrorCause = null) }
            }.onFailure { e ->
                raw.update { it.copy(walk = ShelfWalk.FAILED, walked = null, walkError = e.errorText(), walkErrorCause = e) }
            }
        }
        walkJob = job
        return job
    }

    // why: a single section's first page is on the page already, so the walk goes on from it and a work that fits one page is not asked for twice; one
    // that failed fails the walk too, and only a [retry] asks for it again
    private suspend fun everyChapter(retry: Boolean): List<Item> {
        val only = series.sections.singleOrNull() ?: return entries.allChapters(source, series)
        val last = raw.value.pages[only.id]
        fetch(only, retry = retry && last != null && last.generation == generation && last.error != null && !last.continuationFailed).join()
        val page = raw.value.pages[only.id]?.takeIf { it.generation == generation } ?: return entries.allChapters(source, series)
        if (!page.continuationFailed) page.errorCause?.let { throw it }
        return walkOn(only.id, page).items
    }

    /** [page] of volume [id] walked to its end, at most [WALK_TO_END_MAX_PAGES] pages. A page that fails leaves those before it listed, and a retry goes on from there. */
    private suspend fun walkOn(id: String, page: ShelfPage): SectionWalk {
        var walk = page.walk
        var pages = 0
        return runCatchingExceptions {
            while (walk.cursor != null && pages++ < WALK_TO_END_MAX_PAGES) walk = walk.more()
            walk
        }.onFailure { if (walk !== page.walk && raw.value.pages[id] === page) setPage(id, ShelfPage(walk, page.generation, null)) }.getOrThrow()
    }

    private fun stopWalk() {
        walkJob?.cancel()
        walkJob = null
        raw.update { it.copy(walk = ShelfWalk.NOT_NEEDED, walked = null, walkError = null, walkErrorCause = null) }
    }

    // why: the cached first page shows at once and the fetch replaces it; one fetch per section and reload, however many ask
    private fun fetch(section: Section, retry: Boolean = false): Job {
        val gen = generation
        val running = fetching[section.id]
        // why: a retry clears the failed page's error before its own fetch answers, so a running fetch comes before the page
        if (!retry && running != null && running.first == gen && running.second.isActive) return running.second
        if (!retry && raw.value.pages[section.id]?.generation == gen) return Job().also { it.complete() }
        running?.second?.cancel()
        val job = scope.launch {
            val empty = SectionWalk(entries, source, refOf(section), series = series)
            if (raw.value.pages[section.id] == null) {
                entries.cachedSectionEntries(source, series.id, section.id, series)?.let { c ->
                    setPage(section.id, ShelfPage(SectionWalk(entries, source, empty.ref, c.items, c.nextCursor, series), -1, null))
                }
            }
            setPage(
                section.id,
                runCatchingExceptions {
                    ShelfPage(empty.load(), gen, null)
                }.getOrElse { e ->
                    ShelfPage(raw.value.pages[section.id]?.walk ?: empty, gen, e.errorText(), e)
                },
            )
        }
        fetching[section.id] = gen to job
        return job
    }

    private fun shelfOf(r: Raw): ShelfState {
        val sections = series.sections
        val needed = needsWalk(r)
        val walk = if (needed) r.walk else ShelfWalk.NOT_NEEDED
        val walked = if (needed && r.walk != ShelfWalk.FAILED) r.walked else null
        val volumes = when {
            !needed || walked == null -> sourceVolumes(sections)
            else -> volumesOf(sections, walked, r.custom, r.grouping?.blockSize ?: r.blockSize, forced(r)).ifEmpty { sourceVolumes(sections) }
        }
        val byId = walked.orEmpty().associateBy { it.id }
        val repeated = volumes.any { it.kind == VolumeKind.BLOCK } && walked.orEmpty().numbersRepeat()
        val shelf = volumes.map { shelfVolume(r, it, byId, repeated) }
        val resume = r.continuing
        val picked = r.selected.firstOrNull()
        val open = shelf.firstOrNull { it.id == r.chosen }
            ?: picked?.let { id -> shelf.firstOrNull { v -> v.chapters.any { it.id == id } } }
            // why: a series opens on the volume holding the entry to continue, the way a reader picks up a book where they left it
            ?: resume?.let { c -> shelf.firstOrNull { if (it.volume.kind == VolumeKind.SOURCE) it.id == c.entry?.sectionId else c.itemId in it.volume.itemIds } }
            ?: shelf.firstOrNull()
        // why: Read starts with the first translation in the language order (ADR 0019), from the first page, else the walk
        val firstEntries = { items: List<Item> -> items.byEntry(r.languages).firstNotNullOfOrNull { e -> e.translations.firstOrNull { it.openable } } }
        val first = sections.firstOrNull()?.let { r.pages[it.id]?.walk?.items }.orEmpty().let(firstEntries) ?: walked.orEmpty().let(firstEntries)
        return ShelfState(
            shelf, open, r.chosen, walk, r.walkError.takeIf { walk == ShelfWalk.FAILED }, first, r.custom, if (selectable) r.selected else emptyList(), r.progress, r.grouping, sourceGroupsOf(sections, walked.orEmpty()), walk != ShelfWalk.WALKING && (sections.size > 1 || walk == ShelfWalk.DONE), r.blockSize, r.walkErrorCause.takeIf { walk == ShelfWalk.FAILED }, resume?.itemId,
        )
    }

    private fun shelfVolume(r: Raw, v: Volume, walked: Map<String, Item>, repeated: Boolean): ShelfVolume {
        val isSource = v.kind == VolumeKind.SOURCE
        val section = if (isSource) series.sections.firstOrNull { it.id == v.id } else null
        val page = if (isSource) r.pages[v.id] else null
        val chapters = if (isSource) page?.walk?.items.orEmpty() else v.itemIds.mapNotNull { walked[it] }
        val complete = if (isSource) page?.let { it.walk.cursor == null && it.error == null } else true
        val numbers = chapters.mapNotNull { it.entry?.number }
        val custom = if (v.kind == VolumeKind.CUSTOM) r.custom.firstOrNull { "custom:${it.id}" == v.id } else null
        val title = when (v.kind) {
            VolumeKind.SOURCE -> sectionTitle(section)
            VolumeKind.CUSTOM -> VolumeTitle.Named(v.title.orEmpty())
            VolumeKind.NUMBERED, VolumeKind.BLOCK -> VolumeTitle.Numbered(v.number ?: 1)
            VolumeKind.LOOSE -> VolumeTitle.Other()
        }
        // why: with numbers that start again in every section, two blocks can both hold 1 to 12
        val span = if (repeated) spanOf(chapters) else null
        val entries = chapters.byEntry(r.languages)
        // why: a source that lists more entries than it counts does not know its count
        val count = if (isSource && complete != true) section?.entryCount?.takeIf { it >= entries.size } else entries.size
        val (finished, started) = if (isSource) {
            r.reads[v.id].let { (it?.finished ?: 0).let { f -> if (count != null) minOf(f, count) else f } to (it?.started == true) }
        } else {
            // why: an entry read in any of its languages is read (ADR 0019)
            val (read, unread) = entries.partition { e -> e.itemIds.any { r.progress[it]?.finished == true } }
            read.size to unread.any { e -> e.itemIds.any { r.progress[it]?.finished == false } }
        }
        return ShelfVolume(
            v, title, custom, chapters, complete, page?.error == null && page?.walk?.cursor != null, page?.error, count,
            numbers.takeIf { it.isNotEmpty() && span == null && complete == true }?.let { chapterRanges(it) },
            finished, started, if (isSource) section?.thumbnail else chapters.firstOrNull()?.thumbnail, entries, page?.errorCause, v.id in r.resting, span,
        )
    }

    // why: untitled specials listed before season 1 would be a second "Season 1" by their place
    private fun sectionTitle(section: Section?): VolumeTitle {
        val number = section?.number
        return when {
            section == null -> VolumeTitle.Other()
            section.title.isNotBlank() -> VolumeTitle.Named(section.title)
            number != null -> VolumeTitle.Numbered(number)
            series.sections.none { it.number != null } -> VolumeTitle.Numbered(series.sections.indexOf(section) + 1)
            else -> series.sections.filter { it.title.isBlank() && it.number == null }.let { VolumeTitle.Other(if (it.size > 1) it.indexOf(section) + 1 else null) }
        }
    }

    private fun spanOf(chapters: List<Item>): EntrySpan? {
        val refs = chapters.mapNotNull { it.entry?.takeIf { e -> e.number != null } }
        val sectionOf = { e: EntryRef -> series.sections.firstOrNull { it.id == e.sectionId } }
        // why: an entry may leave out the number its section has
        val numbered = { e: EntryRef -> if (e.section == null) e.copy(section = sectionOf(e)?.number) else e }
        val nameOf = { e: EntryRef -> if (e.section == null) sectionOf(e)?.let(::sectionTitle) else null }
        val from = numbered(refs.firstOrNull() ?: return null)
        val to = numbered(refs.last())
        return EntrySpan(from, to, nameOf(from), if (to.sectionId == from.sectionId) null else nameOf(to))
    }
}
