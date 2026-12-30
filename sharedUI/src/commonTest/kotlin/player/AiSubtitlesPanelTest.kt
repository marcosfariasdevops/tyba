package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AiSubtitles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleAppearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.controlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.DeviceNeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DEVICE_PROVIDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelPair
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.KindOfTextScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/player.md, "Subtitles": the ones AI makes in the panel of tracks, and who makes them. */
@OptIn(ExperimentalTestApi::class)
class AiSubtitlesPanelTest : UiTest() {
    private val models = FakeDeviceModels()
    private val offered = AiSubtitles("en", "pt-BR", DEVICE_PROVIDER, "This device")
    private var ai by mutableStateOf<AiSubtitles?>(offered)
    private val picks = mutableListOf<String?>()

    private suspend fun graph(): TestGraph = testGraph().also {
        it.koin.loadModules(
            listOf(
                module {
                    single<DeviceModels> { models }
                    single<DeviceTranslator> { FakeDeviceTranslator() }
                },
            ),
        )
        it.prefs.set(AiEnabledPref, true)
        it.prefs.set(KeptLanguagesPref, "pt")
        it.prefs.set(OtherLanguagesPref, "pt-BR")
        models.arrive(ModelPair("en", "pt"))
        it.get<TranslationProviders>().choose(DEVICE_PROVIDER, listOf(TranslatedField.SUBTITLE), automatic = true)
    }

    private fun ComposeUiTest.show(): TestGraph {
        val graph = runBlocking { graph() }
        val item = PlayItem("s", "v", ContentType.VIDEO, "A video", "u")
        setContent {
            TestHost(graph) {
                CompositionLocalProvider(LocalSubtitleTranslator provides { onDismiss -> KindOfTextScreen(TranslatedField.SUBTITLE, onDismiss) }) {
                    val c = controlState(NowPlaying(item, loading = false, streams = Streams(emptyList())), EngineState(subtitleTracks = listOf(Track("1", null, "en")), selectedSubtitle = "1"), listOf("pt"), ai)
                    val tracks = TrackLists(c, "1", null, onSubtitle = {}, onAiSubtitles = { picks += it }, onAudio = {}, onTranslate = null, onLanguages = {})
                    val style = SubtitleStyle(SubtitleAppearance(), 0, 0L..0L, {}, {}, {})
                    Box(Modifier.fillMaxSize()) { HudPanel(PlayerDrawerTab.TRACKS, HudPanels(tracks, style, 1f, {}, PlayerOptionGroups(emptyList(), emptyList()), null) {}, sheet = false, 1200.dp, 900.dp, 12.dp, 56.dp, {}, {}) }
                }
            }
        }
        waitUntilAtLeastOneExists(hasTestTag("ai-subtitles-with"), 5_000)
        return graph
    }

    private fun ComposeUiTest.row(vararg texts: String) = onNode(texts.fold(isSelectable()) { all, text -> all and hasText(text) })

    @Test fun theRowSaysWhoTranslatesFromWhatAndHowFarItIs() = runComposeUiTest(1300, 900) {
        show()
        row("Portuguese (Brazil)", "This device, from English").assertIsNotSelected()
        row("English", "From your source").assertIsSelected()
        onNodeWithTag("ai-subtitles").performClick()
        assertEquals(listOf<String?>(null), picks)
        ai = offered.copy(status = FieldStatus.RUNNING, selected = true)
        waitForIdle()
        row("Portuguese (Brazil)", "This device, from English · translating").assertIsSelected()
        // the source's own stay in the picture until the first line, yet the pick is made
        row("English").assertIsNotSelected()
        row("Off").assertIsNotSelected()
        ai = offered.copy(status = FieldStatus.RUNNING, selected = true, aheadMillis = 200_000)
        waitForIdle()
        row("This device, from English · 3 min ahead").assertIsSelected()
        ai = offered.copy(status = FieldStatus.DONE, selected = true)
        waitForIdle()
        row("This device, from English").assertIsSelected()
        // nothing to ask for again
        onNodeWithTag("ai-subtitles").performClick()
        assertEquals(1, picks.size)
    }

    @Test fun aFailureSaysWhyAndATapTriesAgain() = runComposeUiTest(1300, 900) {
        ai = offered.copy(status = FieldStatus.FAILED, selected = true, failure = TranslationFailure.DEVICE)
        show()
        waitUntilAtLeastOneExists(hasTestTag("ai-subtitles") and hasText("This device could not translate", substring = true), 5_000)
        onNodeWithTag("ai-subtitles").performClick()
        assertEquals(1, picks.size)
        ai = offered.copy(status = FieldStatus.FAILED, selected = true)
        waitUntilAtLeastOneExists(hasTestTag("ai-subtitles") and hasText("The subtitles of your source could not be read"), 5_000)
    }

    @Test fun aLanguageThatIsNotHereIsAskedForFirst() = runComposeUiTest(1300, 900) {
        ai = offered.copy(from = "ja", need = DeviceNeed.FILES)
        show()
        onNodeWithTag("ai-subtitles").performClick()
        waitUntilAtLeastOneExists(hasText("Download") and hasClickAction(), 5_000)
        assertEquals(emptyList(), picks)
        onNode(hasText("Download") and hasClickAction()).performClick()
        waitForIdle()
        assertEquals(listOf<String?>(null), picks)
        assertEquals(setOf(ModelPair("ja", "pt")), models.downloads.value.keys)
    }

    @Test fun aLanguageThatNobodySaysIsNamed() = runComposeUiTest(1300, 900) {
        ai = offered.copy(from = "und", need = DeviceNeed.LANGUAGE)
        show()
        onNode(hasTestTag("ai-subtitles") and hasText("This device")).performClick()
        waitUntilAtLeastOneExists(hasTestTag("device-language-en"), 5_000)
        onNodeWithTag("device-language-en").performClick()
        waitForIdle()
        assertEquals(listOf<String?>("en"), picks)
    }

    @Test fun whoTranslatesIsChosenFromHere() = runComposeUiTest(1300, 900) {
        val graph = show()
        onNode(hasTestTag("ai-subtitles-with") and hasText("Translate with") and hasText("This device")).performClick()
        waitUntilAtLeastOneExists(hasText("Not tested on this device yet"), 5_000)
        onNodeWithTag("ai-choose-nobody").performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { graph.prefs.prefValue(TranslatedField.SUBTITLE.mode) } == "off" }
        ai = offered.copy(providerId = null, providerName = "")
        waitForIdle()
        onNodeWithTag("ai-subtitles").assertDoesNotExist()
        onNode(hasTestTag("ai-subtitles-with") and hasText("Nobody")).assertExists()
    }
}
