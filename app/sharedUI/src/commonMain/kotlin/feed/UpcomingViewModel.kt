package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TYPING_PAUSE_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.firstDayOfWeek
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Confidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Expected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.FORECAST_MONTHS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Upcoming
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.UpcomingFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.UpcomingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArtUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilterState
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.familyFacet
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.quickFamily
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus

/** How many months before this one Upcoming goes back to. */
internal const val PAST_MONTHS = 12

/** How Upcoming lists its releases: in a line of days, or on a month's grid. */
internal enum class UpcomingView { AGENDA, MONTH }

/** The switch "Only what I'm watching or reading" as a value of the filter editor's draft. */
internal val startedFacet: FacetValue = FacetValue(FacetKind.STATUS, "started")

/** The switch "Show daily channels one by one", staged beside the filters; it narrows nothing, so it has no chip and does not count as one. */
internal val dailyFacet: FacetValue = FacetValue(FacetKind.STATUS, "daily")

/** What the filters say of the list: the repository's [filter], whether they leave out everything [expected], and whether the daily follows show one by one. */
internal data class UpcomingPicks(val filter: UpcomingFilter, val expected: Boolean, val oneByOne: Boolean)

/** These picks as the calendar reads them, searched for [text]. */
internal fun FacetSelection.upcomingPicks(text: String): UpcomingPicks {
    fun Map<FacetKind, Set<FacetValue>>.ids(kind: FacetKind) = this[kind].orEmpty().mapTo(LinkedHashSet()) { it.id }
    fun Map<FacetKind, Set<FacetValue>>.families() = ids(FacetKind.MEDIA).mapNotNullTo(LinkedHashSet()) { id -> FeedKind.entries.firstOrNull { it.name == id } }
    val kept = included.ids(FacetKind.CONFIDENCE)
    val left = excluded.ids(FacetKind.CONFIDENCE)
    // why: the calendar only knows which ones to keep, so leaving some out is keeping the others
    val confidences = Confidence.entries.filterTo(LinkedHashSet()) { (kept.isEmpty() || it.name in kept) && it.name !in left }
    val status = included[FacetKind.STATUS].orEmpty()
    return UpcomingPicks(
        UpcomingFilter(
            included.families(),
            excluded.families(),
            included.ids(FacetKind.SOURCE),
            excluded.ids(FacetKind.SOURCE),
            if (confidences.size == Confidence.entries.size) emptySet() else confidences,
            startedFacet in status,
            text,
        ),
        expected = confidences.isNotEmpty(),
        oneByOne = dailyFacet in status,
    )
}

/** One expected release, as the user picked it: a day has at most one of a follow, but for the items its source announced. */
internal data class PickedRelease(val follow: SubKey, val date: LocalDate, val itemId: String?) {
    fun toLines(): ArrayList<String> = ArrayList(listOf(follow.source, follow.creatorId, date.toString(), itemId.orEmpty()))
}

internal val Expected.picked: PickedRelease get() = PickedRelease(follow.key, occurrence.date, occurrence.itemId)

private fun pickedRelease(lines: List<String>): PickedRelease? = if (lines.size < 4) null else LocalDate.parseOrNull(lines[2])?.let { PickedRelease(SubKey(lines[0], lines[1]), it, lines[3].ifEmpty { null }) }

private fun LocalDate.Companion.parseOrNull(text: String): LocalDate? = runCatching { parse(text) }.getOrNull()

/**
 * What Upcoming draws (docs/ui.md). [calendar] is null until it is read; [month] is the first day of the month the grid shows and [day] the day picked in it.
 * [details] is the release picked, null when none is or it is no longer expected. [hidden] are the follows the user took off Upcoming. [following] is null until it is known
 * whether the user follows anything.
 */
@Immutable
internal data class UpcomingUiState(
    val today: LocalDate,
    val month: LocalDate,
    val day: LocalDate,
    val view: UpcomingView = UpcomingView.AGENDA,
    val calendar: Upcoming? = null,
    val agenda: List<AgendaSection> = emptyList(),
    val filters: FacetFilterState = FacetFilterState(),
    val details: Expected? = null,
    val hidden: List<Subscription> = emptyList(),
    val following: Boolean? = null,
    val sources: InstalledSources = InstalledSources(),
    val art: WorkArt = WorkArt.EMPTY,
    val newUploads: Boolean = false,
    val oneByOne: Boolean = false,
) {
    val hasPrevious: Boolean get() = month > today.month(-PAST_MONTHS)
    val hasNext: Boolean get() = month < today.month(FORECAST_MONTHS)

    /** The picks with a chip of their own. */
    val narrowing: FacetSelection get() = filters.picks.clear(dailyFacet)
}

/** The first day of the month [months] after the one of this date. */
internal fun LocalDate.month(months: Int = 0): LocalDate = LocalDate(year, month, 1).plus(months, DateTimeUnit.MONTH)

// why: a wait stands still while the computer sleeps, so the one for midnight looks at the clock on the way
private const val DAY_CHECK_MILLIS = 10L * 60 * 1000

