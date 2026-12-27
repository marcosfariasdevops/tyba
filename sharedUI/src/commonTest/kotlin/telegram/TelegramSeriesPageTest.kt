package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.FAKE_TELEGRAM_CODE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TELEGRAM_SENT_FILE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TELEGRAM_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.Telegram
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramMediaFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramMediaKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramPick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramStep
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.series.testSeriesViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** #1637: the page of a series that was put together from a channel's messages says how far back they were read. */
@OptIn(ExperimentalTestApi::class)
class TelegramSeriesPageTest : UiTest() {
    private fun video(message: Long, name: String) = TelegramMedia(bakeryChannel.id, message, TelegramMediaKind.VIDEO, fileName = name, mimeType = "video/mp4", publishedAtMillis = message * 1_000, files = listOf(TelegramMediaFile(TELEGRAM_SENT_FILE, 100)))

    @Test fun olderEpisodesJoinOnceTheirMessagesAreRead() = runComposeUiTest(420, 1600) {
        val server = fakeTelegram().apply { media = (2L..1_100L).map { video(it, "Clip.mp4") } + video(1_101, "Rye.and.Rain.S01E02.mp4") + video(1, "Rye.and.Rain.S01E01.mp4") }
        val graph = telegramGraph(server)
        val telegram: Telegram = graph.get()
        runBlocking {
            telegram.setKey(testTelegramKey)
            val signIn = async(start = CoroutineStart.UNDISPATCHED) { telegram.signIn() }
            telegram.state.first { it is TelegramState.SigningIn && it.step == TelegramStep.PhoneOrQrCode }
            telegram.sendPhoneNumber("+5511999999999")
            telegram.checkCode(FAKE_TELEGRAM_CODE)
            signIn.await()
            telegram.pick(TelegramPick(bakeryChannel.id, bakeryChannel.title))
        }
        val route = SeriesRoute(TELEGRAM_SOURCE, "${bakeryChannel.id}:video:rye-and-rain")
        val viewModel = testSeriesViewModel(graph, route)
        setContent { TestHost(graph, shell = testShell()) { SeriesScreen(route, {}, onBack = {}, viewModel = remember { viewModel }) } }
        waitUntilAtLeastOneExists(hasTestTag("works-notice"), 10_000)
        waitUntilAtLeastOneExists(hasText("1 episode", substring = true), 10_000)
        onNodeWithTag("works-older").performClick()
        waitUntilDoesNotExist(hasTestTag("works-notice"), 10_000)
        waitUntilAtLeastOneExists(hasText("2 episodes", substring = true), 10_000)
        onNode(hasContentDescription("S01E01", substring = true)).assertExists()
    }
}
