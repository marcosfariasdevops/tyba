package io.gitlab.marcosfariasdev.tyba.sharedui.film

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.scoreScalePref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FilmRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatusUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitlesChangesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The dialogs of a film's page: its library editor, and the question before the film is taken out, which is over the editor. */
internal enum class FilmDialog { EDIT, REMOVE }

/**
 * What a film's page draws (docs/library.md). [item] is the film as far as it is known: what its card said, then what its source says, with the strictest rating
 * of the two, of history and of the library. [detail] is the source's own words, null until it answers; [loading] is it being asked, and [error] why it did not
 * answer. [read] is false until history and the library were looked up, which may know a stricter rating. [seen] is the film's row of history, [work] its
 * row of the library, null for one that is not there, and [editing] what the library editor opened on.
 */
@Immutable
internal data class FilmUiState(
    val item: PlayItem,
    val detail: Detail? = null,
    val loading: Boolean = true,
    val error: Throwable? = null,
    val read: Boolean = false,
    val seen: HistoryEntry? = null,
    val work: TrackedWork? = null,
    val statuses: ItemStatuses = ItemStatuses.EMPTY,
    val sources: InstalledSources = InstalledSources(),
    val scale: ScoreScale = scoreScalePref(ContentType.VIDEO).default,
    val lists: List<String> = emptyList(),
    val editing: TrackedWork? = null,
    val removing: Boolean = false,
) {
    /** The rating is still to be known, so the content gate takes the film for the strictest meanwhile. */
    val ratingPending: Boolean get() = !read || (item.contentRating == null && detail == null && loading)

    /** What the content gate goes by. The card's own rating waits for [read], as a laxer one would show the film before the stricter is known. */
    val rating: ContentRating? get() = item.contentRating.takeIf { read }
}

/**
 * The page of the film of [route], a Koin parameter ([filmParameters]): the source's detail over [browse], asked for when the ViewModel is made and again on a pull
 * and when the titles change language, beside where the user is in the film ([history]) and its row of the library ([tracking]). Which dialog is open lives in [handle].
 */