/** The local day at [clock], again when a new one starts. */
internal fun days(zone: TimeZone, clock: () -> Long): Flow<LocalDate> = flow {
    while (true) {
        val today = localDateOf(clock(), zone)
        emit(today)
        delay((today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds() - clock()).coerceIn(1, DAY_CHECK_MILLIS))
    }
}.distinctUntilChanged()

/**
 * Upcoming, the release calendar beside Recent and Inbox (docs/ui.md): the agenda or a month of [upcoming] under its own search and filters, and the release or day
 * picked. What is picked lives in [handle], so it survives process death.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class UpcomingViewModel(
    private val upcoming: UpcomingRepository,
    private val subscriptions: SubscriptionRepository,
    private val prefs: PrefStore,
    private val gate: ContentGateUseCase,
    installedSources: InstalledSourcesUseCase,
    artwork: WorkArtUseCase,
    clock: () -> Long,
    private val handle: SavedStateHandle,
) : ViewModel() {
    private val zone = systemTimeZone()
    private val weekStart = firstDayOfWeek()
    private val start = localDateOf(clock(), zone)

    /** The filters of Upcoming, apart from the ones Recent and Inbox share: how sure a date is means nothing there, and a group nothing here. */
    val filters: FacetFilters = FacetFilters(handle, "upcoming")

    private val view = handle.getMutableStateFlow(VIEW, UpcomingView.AGENDA.name)
    private val month = handle.getMutableStateFlow(MONTH, "")
    private val day = handle.getMutableStateFlow(DAY, "")
    private val pick = handle.getMutableStateFlow(PICK, ArrayList<String>())
    private val typed = handle.getMutableStateFlow(QUERY, "")

    /** What the search field holds. */
    // why: Compose state and not the flow, or a field over it loses the letters typed before its value comes back
    var query: String by mutableStateOf(typed.value)
        private set

    private data class Place(val today: LocalDate, val view: UpcomingView, val month: LocalDate, val day: LocalDate)

    private val place: Flow<Place> = combine(days(zone, clock), view, month, day) { today, view, month, day ->
        val shown = (LocalDate.parseOrNull(month) ?: today).month()
        Place(today, if (view == UpcomingView.MONTH.name) UpcomingView.MONTH else UpcomingView.AGENDA, shown, LocalDate.parseOrNull(day) ?: if (shown == today.month()) today else shown)
    }

    // why: each letter typed would read the calendar again, so the search waits for a pause; an emptied field does not
    @OptIn(FlowPreview::class)
    private val searched = typed.map { it.trim() }.distinctUntilChanged().debounce { if (it.isEmpty()) 0L else TYPING_PAUSE_MILLIS }

    private val picks = combine(filters.state, searched) { state, text -> state.picks.upcomingPicks(text) }.distinctUntilChanged()

    // why: the calendar waits for the writes to settle, and what the user sets on a follow here shows at once
    private val follows: Flow<Map<SubKey, Subscription>> = subscriptions.all().map { all -> all.associateBy { it.key } }.distinctUntilChanged { a, b -> a.keys == b.keys && a.all { (key, f) -> b.getValue(key).let { it.notify == f.notify && it.showInUpcoming == f.showInUpcoming } } }

    private class Read(val calendar: Upcoming, val agenda: List<AgendaSection>, val oneByOne: Boolean)

    private val read: Flow<Read> = combine(place.map { if (it.view == UpcomingView.AGENDA) it.today to it.today.plus(FORECAST_MONTHS, DateTimeUnit.MONTH) else monthDays(it.month, weekStart).let { d -> d.first() to d.last() } }.distinctUntilChanged(), picks) { range, picks -> range to picks }
        .flatMapLatest { (range, picks) ->
            combine(upcoming.calendar(range.first, range.second, picks.filter), follows, Upcoming::now).map { all ->
                val calendar = if (picks.expected) all else all.copy(days = all.days.map { it.copy(expected = emptyList()) }.filter { it.released.isNotEmpty() })
                Read(calendar, calendar.agenda(weekStart, picks.oneByOne), picks.oneByOne)
            }
        }

    private class Around(val hidden: List<Subscription>, val following: Boolean, val sources: InstalledSources, val art: WorkArt, val newUploads: Boolean)

    private val around = combine(upcoming.hidden(), follows.map { it.isNotEmpty() }.distinctUntilChanged(), installedSources.sources(), artwork.observe(), prefs.pref(NewUploadsPref), ::Around)

    // why: the filters and the bar show at once, while the calendar and the sources are still read
    private val loaded: Flow<Pair<Read?, Around?>> = combine(read.startingWithNull(), around.startingWithNull()) { r, a -> r to a }

    val uiState: StateFlow<UpcomingUiState> = combine(place, filters.state, pick, loaded) { at, state, picked, (read, around) -> stateOf(at, state, picked, read, around) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), stateOf(Place(start, UpcomingView.AGENDA, start.month(), start), filters.now, emptyList(), null, null))

    private fun stateOf(at: Place, state: FacetFilterState, picked: List<String>, read: Read?, around: Around?): UpcomingUiState {
        val release = pickedRelease(picked)
        return UpcomingUiState(
            at.today, at.month, at.day, at.view, read?.calendar, read?.agenda.orEmpty(), state.copy(offers = offers(state, read?.calendar)),
            release?.let { r -> read?.calendar?.days?.firstOrNull { it.date == r.date }?.expected?.firstOrNull { it.picked == r } },
            around?.hidden.orEmpty(), around?.following, around?.sources ?: InstalledSources(), around?.art ?: WorkArt.EMPTY, around?.newUploads == true, read?.oneByOne == true,
        )
    }

    /** What the filters offer: the families and sources of the follows, where there are several or one is picked, and how sure a date is. */
    private fun offers(state: FacetFilterState, calendar: Upcoming?): Map<FacetKind, List<FacetValue>> {
        fun picked(kind: FacetKind) = listOfNotNull(state.picks, state.draft).flatMap { it.included[kind].orEmpty() + it.excluded[kind].orEmpty() }
        fun offer(kind: FacetKind, held: List<FacetValue>) = (held + picked(kind)).distinct().takeIf { held.size > 1 || picked(kind).isNotEmpty() }
        return buildMap {
            offer(FacetKind.MEDIA, FeedKind.entries.filter { it in calendar?.families.orEmpty() }.map(::familyFacet))?.let { put(FacetKind.MEDIA, it) }
            offer(FacetKind.SOURCE, calendar?.sources.orEmpty().map { FacetValue(FacetKind.SOURCE, it) })?.let { put(FacetKind.SOURCE, it) }
            put(FacetKind.CONFIDENCE, Confidence.entries.map { FacetValue(FacetKind.CONFIDENCE, it.name) })
        }
    }

    fun search(text: String) {
        query = text
        typed.value = text
    }

    fun show(next: UpcomingView) {
        view.value = next.name
        close()
    }

    /** Shows the month [months] after the one shown, on its first day, or on today in this month. */
    fun turn(months: Int) {
        val state = uiState.value
        val next = state.month.month(months).coerceIn(state.today.month(-PAST_MONTHS), state.today.month(FORECAST_MONTHS))
        month.value = next.toString()
        day.value = ""
        close()
    }

    fun showToday() {
        month.value = ""
        day.value = ""
        close()
    }

    fun pickDay(date: LocalDate) {
        day.value = date.toString()
        close()
    }

    fun open(release: Expected) {
        pick.value = release.picked.toLines()
    }

    fun close() {
        pick.value = ArrayList()
    }

    /** Takes off every pick that has a chip: not a single media family, which the quick chips show, and not the daily follows listed one by one. */
    fun clearFilters() {
        val picks = filters.now.picks.clear(dailyFacet).let { if (it.quickFamily == null) it else it.clear(FacetKind.MEDIA) }
        (picks.included.values + picks.excluded.values).flatten().forEach(filters::remove)
    }

    /** Takes off every pick, also the media family that only its quick chip shows. */
    fun showEverything() {
        filters.pickMedia(null)
        clearFilters()
    }

    private var focusing: Job? = null

    /** Opens the next release of [follow] in the agenda, whatever the filters and the search left; its page led here. */
    fun focus(follow: SubKey) {
        focusing?.cancel()
        focusing = viewModelScope.launch {
            val next = upcoming.next(follow).first() ?: return@launch
            filters.cancel()
            showEverything()
            search("")
            view.value = UpcomingView.AGENDA.name
            open(next)
        }
    }

    /** Has the releases of [follow] notify, or leaves it to the setting for all of them. */
    fun setNotify(follow: Subscription, on: Boolean) {
        viewModelScope.launch { subscriptions.setNotify(follow, if (on) NotifyMode.ALWAYS else NotifyMode.DEFAULT) }
    }

    fun setShown(follow: Subscription, shown: Boolean) {
        viewModelScope.launch { subscriptions.setShowInUpcoming(follow, shown) }
    }

    /** Why the content gate leaves the calendar empty, or null; Upcoming draws the follows of the Feed. */
    val hiddenBy: Flow<HiddenBy?> = gate.hiddenBy(StoredList.Feed(FeedFilter()))

    fun turnSfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    private companion object {
        const val VIEW = "upcomingView"
        const val MONTH = "upcomingMonth"
        const val DAY = "upcomingDay"
        const val PICK = "upcomingPick"
        const val QUERY = "upcomingQuery"
        const val STOP_AFTER_MILLIS = 5_000L
    }
}

private fun <T : Any> Flow<T>.startingWithNull(): Flow<T?> = flow {
    emit(null)
    emitAll(this@startingWithNull)
}

/** This calendar without the ones of [follows] that were hidden since it was read, and with whether each notifies. */
private fun Upcoming.now(follows: Map<SubKey, Subscription>): Upcoming {
    fun shown(follow: Subscription) = follows[follow.key]?.showInUpcoming != false
    return copy(
        days = days.map { day ->
            day.copy(
                released = day.released.filter { shown(it.follow) },
                expected = day.expected.filter { shown(it.follow) }.map { it.copy(follow = it.follow.copy(notify = follows[it.follow.key]?.notify ?: it.follow.notify)) },
            )
        }.filter { it.released.isNotEmpty() || it.expected.isNotEmpty() },
    )
}
