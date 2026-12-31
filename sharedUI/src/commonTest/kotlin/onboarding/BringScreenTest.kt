package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_restore_confirm
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_wrong_hex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRun
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRunPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_apps
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_mihon
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_pair
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_podcasts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_restore
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_bring_trackers
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.setAndShow
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.FilePick
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.LocalFilePick
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.NEWPIPE_FILE
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.textDialogWidth
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** The introduction's "bring what you have" step (docs/ui.md). */
@OptIn(ExperimentalTestApi::class)
class BringScreenTest : UiTest() {
    private fun s(r: StringResource) = runBlocking { getString(r) }

    private var imported = 0

    /** The step over a library whose introduction is due, with a file picker that hands over [bytes] as [name] at once. */
    private fun ComposeUiTest.step(name: String = "", bytes: ByteArray = ByteArray(0), graph: TestGraph = testGraph()) {
        runBlocking { graph.prefs.setAndShow(FirstRunPref, FirstRun.DUE) }
        val pick: FilePick = { onPicked -> { onPicked(name) { bytes } } }
        setContent { TestHost(graph) { CompositionLocalProvider(LocalFilePick provides pick) { BringScreen(FirstRunPage(wide = false, onImported = { imported++ })) } } }
    }

    private fun ComposeUiTest.press(r: StringResource) {
        onNodeWithText(s(r)).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.awaitTag(tag: String) = waitUntil(timeoutMillis = 20_000) { onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

    /** Imports what the preview of the picked file lists. */
    private fun ComposeUiTest.confirmImport() {
        awaitTag("foreign-import-go")
        onNodeWithTag("foreign-import-go").performClick()
    }

    @Test fun itOffersItsShortcuts() = runComposeUiTest(400, 800) {
        step()
        listOf(Res.string.onboarding_bring_pair, Res.string.onboarding_bring_restore, Res.string.onboarding_bring_mihon, Res.string.onboarding_bring_trackers, Res.string.onboarding_bring_apps, Res.string.onboarding_bring_podcasts)
            .forEach { onNodeWithText(s(it)).assertExists() }
    }

    @Test fun pairingOpensItsDialog() = runComposeUiTest(textDialogWidth, 800) {
        step()
        press(Res.string.onboarding_bring_pair)
        waitUntil(timeoutMillis = 20_000) { onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun anImportedOpmlFileMarksItsRow() = runComposeUiTest(400, 800) {
        val opml = """<opml version="2.0"><body><outline type="rss" text="Show" xmlUrl="https://example.org/feed.xml"/></body></opml>"""
        step("podcasts.opml", opml.encodeToByteArray())
        press(Res.string.onboarding_bring_podcasts)
        confirmImport()
        awaitTag("bring-done-PODCASTS")
        assertEquals(1, imported)
    }

    @Test fun anotherAppsFileMarksItsOwnRowWhicheverRowOpenedIt() = runComposeUiTest(400, 800) {
        step("newpipe.json", NEWPIPE_FILE.encodeToByteArray())
        press(Res.string.onboarding_bring_podcasts)
        assertEquals(0, imported)
        confirmImport()
        awaitTag("bring-done-APPS")
        assertEquals(1, imported)
    }

    @Test fun aListOfATrackingServiceMarksItsOwnRow() = runComposeUiTest(400, 800) {
        val list = """<myanimelist><anime><series_animedb_id>7</series_animedb_id><series_title>Harbor</series_title><my_status>Watching</my_status></anime></myanimelist>"""
        step("animelist.xml", list.encodeToByteArray())
        press(Res.string.onboarding_bring_trackers)
        awaitTag("lists-file-mal")
        onNodeWithTag("lists-file-mal").performScrollTo().performClick()
        confirmImport()
        awaitTag("bring-done-TRACKERS")
        assertEquals(1, imported)
    }

    @Test fun theClientIdOfATrackingServiceIsEnteredInTheStepItself() = runComposeUiTest(400, 800) {
        step()
        openClientId("anilist")
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).performClick()
        awaitTag("lists-go")
        onNodeWithContentDescription(s(CoreRes.string.common_close)).performClick()
        waitUntil(timeoutMillis = 20_000) { onAllNodesWithTag("lists-go", useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
        openClientId("mal")
        // why: an ID of AniList's kind, which only the page of MyAnimeList refuses
        onNodeWithTag("tracker-key-id").performTextInput("31482")
        onNodeWithTag("tracker-key-save").performScrollTo().performClick()
        waitUntil(timeoutMillis = 20_000) { onAllNodesWithText(s(SettingsRes.string.trackers_key_wrong_hex), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun ComposeUiTest.openClientId(service: String) {
        press(Res.string.onboarding_bring_trackers)
        awaitTag("lists-account-$service")
        onNodeWithTag("lists-account-$service").performScrollTo().performClick()
        awaitTag("lists-go")
        onNodeWithTag("lists-go").performScrollTo().performClick()
        awaitTag("tracker-key-page")
    }

    @Test fun aFileThatIsNeitherSaysSoAndImportsNothing() = runComposeUiTest(400, 800) {
        step("notes.txt", "hello".encodeToByteArray())
        press(Res.string.onboarding_bring_podcasts)
        awaitTag("bring-message")
        assertEquals(0, imported)
    }

    @Test fun aBackupIsRestoredThroughItsDialog() = runComposeUiTest(400, 800) {
        val bytes = runBlocking { testGraph().backup.export(setOf(BackupSection.TITLES)) }
        step("tyba.gz", bytes)
        press(Res.string.onboarding_bring_restore)
        waitUntil(timeoutMillis = 20_000) { onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(runBlocking { getString(SettingsRes.string.data_restore_confirm) }).performClick()
        awaitTag("bring-done-RESTORE")
        assertEquals(1, imported)
    }
}
