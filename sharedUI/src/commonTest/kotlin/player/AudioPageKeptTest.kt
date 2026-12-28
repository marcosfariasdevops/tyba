package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** docs/player.md, "Audio page": an item whose streams are not known stays on the page of the one before it. Its source answers for "a" and "v" and never does for any other. */
@OptIn(ExperimentalTestApi::class)
class AudioPageKeptTest : UiTest() {
    private lateinit var ui: PlayerUi

    private fun song(id: String) = PlayItem("tunes", id, ContentType.MUSIC, "Song $id", "https://tunes.example.com/$id")

    private fun ComposeUiTest.waitForTag(tag: String) = waitUntil(timeoutMillis = 10_000) { runCatching { onNodeWithTag(tag).assertExists() }.isSuccess }

    private fun player(block: ComposeUiTest.() -> Unit) = runComposeUiTest(1280, 800) {
        val graph = testGraph()
        runBlocking {
            val manifest = """{"id":"tunes","name":"Tunes","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["tunes.example.com"],"capabilities":["detail"]}"""
            val code = """globalThis.extension = {
                async streams(id) {
                    if (id === "a") return {"streams":[{"url":"https://tunes.example.com/a.m4a","kind":"audio-only"}]};
                    if (id === "v") return {"streams":[{"url":"https://tunes.example.com/v.mp4","kind":"progressive"}]};
                    throw new Error("no answer");
                }
            };"""
            graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("tunes.example.com"))
        }
        setContent {
            PlayerTestHost(graph, desktop = true) { player ->
                ui = player
                ExpandedPlayer(player, titleBar = false, together = WatchControls.None)
            }
        }
        runOnIdle { ui.expanded = true }
        block()
    }

    private fun ComposeUiTest.openUnanswered(id: String) {
        runOnIdle { ui.controller.open(song(id)) }
        waitUntil(timeoutMillis = 10_000) { ui.controller.nowPlaying.value?.let { it.item.itemId == id && it.error != null } == true }
        waitForIdle()
    }

    @Test fun aTrackWithNoStreamsYetKeepsTheAudioPage() = player {
        runOnIdle { ui.controller.open(song("a")) }
        waitForTag("audio-transport")
        openUnanswered("b")
        onNodeWithTag("audio-cover").assertExists()
    }

    @Test fun aTrackWithNoStreamsYetKeepsTheVideoPage() = player {
        runOnIdle { ui.controller.open(song("v")) }
        waitForTag("player-video")
        openUnanswered("b")
        onNodeWithTag("audio-cover").assertDoesNotExist()
    }
}
