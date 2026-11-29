package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommentTimelineTest {
    private fun c(id: String, text: String, likes: Long? = null) = Comment(id, text, likes = likes)

    @Test fun timestampsFollowTheLinkRules() {
        val text = "Intro 0:45, best part 12:03 and 1:02:05; not 16:9, 3:7 or https://a.test/t=1:23"
        assertEquals(listOf(45L, 723L, 3725L), timestampsIn(text).map { it.seconds })
        assertEquals(listOf(45L, 723L), commentTimes("0:45 and 12:03 and 0:45 again"))
    }

    @Test fun minutesMayHaveThreeDigits() {
        assertEquals(listOf(6330L), commentTimes("at 105:30"))
    }

    @Test fun threeTimestampLinesAreChapters() {
        val text = """
            Timeline:
            0:00 - Intro
            1:30 | Setup
            [12:05] The big one
        """.trimIndent()
        assertEquals(listOf(Chapter("Intro", 0.0), Chapter("Setup", 90.0), Chapter("The big one", 725.0)), chaptersInComment(text))
    }

    @Test fun chaptersAreSortedAndOnePerTime() {
        val text = "5:00 Last\n0:00 First\n5:00 Again\n2:00 Middle"
        assertEquals(listOf("First", "Middle", "Last"), chaptersInComment(text)?.map { it.title })
    }

    @Test fun aBlankTitleStaysBlankForTheUiToNumber() {
        assertEquals(listOf("", "B", ""), chaptersInComment("0:00\n1:00 - B\n2:00 >")?.map { it.title })
    }

    @Test fun fewerThanThreeLinesIsNotAChapterList() {
        assertNull(chaptersInComment("0:00 Intro\n1:00 Next"))
        assertNull(chaptersInComment("0:00 Intro\n1:00 Next\nno time here"))
        assertNull(chaptersInComment("0:00 Intro 1:00 Next 2:00 Last"))
    }

    @Test fun heatCountsCommentsPerBin() {
        val heat = commentHeat(listOf(c("a", "lol 0:00"), c("b", "same 0:00"), c("c", "0:50 and 1:40")), 100_000, 11)
        assertContentEquals(floatArrayOf(2f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f), heat)
    }

    @Test fun heatLeavesChapterListsAndTimesPastTheEndOut() {
        val list = c("l", "0:10 a\n0:20 b\n0:30 c")
        val three = c("t", "0:10 0:20 0:30")
        val past = c("p", "2:00 and 0:50")
        val heat = commentHeat(listOf(list, three, past), 100_000, 11)
        assertEquals(1f, heat.sum())
        assertEquals(1f, heat[5])
    }

    @Test fun aCommentNamingATimeTwiceCountsOnce() {
        assertEquals(1f, commentHeat(listOf(c("a", "0:10 yes 0:10")), 100_000, 11).sum())
    }

    @Test fun heatOfNothingIsFlat() {
        assertEquals(0f, commentHeat(emptyList(), 100_000, 8).sum())
        assertEquals(0, commentHeat(listOf(c("a", "0:10")), 0, 8).sum().toInt())
    }

    private fun peaks(a: FloatArray) = a.indices.count { i -> a[i] > 0f && a[i] > a.getOrElse(i - 1) { 0f } && a[i] >= a.getOrElse(i + 1) { 0f } }

    @Test fun aSingleSpikeBecomesOneWideHump() {
        val s = smoothHeat(FloatArray(160).also { it[80] = 1f }, 3f)
        assertEquals(160, s.size)
        assertEquals(80, s.indices.maxByOrNull { s[it] })
        for (k in 1..6) {
            assertTrue(s[80 + k] > 0f && s[80 + k] < s[80 + k - 1])
            assertTrue(s[80 - k] > 0f && s[80 - k] < s[80 - k + 1])
        }
        assertEquals(1, peaks(s))
    }

    @Test fun twoCloseCommentsMergeIntoOneHump() {
        val s = smoothHeat(
            FloatArray(160).also {
                it[78] = 1f
                it[82] = 1f
            },
            3f,
        )
        assertEquals(1, peaks(s))
        assertEquals(80, s.indices.maxByOrNull { s[it] })
    }

    @Test fun fewCommentsDrawNoCurve() {
        assertNull(heatCurve(listOf(c("a", "0:10"), c("b", "0:20")), 100_000, 160))
        assertEquals(160, heatCurve(listOf(c("a", "0:10"), c("b", "0:20"), c("c", "0:30")), 100_000, 160)?.size)
        assertNull(heatCurve(listOf(c("a", "0:10"), c("b", "0:20"), c("l", "0:10 a\n0:20 b\n0:30 c")), 100_000, 160))
    }

    @Test fun theCurveScalesWithTheBar() {
        val curve = heatCurve(listOf(c("a", "0:50"), c("b", "0:50"), c("c", "0:50")), 100_000, 160)!!
        val peak = curve.max()
        assertTrue(curve.count { it >= peak / 2 } >= 7)
    }

    @Test fun momentsGroupBySlotAtTheMostNamedTime() {
        val comments = listOf(c("a", "1:00", likes = 5), c("b", "1:01", likes = 50), c("c", "1:00 wow", likes = 1), c("d", "9:00"))
        val moments = commentMoments(comments, 600_000, 10)
        assertEquals(listOf(60_000L, 540_000L), moments.map { it.ms })
        assertEquals(listOf("b", "a", "c"), moments[0].comments.map { it.id })
    }

    @Test fun momentsSkipChapterListsAndTimesPastTheEnd() {
        val moments = commentMoments(listOf(c("l", "0:10 a\n0:20 b\n0:30 c"), c("p", "20:00"), c("ok", "0:05")), 600_000, 10)
        assertEquals(listOf("ok"), moments.single().comments.map { it.id })
    }
}
