package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchor
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class FloatingPlayerMoveTest {
    @Test fun aScreenReaderActionMovesTheCardToItsAnchor() = runComposeUiTest {
        val library = testLibrary()
        var moved: MiniPlayerAnchor? = null
        setContent {
            TestHost(library) {
                val player = LocalPlayerUi.current
                DisposableEffect(Unit) {
                    player.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u"))
                    onDispose {}
                }
                FloatingPlayer(player, MiniPlayerAnchor.BOTTOM_RIGHT, { moved = it }, Modifier)
            }
        }
        waitForIdle()
        val card = onNode(SemanticsMatcher("has move actions") { it.config.getOrNull(SemanticsActions.CustomActions)?.size == MiniPlayerAnchor.entries.size })
        val actions = card.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        runOnUiThread { actions[0].action() }
        assertEquals(MiniPlayerAnchor.TOP_LEFT, moved)
    }
}
