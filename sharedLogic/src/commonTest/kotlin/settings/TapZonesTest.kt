package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.tapAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.tapRegions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val LTR = ReadingMode.PAGED_LTR
private val RTL = ReadingMode.PAGED_RTL
private val PREV = TapAction.PREVIOUS
private val NEXT = TapAction.NEXT
private val MENU = TapAction.MENU

/** Cell centres of a 20 by 20 grid: none lies on a zone border (multiples of 0.05, thirds, 0.15), so mirroring cannot flip one. */
private val GRID: List<Float> = List(20) { (it + 0.5f) / 20 }

private fun TapZones.at(mode: ReadingMode, x: Float, y: Float) = tapAction(this, mode, x, y)

class TapZonesTest {
    @Test fun lShapedTurnsBackOnTheLeftAndTopAndOnOnTheRightAndBottom() {
        val z = TapZones.L_SHAPED
        assertEquals(PREV, z.at(LTR, 0.1f, 0.5f), "left column")
        assertEquals(PREV, z.at(LTR, 0.5f, 0.1f), "top band")
        assertEquals(NEXT, z.at(LTR, 0.9f, 0.5f), "right column")
        assertEquals(NEXT, z.at(LTR, 0.5f, 0.9f), "bottom band")
        assertEquals(MENU, z.at(LTR, 0.5f, 0.5f), "the middle")
        assertEquals(PREV, z.at(LTR, 0.1f, 0.1f), "top left corner")
        assertEquals(NEXT, z.at(LTR, 0.9f, 0.1f), "the right column holds the top right corner")
        assertEquals(PREV, z.at(LTR, 0.1f, 0.9f), "the left column holds the bottom left corner")
    }

    @Test fun kindleLikeShowsTheBarsOnTheTopStripAndGoesBackOnlyOnANarrowLeftStrip() {
        val z = TapZones.KINDLE
        assertEquals(MENU, z.at(LTR, 0.5f, 0.05f), "top strip")
        assertEquals(MENU, z.at(LTR, 0.05f, 0.05f), "the top strip wins over the left strip")
        assertEquals(PREV, z.at(LTR, 0.1f, 0.5f), "left strip")
        assertEquals(NEXT, z.at(LTR, 0.3f, 0.5f), "everything right of the strip goes on")
        assertEquals(NEXT, z.at(LTR, 0.5f, 0.5f), "the middle goes on")
        assertEquals(NEXT, z.at(LTR, 0.9f, 0.9f))
    }

    @Test fun leftRightSplitsTheWindowInTwoWithAStripBetween() {
        val z = TapZones.LEFT_RIGHT
        assertEquals(PREV, z.at(LTR, 0.1f, 0.5f))
        assertEquals(PREV, z.at(LTR, 0.35f, 0.5f), "wider than the edge zones")
        assertEquals(MENU, z.at(LTR, 0.5f, 0.5f), "centre strip")
        assertEquals(NEXT, z.at(LTR, 0.65f, 0.5f))
        assertEquals(NEXT, z.at(LTR, 0.9f, 0.1f), "the height does not matter")
    }

    @Test fun everyLayoutMirrorsInRightToLeft() {
        for (z in TapZones.entries) {
            for (x in GRID) {
                for (y in GRID) {
                    assertEquals(z.at(LTR, x, y), z.at(RTL, 1 - x, y), "$z at $x,$y")
                }
            }
        }
    }

    @Test fun invertedSwapsEdgesAndOffNeverTurns() {
        for (x in GRID) {
            for (y in GRID) {
                val edges = TapZones.EDGES.at(LTR, x, y)
                val swapped = when (edges) {
                    TapAction.PREVIOUS -> NEXT
                    TapAction.NEXT -> PREV
                    TapAction.MENU -> MENU
                }
                assertEquals(swapped, TapZones.INVERTED.at(LTR, x, y))
                assertEquals(MENU, TapZones.OFF.at(LTR, x, y))
            }
        }
    }

    @Test fun aColumnScrollsOnItsTopAndBottomThirdsWhateverTheLayout() {
        for (z in listOf(TapZones.EDGES, TapZones.L_SHAPED, TapZones.KINDLE, TapZones.LEFT_RIGHT)) {
            for (x in GRID) {
                assertEquals(PREV, z.at(ReadingMode.VERTICAL, x, 0.1f), "$z top")
                assertEquals(MENU, z.at(ReadingMode.VERTICAL, x, 0.5f), "$z middle")
                assertEquals(NEXT, z.at(ReadingMode.VERTICAL, x, 0.9f), "$z bottom")
            }
        }
    }

    @Test fun theRegionsCoverTheWindowExactlyOnce() {
        for (z in TapZones.entries) {
            for (m in ReadingMode.entries) {
                for (x in GRID) {
                    for (y in GRID) {
                        val hits = tapRegions(z, m).filter { x >= it.left && x < it.right && y >= it.top && y < it.bottom }
                        assertEquals(1, hits.size, "$z $m at $x,$y")
                        assertEquals(tapAction(z, m, x, y), hits.single().action, "$z $m at $x,$y")
                    }
                }
            }
        }
    }

    @Test fun everyRegionLiesInsideTheWindow() {
        for (z in TapZones.entries) {
            for (m in ReadingMode.entries) {
                for (r in tapRegions(z, m)) {
                    assertTrue(0f <= r.left && r.left < r.right && r.right <= 1f && 0f <= r.top && r.top < r.bottom && r.bottom <= 1f, "$z $m $r")
                }
            }
        }
    }

    @Test fun storedValuesOfTheEarlierLayoutsStillDecode() {
        for (name in listOf("EDGES", "INVERTED", "OFF")) assertEquals(TapZones.valueOf(name), TapZonesPref.decode(name))
        assertEquals(TapZones.EDGES, TapZonesPref.default)
        for (z in TapZones.entries) assertEquals(z, TapZonesPref.decode(TapZonesPref.encode(z)))
    }

    @Test fun theZonesHintIsShownOncePerDevice() {
        assertEquals(PrefScope.DEVICE, TapZonesSeenPref.scope)
        assertTrue(TapZonesSeenPref.key.startsWith(DEVICE_PREFIX))
        assertEquals(false, TapZonesSeenPref.default)
    }
}
