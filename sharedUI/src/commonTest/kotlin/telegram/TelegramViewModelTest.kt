package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.FAKE_TELEGRAM_CODE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramPick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramRefusal
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** The Telegram page's ViewModels over the app's own layer and a Telegram for tests. */
@OptIn(ExperimentalCoroutinesApi::class)
class TelegramViewModelTest {
    private val server = fakeTelegram()
    private val vault = FakeSecretVault()
    private val graph = telegramGraph(server, secretVault = vault)
    private var now = 0L
    private val main = UnconfinedTestDispatcher()

    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(main)

    // why: a ViewModel's work outlives its test otherwise and reaches for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private fun viewModel() = TelegramViewModel(graph.get(), graph.prefs) { now }.also { made += it }

    private fun channelsViewModel() = TelegramChannelsViewModel(graph.get()).also { made += it }

    // why: the state is only live while something collects it; the answers come from the database on other threads, so the wait is real time
    private fun <S> StateFlow<S>.whileCollected(block: suspend () -> Unit): Unit = runBlocking {
        val collector = launch { collect {} }
        try {
            withTimeout(15_000) { block() }
        } finally {
            collector.cancelAndJoin()
        }
    }

    private suspend inline fun <reified P : TelegramPage> TelegramViewModel.at(): P = assertIs<P>(uiState.first { it.page is P && !it.busy }.page)

    private suspend fun TelegramViewModel.toTheCode(): TelegramPage.Code {
        at<TelegramPage.Connect>()
        events.onWay(SignInWay.PHONE)
        form.region = "BR"
        form.phone = "11900000000"
        events.onSendNumber()
        return at()
    }

    private suspend fun TelegramViewModel.signIn() {
        graph.prefs.set(TelegramKeyPref, testTelegramKey)
        toTheCode()
        form.code = FAKE_TELEGRAM_CODE
        events.onCheckCode()
        at<TelegramPage.Account>()
    }

    @Test fun asksForTheKeyFirstAndSaysWhatIsWrongWithIt() = viewModel().run {
        uiState.whileCollected {
            assertEquals(TelegramPage.Key(stored = false, signedIn = false), at())
            form.keyId = "abc"
            form.keyHash = API_HASH
            events.onSaveKey()
            assertTrue(form.keyChecked)
            assertNull(graph.prefs.prefValue(TelegramKeyPref))
            form.keyId = API_ID
            events.onSaveKey()
            at<TelegramPage.Connect>()
            assertEquals(testTelegramKey, graph.prefs.prefValue(TelegramKeyPref))
        }
    }

    @Test fun signsInByPhoneWithAPassword() = viewModel().run {
        server.password = "horse"
        uiState.whileCollected {
            graph.prefs.set(TelegramKeyPref, testTelegramKey)
            toTheCode()
            form.code = "00000"
            events.onCheckCode()
            uiState.first { it.refusal == TelegramRefusal.Code }
            events.onEdit()
            assertNull(uiState.first { it.refusal == null }.refusal)
            form.code = FAKE_TELEGRAM_CODE
            events.onCheckCode()
            assertEquals("the usual", at<TelegramPage.Password>().hint)
            form.password = "horse"
            events.onCheckPassword()
            assertEquals(TelegramPage.Account("Ana", 0, 12_345), at())
            assertEquals("", form.password, "nothing typed is kept")
        }
    }

    @Test fun signsInWithAQrCode() = viewModel().run {
        uiState.whileCollected {
            graph.prefs.set(TelegramKeyPref, testTelegramKey)
            at<TelegramPage.Connect>()
            events.onWay(SignInWay.QR_CODE)
            assertNotNull(assertIs<TelegramPage.Connect>(uiState.first { (it.page as? TelegramPage.Connect)?.link != null }.page).link)
            server.openQrCode()
            at<TelegramPage.Account>()
        }
    }

    @Test fun comingBackToTheQrCodeKeepsTheOneShown() = viewModel().run {
        uiState.whileCollected {
            graph.prefs.set(TelegramKeyPref, testTelegramKey)
            at<TelegramPage.Connect>()
            events.onWay(SignInWay.QR_CODE)
            uiState.first { (it.page as? TelegramPage.Connect)?.link != null && !it.busy }
            events.onWay(SignInWay.PHONE)
            server.refusal = TelegramRefusal.Other
            events.onWay(SignInWay.QR_CODE)
            val back = uiState.first { it.way == SignInWay.QR_CODE && !it.busy }
            assertNull(back.refusal)
            assertNotNull(assertIs<TelegramPage.Connect>(back.page).link)
        }
    }

    @Test fun steppingBackFromTheCodeGivesTheSignInUp() = viewModel().run {
        uiState.whileCollected {
            graph.prefs.set(TelegramKeyPref, testTelegramKey)
            toTheCode()
            events.onStepBack()
            at<TelegramPage.Connect>()
            assertEquals(SignInWay.PHONE, uiState.value.way)
            assertEquals("11900000000", form.phone, "the number is there to correct")
            toTheCode()
        }
    }

    @Test fun aKeyTelegramRefusesComesBackToItsForm() = viewModel().run {
        uiState.whileCollected {
            graph.prefs.set(TelegramKeyPref, testTelegramKey)
            at<TelegramPage.Connect>()
            server.refusal = TelegramRefusal.Key
            events.onWay(SignInWay.QR_CODE)
            assertEquals(TelegramPage.Key(stored = true, signedIn = false), at())
            assertEquals(TelegramRefusal.Key, uiState.value.refusal)
        }
    }

