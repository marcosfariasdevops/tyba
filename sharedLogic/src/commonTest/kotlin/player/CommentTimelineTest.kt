package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
