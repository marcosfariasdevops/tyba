package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LegacyScoreScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScaleTypes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.scoreScalePref
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ScoreScaleTest {
    private suspend fun TestGraph.scales() = ScoreScaleTypes.associateWith { prefs.prefValue(scoreScalePref(it)) }

    @Test fun defaultsPerType() {
        for (t in listOf(ContentType.VIDEO, ContentType.LIVE, ContentType.PODCAST, ContentType.MUSIC)) assertEquals(ScoreScale.POINT_10, scoreScalePref(t).default, t.name)
        assertEquals(ScoreScale.STARS_5, scoreScalePref(ContentType.COMIC).default)
    }

    @Test fun liveSharesTheVideoScale() {
        assertEquals(scoreScalePref(ContentType.VIDEO).key, scoreScalePref(ContentType.LIVE).key)
    }

    @Test fun keysAreDistinctPerKind() {
        val keys = ScoreScaleTypes.map { scoreScalePref(it).key } + LegacyScoreScalePref.key
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test fun anOldGlobalScaleSeedsEveryTypeOnce() = runBlocking {
        val l = testGraph()
        l.prefs.set(LegacyScoreScalePref, ScoreScale.POINT_100)
        l.tracking.seedScoreScales()
        assertEquals(ScoreScaleTypes.associateWith { ScoreScale.POINT_100 }, l.scales())
        assertNull(l.db.settings().get(LegacyScoreScalePref.key))
        l.prefs.set(scoreScalePref(ContentType.MUSIC), ScoreScale.FACES_3)
        l.tracking.seedScoreScales()
        assertEquals(ScoreScale.FACES_3, l.prefs.prefValue(scoreScalePref(ContentType.MUSIC)))
    }

    @Test fun aTypeWithItsOwnScaleKeepsIt() = runBlocking {
        val l = testGraph()
        l.prefs.set(scoreScalePref(ContentType.COMIC), ScoreScale.FACES_3)
        l.prefs.set(LegacyScoreScalePref, ScoreScale.POINT_100)
        l.tracking.seedScoreScales()
        val s = l.scales()
        assertEquals(ScoreScale.FACES_3, s.getValue(ContentType.COMIC))
        assertEquals(ScoreScale.POINT_100, s.getValue(ContentType.VIDEO))
        assertEquals(ScoreScale.POINT_100, s.getValue(ContentType.PODCAST))
        assertEquals(ScoreScale.POINT_100, s.getValue(ContentType.MUSIC))
    }

    @Test fun noOldScaleNoChange() = runBlocking {
        val l = testGraph()
        l.tracking.seedScoreScales()
        assertEquals(ScoreScaleTypes.associateWith { scoreScalePref(it).default }, l.scales())
    }

    @Test fun starsHaveFiveSteps() {
        assertEquals(listOf(20, 40, 60, 80, 100), ScoreScale.STARS_5.steps)
        assertEquals(80, ScoreScale.STARS_5.snap(75))
    }
}
