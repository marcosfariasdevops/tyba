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

    /** "Volume N" in the series' terms: a volume number, or a source section without a title (its number, else its place). */
    public data class Numbered(val number: Int) : VolumeTitle

    /** A block, named by the chapter numbers it holds ([chapterRanges]). */
    public data class Range(val text: String) : VolumeTitle

    /** The chapters no volume holds ("Other chapters"). */
    public data object Other : VolumeTitle
}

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
    /** Its chapter numbers as ranges ("1-5, 7"), once complete, for every kind but a block (whose title says it). */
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
    /** History of every chapter the shelf knows, by item id. */
    val progress: Map<String, HistoryEntry> = emptyMap(),
    /** The work's own grouping (ADR 0019); null when it follows the global setting. */
    val grouping: SeriesGrouping? = null,
    /** The global per-group size pref's value, for the Organize dialog's "Default" label. */
    val blockSize: Int = VolumeBlockPref.default,
    /** Typed cause of [walkError] while in memory; cleared on success and retry. */
    val walkErrorCause: Throwable? = null,
) {
    /** Rows picked: an entry counts once however many of its translations are selected. */
    val selectedEntries: Int get() {
        val picked = selected.toSet()
        return open?.entries?.count { e -> e.itemIds.any { it in picked } } ?: 0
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
    private val paging = mutableSetOf<String>()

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
        scope.launch { entries.seriesContinue(source, series.id).collect { c -> raw.update { it.copy(continuing = c?.item) } } }
        scope.launch { entries.sectionReads(source, series.id).collect { r -> raw.update { it.copy(reads = r) } } }
        scope.launch {
            raw.map { r -> knownIds(r) }.distinctUntilChanged().flatMapLatest { ids -> entries.progress(source, ids) }
                .collect { p -> raw.update { it.copy(progress = p) } }
        }
        scope.launch { raw.map { needsWalk(it) }.distinctUntilChanged().collect { needed -> if (needed) startWalk() else stopWalk() } }
        series.sections.firstOrNull()?.let { fetch(it) }
        scope.launch {
            state.map { s -> s.open?.takeIf { it.volume.kind == VolumeKind.SOURCE }?.id }.distinctUntilChanged().filterNotNull().collect { id ->
                series.sections.firstOrNull { it.id == id }?.let { fetch(it) }
            }
        }
    }

    /** Lists volume [id]; ignored while chapters are selected (a selection is of the open volume's chapters). */
    public fun open(id: String) {
        raw.update { if (it.selected.isEmpty()) it.copy(chosen = id) else it }
    }

    /** Loads the next page of source volume [id]; a failure keeps what was loaded and sets its error. */
    public fun more(id: String) {
        val page = raw.value.pages[id] ?: return
        if (page.walk.cursor == null || page.error != null) return
        fetchMore(id, page)
    }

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
        if (raw.value.walk == ShelfWalk.FAILED && needsWalk(raw.value)) startWalk()
    }

    // why: a pending page belongs to this page and reload generation; a refresh or replacement must win
    private fun fetchMore(id: String, page: ShelfPage) {
        if (!paging.add(id)) return
        val requestGeneration = generation
        scope.launch {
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
        raw.update { it.copy(selected = if (itemId in it.selected) it.selected - itemId else it.selected + itemId) }
    }

    /** Picks or unpicks every translation of [entry]; does nothing when the shelf is not selectable. */
    public fun toggle(entry: EntryTranslations) {
        if (!selectable) return
        raw.update {
            val ids = entry.itemIds
            it.copy(selected = if (ids.any { id -> id in it.selected }) it.selected - ids.toSet() else it.selected + ids.filter { id -> id !in it.selected })
        }
    }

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

    private fun knownIds(r: Raw): List<String> = (series.sections.flatMap { s -> r.pages[s.id]?.walk?.items.orEmpty() } + r.walked.orEmpty()).map { it.id }.distinct()

    private fun setPage(id: String, page: ShelfPage) {
        raw.update { it.copy(pages = it.pages + (id to page)) }
    }

    private fun startWalk(): Job {
        walkJob?.cancel()
        // why: a reload keeps the volumes it already has while the chapters are walked again
        raw.update { if (it.walked != null) it.copy(walkError = null, walkErrorCause = null) else it.copy(walk = ShelfWalk.WALKING, walkError = null, walkErrorCause = null) }
        val job = scope.launch {
            runCatchingExceptions {
                val all = entries.allChapters(source, series)
                raw.update { it.copy(walk = ShelfWalk.DONE, walked = all, walkError = null, walkErrorCause = null) }
            }.onFailure { e ->
                raw.update { it.copy(walk = ShelfWalk.FAILED, walked = null, walkError = e.errorText(), walkErrorCause = e) }
            }
        }
        walkJob = job
        return job
    }

    private fun stopWalk() {
        walkJob?.cancel()
        walkJob = null
        raw.update { it.copy(walk = ShelfWalk.NOT_NEEDED, walked = null, walkError = null, walkErrorCause = null) }
    }

    // why: the cached first page shows at once and the fetch replaces it; one fetch per section and reload, however many ask
    private fun fetch(section: Section, retry: Boolean = false): Job {
        val gen = generation
        if (!retry && raw.value.pages[section.id]?.generation == gen) return Job().also { it.complete() }
        val running = fetching[section.id]
        if (!retry && running != null && running.first == gen) return running.second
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
        val shelf = volumes.mapIndexed { place, v -> shelfVolume(r, v, place, byId) }
        val resume = r.continuing
        val open = shelf.firstOrNull { it.id == r.chosen }
            // why: a series opens on the volume holding the entry to continue, the way a reader picks up a book where they left it
            ?: resume?.let { c -> shelf.firstOrNull { if (it.volume.kind == VolumeKind.SOURCE) it.id == c.entry?.sectionId else c.itemId in it.volume.itemIds } }
            ?: shelf.firstOrNull()
        // why: Read starts with the first translation in the language order (ADR 0019), from the first page, else the walk
        val firstEntries = { items: List<Item> -> items.byEntry(r.languages).firstNotNullOfOrNull { e -> e.translations.firstOrNull { it.openable } } }
        val first = sections.firstOrNull()?.let { r.pages[it.id]?.walk?.items }.orEmpty().let(firstEntries) ?: walked.orEmpty().let(firstEntries)
        return ShelfState(
            shelf, open, r.chosen, walk, r.walkError.takeIf { walk == ShelfWalk.FAILED }, first, r.custom, if (selectable) r.selected else emptyList(), r.progress, r.grouping, r.blockSize, r.walkErrorCause.takeIf { walk == ShelfWalk.FAILED },
        )
    }

    private fun shelfVolume(r: Raw, v: Volume, place: Int, walked: Map<String, Item>): ShelfVolume {
        val isSource = v.kind == VolumeKind.SOURCE
        val section = if (isSource) series.sections.firstOrNull { it.id == v.id } else null
        val page = if (isSource) r.pages[v.id] else null
        val chapters = if (isSource) page?.walk?.items.orEmpty() else v.itemIds.mapNotNull { walked[it] }
        val complete = if (isSource) page?.let { it.walk.cursor == null && it.error == null } else true
        val numbers = chapters.mapNotNull { it.entry?.number }
        val custom = if (v.kind == VolumeKind.CUSTOM) r.custom.firstOrNull { "custom:${it.id}" == v.id } else null
        val title = when (v.kind) {
            VolumeKind.SOURCE -> v.title?.let { VolumeTitle.Named(it) } ?: VolumeTitle.Numbered(v.number ?: (place + 1))
            VolumeKind.CUSTOM -> VolumeTitle.Named(v.title.orEmpty())
            VolumeKind.NUMBERED -> VolumeTitle.Numbered(v.number ?: 1)
            VolumeKind.BLOCK -> VolumeTitle.Range(if (numbers.isEmpty()) (v.number ?: 1).toString() else chapterRanges(numbers))
            VolumeKind.LOOSE -> VolumeTitle.Other
        }
        val entries = chapters.byEntry(r.languages)
        val count = if (isSource) (if (complete == true) entries.size else section?.entryCount) else entries.size
        val (finished, started) = if (isSource) {
            r.reads[v.id].let { (it?.finished ?: 0).let { f -> if (count != null) minOf(f, count) else f } to (it?.started == true) }
        } else {
            entries.count { r.progress[it.shown.id]?.finished == true } to entries.any { r.progress[it.shown.id]?.finished == false }
        }
        return ShelfVolume(
            v, title, custom, chapters, complete, page?.error == null && page?.walk?.cursor != null, page?.error, count,
            numbers.takeIf { it.isNotEmpty() && v.kind != VolumeKind.BLOCK && complete == true }?.let { chapterRanges(it) },
            finished, started, if (isSource) section?.thumbnail else chapters.firstOrNull()?.thumbnail, entries, page?.errorCause,
        )
    }
}
