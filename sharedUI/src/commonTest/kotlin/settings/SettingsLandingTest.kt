package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupFolderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetworkPolicyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncWifiNetworksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.localNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HoldLanding
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberLanding
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.BackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.LocalBackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A search hit lands on the row of its setting (docs/ui.md): each setting has a place on its page that takes the hit. */
@OptIn(ExperimentalTestApi::class)
class SettingsLandingTest : UiTest() {
    private val focus = SettingFocus()
    private var section by mutableStateOf<SettingsSection?>(null)

    /** Opens Settings over [graph]; [updates] takes the place of the Smart updates rows. */
    private fun ComposeUiTest.open(desktop: Boolean, graph: TestGraph = testGraph(), reach: BackgroundReach? = null, updates: (@Composable () -> Unit)? = null) {
        val shell = testShell(rail = true, large = true)
        setContent {
            TestHost(graph, shell = shell, desktop = desktop) {
                CompositionLocalProvider(LocalBackgroundReach provides reach) {
                    val app = rememberSettingsSlots(lock = null, onJoinWatch = {})
                    val slots = if (updates == null) app else remember(app) { app.withUpdates(updates) }
                    SettingsScreen(section, { section = it }, null, slots = slots, focus = focus)
                }
            }
        }
        waitForIdle()
    }

    private fun SettingsSlots.withUpdates(rows: @Composable () -> Unit) = SettingsSlots(
        readAbout = readAbout,
        onShowIntroduction = onShowIntroduction,
        readerDefaults = readerDefaults,
        sources = sources,
        devices = devices,
        lockRows = lockRows,
        mihonImport = mihonImport,
        mihonNotImported = mihonNotImported,
        comicListName = comicListName,
        historyRows = historyRows,
        historySourcesPage = historySourcesPage,
        notifications = notifications,
        smartUpdates = { _, _ -> rows() },
        autoload = autoload,
    )

    private fun ComposeUiTest.hit(setting: Setting) {
        runOnIdle {
            focus.seek(setting)
            section = setting.section
        }
        waitForIdle()
    }

    // why: these name a page of the extensions feature, which opens at its top, so nothing on it is theirs to land on
    private val pages = setOf(Setting.extInstalledTitle, Setting.sourceOrderTitle, Setting.extReposTitle, Setting.extAddTitle)

    private fun everyHitLands(desktop: Boolean) = runComposeUiTest(1300, 2400) {
        open(desktop)
        val passed = Setting.all.filter { it.shownOn(desktop) }.filter {
            hit(it)
            focus.landed !== it
        }
        // why: what runs the test decides whether these two show (SettingsInventoryTest); a device's name is not asked in a row of its own, but its button always shows
        val either = setOf(Setting.bookHyphenation, Setting.a11yCcScope)
        // why: the AI limits are on a page of the AI page, which a hit opens
        val opened = setOf(Setting.devicesName, Setting.aiDailyLimit, Setting.aiMaxLength, Setting.aiMetered)
        val expected = (conditionalSettings + pages - opened - either).filter { it.shownOn(desktop) }
        assertEquals(expected.map { it.id }.sorted(), (passed - either).map { it.id }.sorted())
    }

    @Test fun everyHitLandsOnTheDesktop() = everyHitLands(desktop = true)

    @Test fun everyHitLandsOnAndroid() = everyHitLands(desktop = false)

    @Test fun aHitOnARowThatDoesNotShowLandsOnTheSettingThatShowsIt() = runComposeUiTest(1300, 900) {
        open(desktop = true)
        hit(Setting.netDohUrl)
        waitFor { focus.landed === Setting.netDoh }
        waitFor { focus.target == null }
    }

    @Test fun aHitWithNothingToLandOnIsDropped() = runComposeUiTest(1300, 900) {
        open(desktop = true)
        hit(Setting.hiddenChannelsTitle)
        waitFor { focus.target == null }
        assertNull(focus.landed)
        assertNull(focus.section)
    }

    @Test fun leavingTheSectionDropsTheHit() = runComposeUiTest(1300, 900) {
        open(desktop = true)
        hit(Setting.hiddenChannelsTitle)
        runOnIdle { section = SettingsSection.ABOUT }
        waitForIdle()
        assertNull(focus.target)
    }

    private class Reach : BackgroundReach {
        override val batteryExempt = MutableStateFlow(true)
        override val wifiNameAllowed = MutableStateFlow(true)
        override fun requestBatteryExemption() = Unit
        override fun requestWifiName() = Unit
    }

