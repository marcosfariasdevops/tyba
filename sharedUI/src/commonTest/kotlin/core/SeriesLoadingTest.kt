package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** When a work's page still waits for its entries, so it keeps its place and says nothing about an empty list (docs/ui.md). */
class SeriesLoadingTest {
    private val album = Section("a", "Album")

    private fun body(listed: List<Section>, shown: Section?) = SeriesBody(
        source = "test",
        info = SeriesInfo("test", Series("m", "Artist", "https://m.test/m", type = ContentType.MUSIC, sections = listed), followed = false),
        comic = false,
        shelved = false,
        sections = listOfNotNull(shown),
        section = shown,
        terms = Terms.of(ContentType.MUSIC),
        pages = emptyMap(),
        progress = emptyMap(),
        select = {},
        more = {},
        retry = {},
        shelfState = null,
        gate = ContentGate(sfwMode = false, style = SfwStyle.HIDE),
        items = SeriesItemsUi(ItemStatuses.EMPTY, NoMenu, {}, emptyMap()) { _, _, _ -> },
    )

    @Test fun aKnownWorkWaitsForItsFirstSectionToOpen() {
        assertTrue(body(listOf(album), shown = null).loadingEntries)
        assertTrue(body(listOf(album), shown = album).loadingEntries)
    }

    @Test fun aWorkWithoutSectionsHasNothingToWaitFor() {
        assertFalse(body(emptyList(), shown = null).loadingEntries)
    }
}
