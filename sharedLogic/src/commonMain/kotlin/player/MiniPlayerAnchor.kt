package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enumPref

/** Where the floating mini-player rests: left or right, at the top, middle or bottom of the content area. */
public enum class MiniPlayerAnchor(public val left: Boolean, public val row: Int) {
    TOP_LEFT(true, 0),
    TOP_RIGHT(false, 0),
    MIDDLE_LEFT(true, 1),
    MIDDLE_RIGHT(false, 1),
    BOTTOM_LEFT(true, 2),
    BOTTOM_RIGHT(false, 2);

    public val bottom: Boolean get() = row == 2
}

// why: the `device.` prefix keeps it out of backups, because the corner suits this screen
public const val MINI_PLAYER_ANCHOR_SETTING: String = "device.player.anchor"

public val MiniPlayerAnchorPref: Pref<MiniPlayerAnchor> = enumPref(MINI_PLAYER_ANCHOR_SETTING, PrefScope.DEVICE, MiniPlayerAnchor.BOTTOM_RIGHT)

/** Top-left corner of a card, in pixels of the content area. */
public data class MiniPlayerSpot(val x: Int, val y: Int)

/** The content area the card moves in and the card's size. [topInset] is the app bar the top anchors stay below; [margin] is the gap to every edge. */
public data class MiniPlayerArea(
    val width: Int,
    val height: Int,
    val cardWidth: Int,
    val cardHeight: Int,
    val margin: Int,
    val topInset: Int,
)

public fun MiniPlayerArea.spot(a: MiniPlayerAnchor): MiniPlayerSpot {
    val left = margin
    val right = (width - cardWidth - margin).coerceAtLeast(left)
    val top = topInset + margin
    val bottom = (height - cardHeight - margin).coerceAtLeast(top)
    return MiniPlayerSpot(
        if (a.left) left else right,
        when (a.row) {
            0 -> top
            1 -> (top + bottom) / 2
            else -> bottom
        },
    )
}

/** The anchor whose spot is closest to where the card was let go. */
public fun MiniPlayerArea.nearest(x: Float, y: Float): MiniPlayerAnchor =
    MiniPlayerAnchor.entries.minBy { a ->
        val s = spot(a)
        val dx = s.x - x
        val dy = s.y - y
        dx * dx + dy * dy
    }

/** How far the bottom-centred snackbar of [snackbarWidth] must rise to clear a card resting at [a]; 0 when they do not overlap. */
public fun MiniPlayerArea.snackbarLift(a: MiniPlayerAnchor, snackbarWidth: Int): Int {
    if (!a.bottom) return 0
    val s = spot(a)
    val snackLeft = (width - snackbarWidth) / 2
    val overlaps = s.x < snackLeft + snackbarWidth && s.x + cardWidth > snackLeft
    return if (overlaps) height - s.y else 0
}
