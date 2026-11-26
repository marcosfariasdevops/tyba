package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatEmote
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatMessage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatPart
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentPosition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DanmakuTest {
    private fun item(id: String, at: Long, w: Float = 100f, pos: CommentPosition = CommentPosition.SCROLL) = DanmakuItem(id, id, at, null, pos, w)
    private fun layout(lanes: Int = 2) = DanmakuLayout(lanes, viewportWidthPx = 1000f)

    @Test fun sameTimeTakesNextLane() {
        val l = layout()
        assertEquals(0, l.place(item("a", 0))?.lane)
        assertEquals(1, l.place(item("b", 0))?.lane)
    }

    @Test fun laneReusedOnceFirstHasEntered() {
        val l = layout(1)
        l.place(item("a", 0))
        assertNull(l.place(item("b", 100)))
        assertEquals(0, l.place(item("c", 2_000))?.lane)
    }

    @Test fun slowItemIsNeverCaughtByFasterOneBehind() {
        val l = layout(2)
        l.place(item("slow", 0, w = 50f))
        // Entered by 1000 ms, but a very wide item is faster and would overtake before the slow one leaves.
        assertEquals(1, l.place(item("wide", 1_000, w = 3_000f))?.lane)
        assertEquals(0, l.place(item("narrow", 1_000, w = 50f))?.lane)
    }

    @Test fun fixedFillFromEdgesAndExpire() {
        val l = layout(3)
        assertEquals(0, l.place(item("t1", 0, pos = CommentPosition.TOP))?.lane)
        assertEquals(1, l.place(item("t2", 0, pos = CommentPosition.TOP))?.lane)
        assertEquals(2, l.place(item("b1", 0, pos = CommentPosition.BOTTOM))?.lane)
        assertNull(l.place(item("b2", 0, pos = CommentPosition.BOTTOM)))
        assertEquals(3, l.visible(3_999).size)
        assertTrue(l.visible(4_000).isEmpty())
    }

    @Test fun droppedWhenAllLanesBusyAndResetEmpties() {
        val l = layout(1)
        assertNotNull(l.place(item("a", 0)))
        assertNull(l.place(item("b", 0)))
        assertEquals(1, l.visible(10).size)
        l.reset()
        assertTrue(l.visible(10).isEmpty())
    }

    @Test fun xOfCrossesViewport() {
        val l = layout()
        val p = l.place(item("a", 0, w = 200f))!!
        assertEquals(1000f, l.xOf(p, 0))
        assertEquals(-200f, l.xOf(p, 8_000))
    }

    @Test fun chatMapsToScrollItem() {
        val m = ChatMessage("1", "bob", "#FF0000", parts = listOf(ChatPart(text = "hi "), ChatPart(emote = ChatEmote("Kappa", "u"))), timeMillis = 5)
        val d = m.toDanmaku(77, 120f)
        assertEquals("hi Kappa", d.text)
        assertEquals(77, d.startMillis)
        assertEquals("#FF0000", d.color)
        assertEquals(CommentPosition.SCROLL, d.position)
    }
}
