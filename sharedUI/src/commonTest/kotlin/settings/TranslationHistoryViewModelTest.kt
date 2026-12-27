package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationHistories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.HistoryOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.KeyFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.Retranslation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.WorkGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TranslationHistoryRoute
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TranslationHistoryViewModelTest {
    private val scheduler = TestCoroutineScheduler()

    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher(scheduler))

    @AfterTest fun reset() = Dispatchers.resetMain()

    private val today = LocalDate(2026, 5, 18)

    private fun at(date: LocalDate, hour: Int = 0) = date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() + hour * 3_600_000L

    private fun model(histories: FakeTranslationHistories, entry: String? = null, handle: SavedStateHandle = SavedStateHandle()) = TranslationHistoryViewModel(histories, FakeTranslationProviders(), { flowOf(emptyList()) }, handle, TranslationHistoryRoute(entry), { at(today, 12) }, TimeZone.UTC)

    @Test fun readsMorePagesAndFollowsTheHistory() {
        val histories = FakeTranslationHistories(List(55, ::entry))
        val model = model(histories)
        val state = { model.state.value }
        assertEquals(50, state().page.entries.size)
        model.loadMore()
        assertEquals(55, state().page.entries.size)
        assertFalse(state().page.hasMore)
        model.open("0")
        model.applyFilter(HistoryFilter(query = "Title 4"))
        assertEquals(11, state().page.matching)
        assertEquals("0", state().opened?.id, "an entry that is open stays, whatever the filter")
        model.delete("49")
        assertEquals(10, state().page.matching)
        assertEquals("0", state().opened?.id)
        model.clear()
        assertEquals(0, state().page.total)
        assertNull(state().opened)
        assertNull(state().openedId)
    }

    @Test fun theSearchWaitsForThePersonToStopTyping() {
        val model = model(FakeTranslationHistories(List(3, ::entry)))
        model.search("Title")
        model.search("Title 2")
        assertEquals("Title 2", model.state.value.filter.query)
        assertEquals(3, model.state.value.page.matching)
        scheduler.advanceTimeBy(1_000)
        assertEquals(1, model.state.value.page.matching)
    }

    @Test fun aDraftOfTheFiltersCountsWithoutChangingTheList() {
        val entries = listOf(
            entry(1).copy(createdAtMillis = at(today, 1)),
            entry(2).copy(createdAtMillis = at(LocalDate(2026, 5, 12)), workType = ContentType.COMIC),
            entry(3).copy(createdAtMillis = at(LocalDate(2026, 5, 11), 23), credentialAlias = null, credentialVersion = null),
        )
        val model = model(FakeTranslationHistories(entries))
        val state = { model.state.value }
        model.editFilters()
        assertEquals(3, state().draftCount)
        model.draft(HistoryFilter(dates = HistoryDates.Last(1)))
        assertEquals(1, state().draftCount)
        model.draft(HistoryFilter(dates = HistoryDates.Last(7)))
        assertEquals(2, state().draftCount, "7 days are today and the 6 before it")
        assertEquals(3, state().page.matching)
        model.closeFilters()
        assertNull(state().draft)
        assertEquals(HistoryFilter(), state().filter)
        model.editFilters()
        model.draft(HistoryFilter(key = KeyFilter.None))
        model.applyDraft()
        assertEquals(listOf("3"), state().page.entries.map { it.id })
        assertNull(state().draft)
        model.applyFilter(HistoryFilter(work = WorkGroup.COMICS, dates = HistoryDates.Between(LocalDate(2026, 5, 12), LocalDate(2026, 5, 12))))
        assertEquals(listOf("2"), state().page.entries.map { it.id })
    }

    @Test fun aSearchBesideTheOpenFiltersCountsInThem() {
        val model = model(FakeTranslationHistories(List(3, ::entry)))
        model.editFilters()
        model.search("Title 2")
        assertEquals(1, model.state.value.draftCount)
    }

    @Test fun aSearchClearedInTheListStaysClearedWhenTheOpenFiltersApply() {
        val model = model(FakeTranslationHistories(List(3, ::entry)))
        model.editFilters()
        model.search("green")
        model.draft(HistoryFilter(query = "green", work = WorkGroup.VIDEOS))
        model.applyFilter(HistoryFilter())
        assertEquals(HistoryFilter(work = WorkGroup.VIDEOS), model.state.value.draft, "what else was picked stays")
        model.applyDraft()
        assertEquals(HistoryFilter(work = WorkGroup.VIDEOS), model.state.value.filter)
    }

    @Test fun applyingTheSameFiltersKeepsThePagesThatWereRead() {
        val model = model(FakeTranslationHistories(List(120, ::entry)))
        model.loadMore()
        model.editFilters()
        model.applyDraft()
        assertEquals(100, model.state.value.page.entries.size)
        assertFalse(model.state.value.loading)
    }

    @Test fun theOldestCanComeFirst() {
        val model = model(FakeTranslationHistories(List(3, ::entry)))
        model.order(HistoryOrder.OLDEST)
        assertEquals(listOf("0", "1", "2"), model.state.value.page.entries.map { it.id })
    }

    @Test fun aLinkOpensItsEntryAndTheOneLeftOpenComesBack() {
        val histories = FakeTranslationHistories(List(3, ::entry))
        val handle = SavedStateHandle()
        val model = model(histories, "1", handle)
        assertEquals("1", model.state.value.opened?.id)
        model.open("2")
        assertEquals("2", model(histories, "1", handle).state.value.opened?.id)
        model.open(null)
        assertNull(model(histories, "1", handle).state.value.openedId)
    }

    @Test fun translatingAgainShowsTheNewEntryAndCanBeStopped() {
        val histories = FakeTranslationHistories(listOf(entry(1)))
        val model = model(histories, "1")
        val answer = CompletableDeferred<Retranslation>()
        histories.again = { answer.await() }
        model.translateAgain("1")
        assertEquals(Again("1"), model.state.value.again)
        histories.entries.value += entry(2)
        answer.complete(Retranslation.Done("2"))
        assertNull(model.state.value.again)
        assertEquals("2", model.state.value.opened?.id)

        histories.again = { awaitCancellation() }
        model.translateAgain("2")
        model.stopTranslating()
        assertNull(model.state.value.again)
        assertEquals("2", model.state.value.opened?.id)

        histories.again = { Retranslation.Failed(TranslationFailure.LIMIT) }
        model.translateAgain("2")
        assertEquals(Again("2", TranslationFailure.LIMIT), model.state.value.again)
    }

    @Test fun anAnswerDoesNotLeaveTheEntryThePersonWentTo() {
        val histories = FakeTranslationHistories(listOf(entry(1), entry(2)))
        val model = model(histories, "1")
        val answer = CompletableDeferred<Retranslation>()
        histories.again = { answer.await() }
        model.translateAgain("1")
        model.open("2")
        histories.entries.value += entry(3)
        answer.complete(Retranslation.Done("3"))
        assertEquals("2", model.state.value.opened?.id)
    }

    @Test fun anUnreadableHistoryIsReadAgainOnRequest() {
        val histories = FakeTranslationHistories(listOf(entry(1))).apply { failure = IllegalStateException("closed") }
        val model = model(histories)
        assertTrue(model.state.value.failed)
        assertFalse(model.state.value.loading)
        histories.failure = null
        model.retry()
        assertFalse(model.state.value.failed)
        assertEquals(1, model.state.value.page.entries.size)
    }

    private fun entry(index: Int) = TranslationHistory(
        id = index.toString(), source = "source", workId = "work", workKind = "item", field = "title",
        titleReference = "Title $index", sourceText = "Original", sourceLanguage = "fr", targetLanguage = "en",
        createdAtMillis = index.toLong(), provider = "provider", model = "model", credentialAlias = "Office",
        credentialVersion = "1", result = "Translated", providerId = "p1",
    )
}