internal class FilmViewModel(
    private val browse: BrowseRepository,
    private val tracking: TrackingRepository,
    history: HistoryRepository,
    itemStatus: ItemStatusUseCase,
    actions: ItemActions,
    sources: InstalledSourcesUseCase,
    titles: TitlesChangesUseCase,
    linkTrust: LinkTrustUseCase,
    private val prefs: PrefStore,
    private val route: FilmRoute,
    handle: SavedStateHandle,
) : ViewModel() {
    private val source = route.source
    private val workId = filmId(route.itemId)
    private val load = MutableStateFlow(Load())
    private var loading: Job? = null

    // why: a name, which a saved state keeps on every platform; empty is no dialog
    private val dialog = handle.getMutableStateFlow(DIALOG, "")

    // why: what the library keeps of a film's rating outlives the source's own, so the page goes by the stricter as the card there does
    private val saved = tracking.work(source, workId).map { work -> Saved(work, work?.let { tracking.filmItem(it) }?.contentRating) }

    private val seen = history.watched().map { it["$source/${route.itemId}"] }.distinctUntilChanged()

    // why: a state, so a page come back to goes on with what was read and is not masked again while it is read anew
    private val known: StateFlow<Known?> = combine<Saved, HistoryEntry?, Known?>(saved, seen, ::Known).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    private val film = combine(load, known) { load, known ->
        FilmUiState(
            route.item().told(load.detail, listOf(known?.saved?.rating, known?.seen?.contentRating)),
            load.detail,
            load.busy,
            load.error,
            read = known != null,
            seen = known?.seen,
            work = known?.saved?.work,
        )
    }

    // why: the row the editor opened on, kept here so that neither a change made elsewhere nor the page leaving the screen takes an edit under way with it
    private val editing = MutableStateFlow<TrackedWork?>(null)

    private val around = combine(
        itemStatus.statuses().onStart { emit(itemStatus.statusesNow()) },
        sources.sources().onStart { emit(InstalledSources()) },
        prefs.pref(scoreScalePref(ContentType.VIDEO)),
        tracking.listNames().onStart { emit(emptyList()) },
        ::Around,
    )

    val uiState: StateFlow<FilmUiState> = combine(film, around, editing, dialog) { film, around, editing, dialog ->
        film.copy(statuses = around.statuses, sources = around.sources, scale = around.scale, lists = around.lists, editing = editing, removing = dialog == FilmDialog.REMOVE.name)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), FilmUiState(route.item()))

    /** What the menus of the film and of the ones like it offer and do. */
    val menu: ItemMenuEvents = actions.menuEvents()

    /** What the description's links do. */
    val links: LinkEvents = linkTrust.events()

    init {
        refresh()
        // why: the editor of a page restored after process death opens again
        if (dialog.value.isNotEmpty()) edit()
        viewModelScope.launch { titles.changes(source).collect { if (it > 0) refresh() } }
    }

    /** Asks the source again, keeping what shows until it answers. */
    fun refresh() {
        loading?.cancel()
        load.update { it.copy(busy = true) }
        loading = viewModelScope.launch {
            runCatchingExceptions { browse.detail(source, route.itemId, route.sourceId) }
                .onSuccess {
                    load.value = Load(it, busy = false)
                    tracking.rateFilm(rated())
                }
                // why: a film whose source is down is still in history or the library and may be downloaded, so the page stays with what is known
                .onFailure { e -> load.update { it.copy(busy = false, error = e) } }
        }
    }

    /** Opens [dialog], or closes any for null. */
    fun show(dialog: FilmDialog?) {
        this.dialog.value = dialog?.name.orEmpty()
        if (dialog == null) {
            editing.value = null
        } else if (editing.value == null) {
            edit()
        }
    }

    private fun edit() {
        viewModelScope.launch {
            val row = tracking.work(source, workId).first() ?: tracking.newFilm(uiState.value.item)
            // why: the dialog may be closed again by the time the row is read
            if (dialog.value.isNotEmpty()) editing.value = row
        }
    }

    /** The film with the rating the source gave it, once it did. */
    private fun rated(): PlayItem = route.item().told(load.value.detail, emptyList())

    /** Stores the edited [row]; a film that is not in the library goes there. */
    fun save(row: TrackedWork) {
        val item = uiState.value.item
        viewModelScope.launch {
            // why: it puts the film's age rating beside its row, which the row itself does not hold
            tracking.saveFilm(item)
            tracking.save(row)
            // why: the source may have answered since the page was last drawn, with a stricter rating
            tracking.rateFilm(rated())
        }
    }

    /** Takes the film out of the library; its history stays. */
    fun remove() {
        show(null)
        viewModelScope.launch { tracking.untrack(source, workId) }
    }

    /** Turns SFW mode off, the way out of a page it covers. */
    fun sfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    /** What the source answered: its [detail], still there while it is asked again and when that failed with [error]. */
    private data class Load(val detail: Detail? = null, val busy: Boolean = true, val error: Throwable? = null)

    /** The film's row of the library and the strictest rating kept with it. */
    private data class Saved(val work: TrackedWork?, val rating: ContentRating?)

    private data class Known(val saved: Saved, val seen: HistoryEntry?)

    private data class Around(val statuses: ItemStatuses, val sources: InstalledSources, val scale: ScoreScale, val lists: List<String>)

    private companion object {
        const val DIALOG = "dialog"

        // why: the page keeps its state through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}

/** This film with what its source says of it in [detail]; which film it is never changes. It has the strictest rating of the source's, its card's and [others]. */
private fun PlayItem.told(detail: Detail?, others: List<ContentRating?>): PlayItem {
    val told = detail?.item?.toPlayItem(source, sourceId)
    val rating = (others + contentRating + told?.contentRating).filterNotNull().maxOrNull()
    if (told == null) return copy(contentRating = rating)
    return copy(
        title = told.title.ifBlank { title },
        url = told.url.ifBlank { url },
        creatorId = told.creatorId ?: creatorId,
        creatorName = told.creatorName ?: creatorName,
        creators = told.creators,
        thumbnail = told.thumbnail ?: thumbnail,
        thumbnails = told.thumbnails,
        durationSeconds = told.durationSeconds ?: durationSeconds,
        kind = if (told.kind == ItemKind.WORK) told.kind else kind,
        membersOnly = told.membersOnly,
        unavailable = told.unavailable,
        contentRating = rating,
    )
}