    // why: the state each of these rows waits for: sync on and listening, a folder for the automatic backups, a hidden channel, a list of Wi-Fi networks, AI on with a provider
    @Test fun aRowThatShowsOnlyInSomeStateTakesTheHitInIt() = runComposeUiTest(1300, 2400) {
        val graph = testGraph()
        try {
            runBlocking {
                graph.prefs.set(AiEnabledPref, true)
                graph.get<TranslationProviders>().save(ProviderDraft(name = "Home", baseUrl = "http://127.0.0.1:11434/v1", model = "m1"))
                graph.prefs.set(SyncOnPref, true)
                graph.prefs.set(AutoBackupFolderPref, "/backups")
                graph.prefs.set(HiddenChannelsPref, listOf(HiddenChannel("src", "noisy", "Noisy")))
                graph.prefs.set(SyncNetworkPolicyPref, SyncNetworkPolicy.WIFI_LIST)
                graph.prefs.set(SyncWifiNetworksPref, listOf("Home"))
                graph.deviceSync.start()
            }
            open(desktop = false, graph = graph, reach = Reach())
            val rows = listOf(
                Setting.devicesName, Setting.devicesSync, Setting.devicesPair, Setting.syncNow, Setting.syncPause, Setting.devicesCheck,
                Setting.devicesNetworkWifi, Setting.devicesNetworkAdd, Setting.devicesNetworkVpn, Setting.dataAutoInterval, Setting.dataAutoKeep, Setting.hiddenChannelsTitle,
                Setting.aiTitles, Setting.aiDescriptions, Setting.aiComments, Setting.aiSubtitles,
            )
            // why: a machine with no network but loopback has no address to show
            val addresses = if (localNetwork().any { ':' !in it.address }) listOf(Setting.devicesAddresses) else emptyList()
            val passed = (rows + addresses).filter {
                hit(it)
                focus.landed !== it
            }
            assertEquals(emptyList(), passed.map { it.id })
        } finally {
            runBlocking { graph.deviceSync.stop() }
        }
    }

    @Test fun aHitWaitsForARowItsPageLoadsLate() = runComposeUiTest(1300, 900) {
        var loaded by mutableStateOf(false)
        open(desktop = true) {
            HoldLanding(!loaded)
            if (loaded) SettingRow(Setting.updatesSmart)
        }
        hit(Setting.updatesSmart)
        mainClock.advanceTimeBy(6_000)
        assertNull(focus.landed)
        assertEquals(Setting.updatesSmart.id, focus.target?.id)
        runOnIdle { loaded = true }
        waitFor { focus.landed === Setting.updatesSmart }
    }

    // why: the person went on without it, so the row may not scroll the page or take the focus from under their hands
    private fun endsTheWait(input: SemanticsNodeInteraction.() -> Unit) = runComposeUiTest(1300, 900) {
        var loaded by mutableStateOf(false)
        val keyboard = FocusRequester()
        var focused by mutableStateOf(false)
        open(desktop = true) {
            HoldLanding(!loaded)
            // why: a key goes to what has the focus, and a focus target takes it in touch mode too
            Box(Modifier.size(10.dp).focusRequester(keyboard).onFocusChanged { focused = it.isFocused }.focusTarget())
            if (loaded) SettingRow(Setting.updatesSmart)
        }
        hit(Setting.updatesSmart)
        // why: the hit opens the page, so only then is there something on it to focus
        runOnIdle { keyboard.requestFocus() }
        waitForIdle()
        assertTrue(focused)
        assertEquals(Setting.updatesSmart.id, focus.target?.id)
        onNodeWithTag("settings-detail-pane").input()
        waitForIdle()
        assertNull(focus.target)
        runOnIdle { loaded = true }
        waitForIdle()
        assertNull(focus.landed)
    }

    @Test fun aTouchEndsTheWaitForARow() = endsTheWait {
        performTouchInput {
            down(Offset(1f, 1f))
            up()
        }
    }

    @Test fun aKeyEndsTheWaitForARow() = endsTheWait { performKeyInput { pressKey(Key.M) } }

    @Test fun theMouseWheelEndsTheWaitForARow() = endsTheWait {
        performMouseInput {
            moveTo(Offset(1f, 1f))
            scroll(1f)
        }
    }

    @Test fun aHitOnAPageThatNeverLoadsIsDroppedInTheEnd() = runComposeUiTest(1300, 900) {
        open(desktop = true) { HoldLanding(true) }
        hit(Setting.updatesSmart)
        mainClock.advanceTimeBy(30_000)
        waitFor { focus.target == null }
        assertNull(focus.landed)
    }

    // why: a note takes no keyboard focus, and touch mode gives none to any row, so a screen reader would hear nothing
    @Test fun aHitThatTakesNoFocusSaysItsTitle() = runComposeUiTest(1300, 900) {
        open(desktop = true)
        hit(Setting.hiddenWordsTitle)
        val said = hasTestTag("landing-announcement") and hasContentDescription(runBlocking { getString(Setting.hiddenWordsTitle.title) })
        waitUntil(timeoutMillis = 10_000) { onAllNodes(said).fetchSemanticsNodes().isNotEmpty() }
        waitUntil(timeoutMillis = 10_000) { onAllNodes(said).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun aRowLeftInTheMiddleOfItsFlashKeepsNoTint() = runComposeUiTest {
        val left = SettingFocus()
        var tint by mutableFloatStateOf(0f)
        setContent {
            CompositionLocalProvider(LocalSettingFocus provides left) {
                val landing = rememberLanding(Setting.aboutLicense)
                Box(landing.modifier.size(10.dp))
                val now = landing.tint
                SideEffect { tint = now }
            }
        }
        runOnIdle { left.seek(Setting.aboutLicense) }
        waitFor { tint > 0f }
        runOnIdle { left.seek(Setting.aboutSource) }
        waitForIdle()
        assertEquals(0f, tint)
    }
}
