package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesContinue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The dialogs and sheets of the series page that stay open across process death (a volume dialog holds a shelf's own objects, so it stays in the page). */
internal enum class SeriesDialog { FOLLOW, UNFOLLOW, LINK, EDIT, REMOVE_TRACKING, REMOVE_COPY, DOWNLOAD, COVER }

/** The bytes of a custom cover; a class of its own, with identity equality, so the state holds no bare array. */
internal class CustomCover(val bytes: ByteArray)

/**
 * What the series page draws (docs/ui.md). [info] is null until the series first loads; [reload] counts the loads asked for since (the section lists load again on it);
 * [hasCopy] is true for every source but a book on this device whose file is missing; [trackerLinking] is the tracker whose link dialog is open.
 */
internal data class SeriesUiState(
    val info: SeriesInfo? = null,
    val subscription: Subscription? = null,
    val tracked: TrackedWork? = null,
    val allTracked: List<TrackedWork> = emptyList(),
    val continuing: SeriesContinue? = null,
    val browsesTags: Boolean = false,
    val customCover: CustomCover? = null,
    val hasCopy: Boolean = true,
    val reload: Int = 0,
    val refreshing: Boolean = false,
    val dialogs: Set<SeriesDialog> = emptySet(),
    val trackerLinking: TrackerService? = null,
) {
    /** The series is followed (a subscription of its kind). */
    val followed: Boolean get() = subscription?.kind == SubscriptionKind.SERIES

    fun shows(dialog: SeriesDialog): Boolean = dialog in dialogs
}

/**
 * The series page's state (docs/ui.md): the series, whether it is followed or tracked, its custom cover, what to continue with and the open dialogs, with the
 * mutations of following, tracking, covers, own volumes and the local copy. The open dialogs live in [handle], so they survive process death.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SeriesViewModel(
    private val seriesRepository: SeriesRepository,
    private val subscriptions: SubscriptionRepository,
    private val tracking: TrackingRepository,
    private val artwork: ArtworkRepository,
    private val localBooks: LocalBookRepository,
    private val handle: SavedStateHandle,
    /** Where the local copy's file check runs. */
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val route = handle.toRoute<SeriesRoute>()
    private val source = route.source
    private val seriesId = route.seriesId

    // why: docs/reader.md, a book on this device has no source to follow; its copy may be missing (never imported here, or removed)
    private val isLocal = source == LOCAL_SOURCE
    private val reloads = MutableStateFlow(0)
    private val copyChanges = MutableStateFlow(0)
    private val refreshing = MutableStateFlow(false)
    private val openDialogs = handle.getMutableStateFlow(DIALOGS, emptyList<String>())
    private val linking = handle.getMutableStateFlow<String?>(LINKING, null)

    // why: the open work loads again on each reload, and the old text stays until the new arrives (docs/library.md)
    private val info: Flow<SeriesInfo?> = reloads.flatMapLatest { flow<SeriesInfo?> { emit(seriesRepository.info(source, seriesId)) } }.onStart { emit(null) }

    private val data = combine(
        info,
        subscriptions.of(source, seriesId).onStart<Subscription?> { emit(null) },
        tracking.work(source, seriesId).onStart<TrackedWork?> { emit(null) },
        tracking.works().onStart { emit(emptyList()) },
        seriesRepository.seriesContinue(source, seriesId).onStart<SeriesContinue?> { emit(null) },
    ) { i, s, t, all, c -> Data(i, s, t, all, c) }

    private val extras = combine(
        flow { emit(seriesRepository.browsesTags(source)) }.onStart { emit(false) },
        artwork.customCover(source, seriesId).map { bytes -> bytes?.let(::CustomCover) }.onStart<CustomCover?> { emit(null) },
        // why: a file check, so off the main thread
        copyChanges.map { !isLocal || withContext(defaultDispatcher) { localBooks.hasCopy(seriesId) } }.onStart { emit(true) },
        reloads,
        refreshing,
    ) { browses, cover, copy, reload, busy -> Extras(browses, cover, copy, reload, busy) }

    private val dialogs = combine(openDialogs, linking) { open, service ->
        Dialogs(SeriesDialog.entries.filter { it.name in open }.toSet(), TrackerService.entries.firstOrNull { it.name == service })
    }

    val uiState: StateFlow<SeriesUiState> = combine(data, extras, dialogs) { d, x, o ->
        SeriesUiState(d.info, d.subscription, d.tracked, d.allTracked, d.continuing, x.browsesTags, x.customCover, x.hasCopy, x.reload, x.refreshing, o.dialogs, o.trackerLinking)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), SeriesUiState())

    /** Loads the series again, keeping what shows until the new arrives. */
    fun reload() {
        reloads.update { it + 1 }
    }

    /** A pull to refresh or a changed language: loads again with the loading bar on until [settled]. */
    fun refresh() {
        refreshing.value = true
        reload()
    }

    /** The lists finished loading again. */
    fun settled() {
        refreshing.value = false
    }

    /** A book file was imported for this book: its copy is checked again and the page loads again. */
    fun bookImported() {
        copyChanges.update { it + 1 }
        reload()
    }

    fun show(dialog: SeriesDialog) {
        openDialogs.update { open -> if (dialog.name in open) open else ArrayList(open + dialog.name) }
    }

    fun hide(dialog: SeriesDialog) {
        // why: an ArrayList, the list type a saved state takes on every platform
        openDialogs.update { open -> ArrayList(open - dialog.name) }
    }

    fun linkTracker(service: TrackerService?) {
        linking.value = service?.name
    }

    /** Follows [series] into the groups [groupIds] and the new groups [names]. */
    suspend fun follow(series: Series, groupIds: Set<Long>, names: List<String>) {
        seriesRepository.followSeries(source, series, groupIds, names)
    }

    fun unfollow() {
        viewModelScope.launch { subscriptions.remove(source, seriesId) }
    }

    /** A blank row for [series] to start tracking from. */
    fun newWork(series: Series): TrackedWork = tracking.newWork(source, series)

    /** Saves the tracking [row]; [follow] is what the dialog asks for, which asks for the groups when it turns following on. */
    fun save(row: TrackedWork, follow: Boolean) {
        val followed = uiState.value.followed
        viewModelScope.launch { tracking.save(row) }
        if (follow && !followed) show(SeriesDialog.FOLLOW)
        if (!follow && followed) unfollow()
    }

    /** Stops tracking, and unfollows when it was followed. */
    fun removeTracking() {
        val followed = uiState.value.followed
        hide(SeriesDialog.EDIT)
        viewModelScope.launch {
            tracking.untrack(source, seriesId)
            if (followed) subscriptions.remove(source, seriesId)
        }
    }

    /** Removes the book's copy on this device and checks the page again. */
    fun removeCopy() {
        viewModelScope.launch {
            localBooks.removeCopy(seriesId)
            bookImported()
        }
    }

    fun resetCover() {
        viewModelScope.launch { artwork.resetCustomCover(source, seriesId) }
    }

    fun deleteVolume(volumeId: String) {
        viewModelScope.launch { seriesRepository.deleteCustomVolume(source, seriesId, volumeId) }
    }

    /** Adds an own volume holding [itemIds] and tells [made] its id. */
    fun addVolume(name: String, from: Double?, to: Double?, itemIds: List<String>, made: (String) -> Unit) {
        viewModelScope.launch { made(seriesRepository.addCustomVolume(source, seriesId, name, from, to, itemIds).id) }
    }

    fun updateVolume(volume: CustomVolume) {
        viewModelScope.launch { seriesRepository.updateCustomVolume(volume) }
    }

    fun moveToVolume(volumeId: String, itemIds: List<String>) {
        viewModelScope.launch { seriesRepository.moveToCustomVolume(source, seriesId, volumeId, itemIds) }
    }

    /** Groups the entries in blocks of [size]; null goes back to the source's own sections. */
    fun group(size: Int?, overSource: Boolean) {
        viewModelScope.launch { if (size == null) seriesRepository.clearGrouping(source, seriesId) else seriesRepository.setGrouping(source, seriesId, size, overSource) }
    }

    fun restoreVolumes() {
        viewModelScope.launch { seriesRepository.clearCustomVolumes(source, seriesId) }
    }

    /** The volume dialogs' changes. */
    val volumeEvents: VolumeEvents = VolumeEvents(::addVolume, ::updateVolume, ::moveToVolume, ::group, ::restoreVolumes)

    private data class Data(val info: SeriesInfo?, val subscription: Subscription?, val tracked: TrackedWork?, val allTracked: List<TrackedWork>, val continuing: SeriesContinue?)

    private data class Extras(val browsesTags: Boolean, val customCover: CustomCover?, val hasCopy: Boolean, val reload: Int, val refreshing: Boolean)

    private data class Dialogs(val dialogs: Set<SeriesDialog>, val trackerLinking: TrackerService?)

    private companion object {
        const val DIALOGS = "dialogs"
        const val LINKING = "trackerLinking"

        // why: the page keeps loading through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