    @Test fun tooManyTriesHoldTheNextOneUntilTheWaitIsOver() = viewModel().run {
        uiState.whileCollected {
            graph.prefs.set(TelegramKeyPref, testTelegramKey)
            toTheCode()
            server.refusal = TelegramRefusal.TooMany(37.seconds)
            events.onSendCodeAgain()
            assertEquals(37, uiState.first { it.waitSeconds != null }.waitSeconds)
            assertFalse(uiState.value.ready)
            events.onEdit()
            assertNotNull(uiState.value.refusal, "typing does not end a wait")
            now = 37_000
            main.scheduler.advanceTimeBy(2.seconds)
            assertTrue(uiState.first { it.waitSeconds == null && !it.busy }.ready)
        }
    }

    @Test fun aKeyTheSecretStoreDoesNotTakeIsSaid() = viewModel().run {
        uiState.whileCollected {
            at<TelegramPage.Key>()
            vault.available = false
            form.keyId = API_ID
            form.keyHash = API_HASH
            events.onSaveKey()
            val after = uiState.first { it.refusal != null && !it.busy }
            assertEquals(TelegramRefusal.SecretStore, after.refusal)
            assertEquals(TelegramPage.Key(stored = false, signedIn = false), after.page)
            assertFalse(after.plainText, "nothing goes in plain text where a store failed")
            vault.available = true
            events.onSaveKey()
            at<TelegramPage.Connect>()
        }
    }

    // why: a value an earlier store sealed makes the whole store read as unavailable, while a new key still goes in plain text
    @Test fun aDeviceWithoutASecretStoreSaysThatTheKeyIsPlainText() {
        val plain = telegramGraph(server)
        runBlocking { plain.db.settings().put(Setting(ProxyPasswordPref.key, "sealed:1:x")) }
        TelegramViewModel(plain.get(), plain.prefs) { now }.also { made += it }.run { uiState.whileCollected { assertTrue(uiState.first { it.page is TelegramPage.Key }.plainText) } }
    }

    @Test fun aSessionTheSecretStoreDoesNotTakeIsEnded() = viewModel().run {
        uiState.whileCollected {
            graph.prefs.set(TelegramKeyPref, testTelegramKey)
            toTheCode()
            vault.available = false
            form.code = FAKE_TELEGRAM_CODE
            events.onCheckCode()
            uiState.first { it.refusal == TelegramRefusal.SecretStore }
            assertFalse(server.sessionOpen)
        }
    }

    @Test fun signingOutUnheardSaysSoAndAsksForNoCode() = viewModel().run {
        uiState.whileCollected {
            signIn()
            server.answers = false
            events.onSignOut()
            // why: the wait for Telegram's answer runs on Main's own clock, and starts once the settings are read on another thread
            while (!uiState.value.untold) {
                main.scheduler.advanceTimeBy(1.seconds)
                delay(10.milliseconds)
            }
            val after = uiState.first { it.untold }
            assertIs<TelegramPage.Connect>(after.page)
            assertEquals(SignInWay.PHONE, after.way)
        }
    }

    @Test fun removingTheKeyAsksForItAgain() = viewModel().run {
        uiState.whileCollected {
            signIn()
            events.onEditKey()
            assertEquals(TelegramPage.Key(stored = true, signedIn = true), at())
            assertEquals(API_ID, form.keyId)
            events.onRemoveKey()
            uiState.first { it.page == TelegramPage.Key(stored = false, signedIn = false) }
            assertFalse(server.sessionOpen)
        }
    }

    @Test fun picksChannelsAndHowTheyAreShown() {
        viewModel().run { uiState.whileCollected { signIn() } }
        channelsViewModel().run {
            uiState.whileCollected {
                val rows = checkNotNull(uiState.first { it.rows != null }.rows)
                assertEquals(listOf(fogChannel.id, bakeryChannel.id), rows.map { it.id })
                assertEquals(1_200, detailsOf(fogChannel.id)?.subscribers)
                assertNull(detailsOf(99))
                choose(rows[1], true)
                assertEquals(TelegramPick(bakeryChannel.id, bakeryChannel.title), uiState.first { it.chosen == 1 }.rows?.get(1)?.pick, "the order holds")
                show(TelegramPick(bakeryChannel.id, bakeryChannel.title, audience = Audience.ADULT))
                uiState.first { it.rows?.get(1)?.pick?.audience == Audience.ADULT }
                load()
                assertEquals(bakeryChannel.id, uiState.first { it.rows?.firstOrNull()?.pick != null }.rows?.first()?.id, "the chosen ones come first in a new list")
                choose(checkNotNull(uiState.value.rows).first(), false)
                uiState.first { it.chosen == 0 && it.rows != null }
            }
        }
    }

    @Test fun aListThatDoesNotLoadCanBeAskedForAgain() {
        viewModel().run { uiState.whileCollected { signIn() } }
        server.refusal = TelegramRefusal.NoAnswer
        channelsViewModel().run {
            uiState.whileCollected {
                uiState.first { it.refusal == TelegramRefusal.NoAnswer }
                server.refusal = null
                load()
                uiState.first { it.rows?.size == 2 }
            }
        }
    }
}
