package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationHistories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.KeyFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TranslationHistoryViewModelTest {
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    @Test fun filtersPagesAndDeletesHistory() {
        val histories = FakeTranslationHistories(List(55, ::entry))
        val model = TranslationHistoryViewModel(histories)
        val state = { model.state.value }
        assertEquals(50, state().page.entries.size)
        assertEquals(listOf("model"), state().facets.models)
        model.loadMore()
        assertEquals(55, state().page.entries.size)
        assertFalse(state().page.hasMore)
        model.open("0")
        model.setFilter(TranslationFilter(text = "Title 4", model = "model", key = KeyFilter.Named("Office"), afterMillis = 40, beforeMillis = 49))
        assertEquals(10, state().page.matching)
        // an entry that is open stays, whatever the filter
        assertEquals("0", state().opened?.id)
        model.delete("49")
        assertEquals(9, state().page.entries.size)
        histories.entries.value += entry(49)
        assertEquals(10, state().page.entries.size)
        model.clear()
        assertEquals(0, state().page.total)
        assertNull(state().opened)
    }

    @Test fun anUnreadableHistoryIsReadAgainOnRequest() {
        val histories = FakeTranslationHistories(listOf(entry(1))).apply { failure = IllegalStateException("closed") }
        val model = TranslationHistoryViewModel(histories)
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
