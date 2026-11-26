package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatMessage
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentPosition

public data class DanmakuItem(val id: String, val text: String, val startMillis: Long, val color: String?, val position: CommentPosition, val widthPx: Float)
public data class PlacedDanmaku(val item: DanmakuItem, val lane: Int)

/**
 * Assigns lanes as items arrive (in start order). SCROLL items cross [viewportWidthPx] right to left in [scrollMillis];
 * a scroll lane is free when its last item has fully entered (tail at least [gapPx] inside the right edge) and will not be caught up before it leaves.
 * TOP fills lanes from the top, BOTTOM from the bottom, each shown for [fixedMillis]. An item with no free lane is dropped (density cap).
 * Scroll and fixed items are separate layers: fixed items only compete with each other.
 */
public class DanmakuLayout(
    public val lanes: Int,
    public val viewportWidthPx: Float,
    public val scrollMillis: Long = 8_000,
    public val fixedMillis: Long = 4_000,
    public val gapPx: Float = 24f,
) {
    private val lastScroll = arrayOfNulls<DanmakuItem>(lanes)
    private val fixedUntil = LongArray(lanes) { Long.MIN_VALUE }
    private val active = ArrayList<PlacedDanmaku>()

    public fun place(item: DanmakuItem): PlacedDanmaku? {
        val lane = when (item.position) {
            CommentPosition.SCROLL -> (0 until lanes).firstOrNull { scrollFree(lastScroll[it], item) }
            CommentPosition.TOP -> (0 until lanes).firstOrNull { fixedUntil[it] <= item.startMillis }
            CommentPosition.BOTTOM -> (lanes - 1 downTo 0).firstOrNull { fixedUntil[it] <= item.startMillis }
        } ?: return null
        if (item.position == CommentPosition.SCROLL) lastScroll[lane] = item else fixedUntil[lane] = item.startMillis + fixedMillis
        return PlacedDanmaku(item, lane).also { active.add(it) }
    }

    private fun scrollFree(last: DanmakuItem?, n: DanmakuItem): Boolean {
        if (last == null) return true
        val total = viewportWidthPx + last.widthPx
        val entered = last.startMillis + scrollMillis * (last.widthPx + gapPx) / total
        if (n.startMillis < entered) return false
        // Linear motion: if the new left edge is still right of the old tail when the old item leaves, it never catches it.
        val newLeftAtOldExit = viewportWidthPx - (last.startMillis + scrollMillis - n.startMillis) * (viewportWidthPx + n.widthPx) / scrollMillis
        return newLeftAtOldExit >= 0f
    }

    private fun endOf(p: PlacedDanmaku) = p.item.startMillis + if (p.item.position == CommentPosition.SCROLL) scrollMillis else fixedMillis

    /** Items on screen at [nowMillis] (call with a non-decreasing clock; older ones are forgotten). */
    public fun visible(nowMillis: Long): List<PlacedDanmaku> {
        active.removeAll { endOf(it) <= nowMillis }
        return active.filter { it.item.startMillis <= nowMillis }
    }

    /** x of a SCROLL item's left edge at [nowMillis]; fixed items are centred by the caller. */
    public fun xOf(p: PlacedDanmaku, nowMillis: Long): Float =
        viewportWidthPx - (nowMillis - p.item.startMillis) * (viewportWidthPx + p.item.widthPx) / scrollMillis

    /** After a seek: forget everything. */
    public fun reset() {
        lastScroll.fill(null)
        fixedUntil.fill(Long.MIN_VALUE)
        active.clear()
    }
}

/** Live chat on the overlay: text parts joined, emotes as their name, shown from [arrivedMillis] as SCROLL in the author's colour. */
public fun ChatMessage.toDanmaku(arrivedMillis: Long, widthPx: Float): DanmakuItem =
    DanmakuItem(id, parts.joinToString("") { it.text ?: it.emote?.name.orEmpty() }, arrivedMillis, color, CommentPosition.SCROLL, widthPx)
