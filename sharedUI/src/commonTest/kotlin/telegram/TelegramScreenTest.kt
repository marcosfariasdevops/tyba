package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.FAKE_TELEGRAM_CODE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.FakeTelegram
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramPicksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramRefusal
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_audience_adult
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_choose
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_ended
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_hash_wrong
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_code
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_sign_out
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** The connection and the channel picker as a person goes through them (docs/telegram.md). */
@OptIn(ExperimentalTestApi::class)
class TelegramScreenTest : UiTest() {
    private fun str(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.waitForTag(tag: String) = waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.press(tag: String) = onNodeWithTag(tag).performScrollTo().performClick()

    @Test fun aPhoneConnectsFromTheKeyToTheChannels() = runComposeUiTest(411, 891) {
        val server = fakeTelegram()
        val graph = telegramGraph(server)
        var picking by mutableStateOf(false)
        setContent { TestHost(graph, shell = testShell()) { if (picking) TelegramChannelsScreen({ picking = false }) else TelegramScreen({}, { picking = true }) } }
        waitForTag("telegram-key-id")
        onNodeWithTag("telegram-key-save").assertIsNotEnabled()
        onNodeWithTag("telegram-key-id").performTextInput(API_ID)
        onNodeWithTag("telegram-key-hash").performTextInput("not a hash")
        press("telegram-key-save")
        onNodeWithText(str(Res.string.telegram_key_hash_wrong)).assertExists()
        onNodeWithTag("telegram-key-hash").performTextReplacement(API_HASH)
        press("telegram-key-save")

        waitForTag("telegram-country")
        press("telegram-country")
        onNodeWithTag("telegram-country-search").performTextInput("+55")
        onNodeWithTag("telegram-country-BR").performClick()
        onNodeWithTag("telegram-send-code").assertIsNotEnabled()
        onNodeWithTag("telegram-phone").performTextInput("11900000000")
        onNodeWithTag("telegram-send-code").assertIsEnabled()
        press("telegram-send-code")

        waitForTag("telegram-code")
        onNodeWithText("+5511900000000", substring = true).assertExists()
        onNodeWithTag("telegram-code").performTextInput("00000")
        press("telegram-code-check")
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(str(Res.string.telegram_refused_code))).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("telegram-code").performTextReplacement(FAKE_TELEGRAM_CODE)
        press("telegram-code-check")

        waitForTag("telegram-account")
        onNodeWithText(str(Res.string.telegram_choose)).performClick()
        waitForTag("telegram-channel-${bakeryChannel.id}")
        onNodeWithTag("telegram-channels-search").performTextInput("bak")
        onNodeWithTag("telegram-channel-${fogChannel.id}").assertDoesNotExist()
        onNodeWithText(bakeryChannel.title).performClick()
        waitForTag("telegram-audience-${bakeryChannel.id}")
        onNodeWithTag("telegram-audience-${bakeryChannel.id}").performClick()
        onNodeWithText(str(Res.string.telegram_audience_adult)).performClick()
        waitUntil(timeoutMillis = 10_000) { runBlocking { graph.prefs.prefValue(TelegramPicksPref) }?.channels?.singleOrNull()?.audience == Audience.ADULT }
        onNodeWithTag("telegram-series-${bakeryChannel.id}").assertIsSelected().performClick()
        waitUntil(timeoutMillis = 10_000) { runBlocking { graph.prefs.prefValue(TelegramPicksPref) }?.channels?.singleOrNull()?.series == false }
        onNodeWithTag("telegram-series-${bakeryChannel.id}").assertIsNotSelected()
    }

    @Test fun aWidePageBeginsWithTheQrCode() = runComposeUiTest(1300, 900) {
        val server = fakeTelegram()
        val graph = telegramGraph(server)
        runBlocking { graph.prefs.set(TelegramKeyPref, testTelegramKey) }
        setContent { TestHost(graph, shell = testShell(rail = true, large = true)) { TelegramScreen({}, {}) } }
        waitForTag("telegram-qr")
        server.openQrCode()
        waitForTag("telegram-account")
        onNodeWithTag("telegram-sign-out").performClick()
        onNode(hasText(str(Res.string.telegram_sign_out)) and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        waitForTag("telegram-phone")
        assertEquals(false, server.sessionOpen)
    }

    /** The wide page with a key stored, while Telegram refuses with [refusal]. */
    private fun ComposeUiTest.widePage(server: FakeTelegram, refusal: TelegramRefusal? = null) {
        val graph = telegramGraph(server)
        runBlocking { graph.prefs.set(TelegramKeyPref, testTelegramKey) }
        server.refusal = refusal
        setContent { TestHost(graph, shell = testShell(rail = true, large = true)) { TelegramScreen({}, {}) } }
    }

    @Test fun steppingBackFromARefusedKeyOffersTheQrCodeAgain() = runComposeUiTest(1300, 900) {
        val server = fakeTelegram()
        widePage(server, TelegramRefusal.Key)
        waitForTag("telegram-key-save")
        server.refusal = null
        onNodeWithContentDescription(str(CoreRes.string.nav_back)).performClick()
        waitForTag("telegram-qr-again")
        onNodeWithTag("telegram-qr-again").performClick()
        waitForTag("telegram-qr")
    }

    @Test fun aWaitThatEndsOffersTheQrCodeAgain() = runComposeUiTest(1300, 900) {
        widePage(fakeTelegram(), TelegramRefusal.TooMany(1.seconds))
        waitForTag("telegram-qr-again")
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasTestTag("telegram-qr-again") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aSessionEndedElsewhereSaysSoAndOffersTheQrCode() = runComposeUiTest(1300, 900) {
        val server = fakeTelegram()
        widePage(server)
        waitForTag("telegram-qr")
        server.openQrCode()
        waitForTag("telegram-account")
        server.endSession()
        waitForTag("telegram-qr-again")
        onNodeWithText(str(Res.string.telegram_ended)).assertExists()
    }

    @Test fun aSystemWithoutTelegramSaysSo() = runComposeUiTest {
        setContent { TestHost(testGraph(), shell = testShell()) { TelegramScreen({}, {}) } }
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(str(Res.string.telegram_unavailable))).fetchSemanticsNodes().isNotEmpty() }
    }
}
