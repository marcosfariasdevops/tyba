package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BROWSE_TYPE_ORDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseShelfLabelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseShelvesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseTypePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ShelfLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.defaultPins
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupBySource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.movePin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.searchScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sectionType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sourceTypes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.togglePin
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun typed(id: String, type: ContentType) = Item(id, type, id, "https://e/$id")
private fun sourced(key: String, id: String) = SourcedItem(key, typed(id, ContentType.VIDEO))

class BrowseTypesTest {
    private val v = ContentType.VIDEO
    private val m = ContentType.MUSIC
    private val c = ContentType.COMIC

    @Test fun typeOrder() {
        assertEquals(listOf(v, ContentType.LIVE, m, ContentType.PODCAST, c, ContentType.BOOK, ContentType.AUDIOBOOK), BROWSE_TYPE_ORDER)
    }

    @Test fun aDeclaredSectionTypeWins() {
        assertEquals(c, sectionType(c, setOf(v), listOf(typed("1", m))))
    }

    @Test fun theOnlySourceTypeComesNext() {
        assertEquals(m, sectionType(null, setOf(m), listOf(typed("1", v))))
    }

    @Test fun otherwiseTheMostCommonItemTypeAndTiesGoToTheEarlierInTheOrder() {
        assertEquals(m, sectionType(null, setOf(v, m), listOf(typed("1", m), typed("2", m), typed("3", v))))
        assertEquals(v, sectionType(null, emptySet(), listOf(typed("1", m), typed("2", v))))
    }

    @Test fun nothingToGoOnIsNull() {
        assertNull(sectionType(null, setOf(v, m), null))
        assertNull(sectionType(null, emptySet(), emptyList()))
    }

    @Test fun sourceTypesAreDeclaredOrThoseOfItsSections() {
        assertEquals(setOf(v), sourceTypes(setOf(v), listOf(m, null)))
        assertEquals(setOf(m, c), sourceTypes(emptySet(), listOf(m, null, c, m)))
        assertEquals(emptySet(), sourceTypes(emptySet(), listOf(null)))
    }

    @Test fun defaultPinsAreEachSourcesFirstSection() {
        val pins = defaultPins(listOf("a" to listOf(FeedSection("s1", "S1"), FeedSection("s2", "S2")), "b" to emptyList(), "c" to listOf(FeedSection("t", "T"))))
        assertEquals(listOf(ShelfPin("a", "s1"), ShelfPin("c", "t")), pins)
    }

    @Test fun toggleAppendsOrRemoves() {
        val a = ShelfPin("a", "1")
        val b = ShelfPin("b", "2")
        assertEquals(listOf(a, b), listOf(a).togglePin(b))
        assertEquals(listOf(b), listOf(a, b).togglePin(a))
    }

    @Test fun moveIsClamped() {
        val a = ShelfPin("a", "1")
        val b = ShelfPin("b", "2")
        val d = ShelfPin("d", "3")
        assertEquals(listOf(b, a, d), listOf(a, b, d).movePin(a, 1))
        assertEquals(listOf(b, d, a), listOf(a, b, d).movePin(a, 9))
        assertEquals(listOf(d, a, b), listOf(a, b, d).movePin(d, -9))
        assertEquals(listOf(a, b), listOf(a, b).movePin(d, 1))
    }

    @Test fun searchScopeByType() {
        val sources = listOf("a" to setOf(v), "b" to setOf(m, c), "any" to emptySet(), "d" to setOf(v, m))
        assertEquals(listOf("a", "any", "d"), searchScope(v, sources))
        assertEquals(listOf("b", "any", "d"), searchScope(m, sources))
        assertEquals(listOf("any"), searchScope(ContentType.PODCAST, sources))
        assertEquals(listOf("a", "b", "any", "d"), searchScope(null, sources))
    }

    @Test fun groupsFollowTheOrderThenFirstSeen() {
        val r = listOf(sourced("c", "1"), sourced("a", "2"), sourced("z", "3"), sourced("c", "4"), sourced("y", "5"))
        val groups = groupBySource(r, listOf("a", "b", "c"))
        assertEquals(listOf("a", "c", "z", "y"), groups.map { it.first })
        assertEquals(listOf("1", "4"), groups[1].second.map { it.item.id })
    }

    @Test fun shelvesPrefRoundTripsAndNullIsNeverSet() = runTest {
        val lib = testGraph()
        assertNull(lib.prefs.pref(BrowseShelvesPref).first())
        val pins = listOf(ShelfPin("a#b", "trending"), ShelfPin("c", ""))
        lib.prefs.set(BrowseShelvesPref, pins)
        assertEquals(pins, lib.prefs.pref(BrowseShelvesPref).first())
        lib.prefs.set(BrowseShelvesPref, emptyList())
        assertEquals(emptyList(), lib.prefs.pref(BrowseShelvesPref).first())
        lib.db.settings().put(Setting(BrowseShelvesPref.key, "not json"))
        assertNull(lib.prefs.pref(BrowseShelvesPref).first())
        assertEquals(PrefScope.SYNCED, BrowseShelvesPref.scope)
    }

    @Test fun typePrefRoundTrips() = runTest {
        val lib = testGraph()
        assertNull(lib.prefs.pref(BrowseTypePref).first())
        lib.prefs.set(BrowseTypePref, ContentType.PODCAST)
        assertEquals(ContentType.PODCAST, lib.prefs.pref(BrowseTypePref).first())
        lib.db.settings().put(Setting(BrowseTypePref.key, "bogus"))
        assertNull(lib.prefs.pref(BrowseTypePref).first())
        assertEquals(PrefScope.DEVICE, BrowseTypePref.scope)
    }

    @Test fun shelfLabelsPrefRoundTrips() = runTest {
        val lib = testGraph()
        assertEquals(emptyList(), lib.prefs.pref(BrowseShelfLabelsPref).first())
        val labels = listOf(ShelfLabel(ShelfPin("a#b", "x"), "Hot", ContentType.MUSIC), ShelfLabel(ShelfPin("c", ""), "New"))
        lib.prefs.set(BrowseShelfLabelsPref, labels)
        assertEquals(labels, lib.prefs.pref(BrowseShelfLabelsPref).first())
        lib.db.settings().put(Setting(BrowseShelfLabelsPref.key, "not json"))
        assertEquals(emptyList(), lib.prefs.pref(BrowseShelfLabelsPref).first())
        assertEquals(PrefScope.DEVICE, BrowseShelfLabelsPref.scope)
    }
}
