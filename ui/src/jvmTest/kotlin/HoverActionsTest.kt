package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.ItemAction
import kotlin.test.Test
import kotlin.test.assertEquals

class HoverActionsTest {
    @Test
    fun keepsOnlyWatchLaterSaveAndQueueInThatOrder() {
        val offers = listOf(
            ItemAction.HideChannel, ItemAction.Queue(false), ItemAction.Builtin(BuiltinPlaylist.LIKED, false),
            ItemAction.SaveToPlaylist, ItemAction.Builtin(BuiltinPlaylist.WATCH_LATER, true), ItemAction.PlayNext,
        )
        assertEquals(
            listOf(ItemAction.Builtin(BuiltinPlaylist.WATCH_LATER, true), ItemAction.SaveToPlaylist, ItemAction.Queue(false)),
            quickActions(offers),
        )
    }

    @Test
    fun skipsWhatIsNotOffered() = assertEquals(listOf(ItemAction.SaveToPlaylist), quickActions(listOf(ItemAction.HideChannel, ItemAction.SaveToPlaylist)))

    @Test
    fun growsAboutAThirdWithinBounds() {
        assertEquals(312.dp, grownWidth(240.dp))
        assertEquals(300.dp, grownWidth(100.dp))
        assertEquals(440.dp, grownWidth(900.dp))
    }

    private fun place(anchor: IntRect) = OnCard().calculatePosition(anchor, IntSize(1000, 800), LayoutDirection.Ltr, IntSize(400, 300))

    @Test
    fun centresOnTheCard() = assertEquals(IntOffset(300, 250), place(IntRect(350, 300, 650, 500)))

    @Test
    fun shiftsInsideTheWindowAtItsEdges() {
        assertEquals(IntOffset(0, 0), place(IntRect(0, 0, 200, 150)))
        assertEquals(IntOffset(600, 500), place(IntRect(800, 650, 1000, 800)))
    }
}
