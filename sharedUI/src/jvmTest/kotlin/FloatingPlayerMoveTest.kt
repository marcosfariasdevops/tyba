package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchorPref
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class FloatingPlayerMoveTest {
    @Test fun aScreenReaderActionMovesTheCardAndRemembersIt() = runComposeUiTest {
        val library = testLibrary()
        setContent {
            TestHost(library) {
                val player = LocalPlayerUi.current
                DisposableEffect(Unit) {
                    player.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u"))
                    onDispose {}
                }
                FloatingPlayer(player, Modifier)
            }
        }
        waitForIdle()
        val card = onNode(SemanticsMatcher("has move actions") { it.config.getOrNull(SemanticsActions.CustomActions)?.size == MiniPlayerAnchor.entries.size })
        val actions = card.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        runOnUiThread { actions[0].action() }
        // why: the pref is written off the UI thread, so it can land after the action returns
        waitUntil(timeoutMillis = 15_000) { runBlocking { library.prefValue(MiniPlayerAnchorPref) } == MiniPlayerAnchor.TOP_LEFT }
        assertEquals(MiniPlayerAnchor.TOP_LEFT, runBlocking { library.prefValue(MiniPlayerAnchorPref) })
    }
}
