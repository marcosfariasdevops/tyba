package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_group_extensions
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_group_network
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_group_trackers
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_no_store
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_sign_in_unreadable
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_sign_in_withheld
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_keychain
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_locked
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_not_entitled
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_system_keyring
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_unavailable
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_unavailable_unknown
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_stored_in
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_unreadable
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_warning
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class SecretsSettingsTest : UiTest() {
    private fun str(r: StringResource) = runBlocking { getString(r) }

    private fun str(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    private fun androidx.compose.ui.test.ComposeUiTest.privacy(graph: io.gitlab.marcosfariasdev.tyba.testing.TestGraph) = setContent {
        TestHost(graph, shell = testShell(expanded = true)) {
            SettingsScreen(SettingsSection.APP_LOCK, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}), settingsViewModel = remember { testSettingsViewModel(graph) })
        }
    }

    @Test fun withoutAVaultTheRowWarnsThatSecretsArePlainText() = runComposeUiTest {
        privacy(testGraph())
        onNodeWithText(str(SettingsRes.string.secrets_no_store), substring = true).performScrollTo().assertExists()
        onNodeWithContentDescription(str(SettingsRes.string.secrets_warning), useUnmergedTree = true).assertExists()
    }

    @Test fun withAVaultTheRowNamesItsStore() = runComposeUiTest {
        privacy(testGraph(secretVault = FakeSecretVault(SecretBackend.KEYCHAIN)))
        val expected = str(SettingsRes.string.secrets_stored_in, str(SettingsRes.string.secrets_store_keychain))
        waitUntil { onAllNodesWithText(expected, substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(expected, substring = true).assertExists()
    }

    @Test fun aFailedStoreWarnsAndNamesTheStore() = runComposeUiTest {
        val vault = FakeSecretVault(SecretBackend.SYSTEM_KEYRING)
        val graph = testGraph(secretVault = vault)
        runBlocking {
            vault.available = false
            runCatchingExceptions { graph.prefs.set(ProxyPasswordPref, "hunter2") }
        }
        privacy(graph)
        val expected = str(SettingsRes.string.secrets_store_unavailable, str(SettingsRes.string.secrets_store_system_keyring))
        waitUntil { onAllNodesWithText(expected, substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(expected, substring = true).assertExists()
        onNodeWithContentDescription(str(SettingsRes.string.secrets_warning), useUnmergedTree = true).assertExists()
    }

    private fun failureSays(failure: SecretFailure, message: StringResource) = runComposeUiTest {
        val vault = FakeSecretVault(SecretBackend.KEYCHAIN)
        vault.available = false
        vault.failure = failure
        val graph = testGraph(secretVault = vault)
        // why: the app asks for its identity at start, so a failing store shows with no secret written by the user
        runBlocking { graph.deviceSync.identity() }
        privacy(graph)
        val expected = str(message, str(SettingsRes.string.secrets_store_keychain))
        waitUntil { onAllNodesWithText(expected, substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(expected, substring = true).performScrollTo().assertExists()
    }

    @Test fun aLockedStoreSaysToUnlockTheDevice() = failureSays(SecretFailure.LOCKED, SettingsRes.string.secrets_store_locked)

    @Test fun anAppSignedWithoutTheStoreSaysSo() = failureSays(SecretFailure.NOT_ENTITLED, SettingsRes.string.secrets_store_not_entitled)

    @Test fun sealedRowsWithoutAVaultWarnThatTheStoreIsNotAvailable() = runComposeUiTest {
        val db = testDatabase()
        runBlocking { testGraph(db = db, secretVault = FakeSecretVault()).prefs.set(ProxyPasswordPref, "hunter2") }
        privacy(testGraph(db = db))
        waitUntil { onAllNodesWithText(str(SettingsRes.string.secrets_store_unavailable_unknown), substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(str(SettingsRes.string.secrets_store_unavailable_unknown), substring = true).assertExists()
        onNodeWithContentDescription(str(SettingsRes.string.secrets_warning), useUnmergedTree = true).assertExists()
        // why: the store may come back and open them, so nothing asks to enter them again
        onNodeWithTag("secrets-unreadable").assertDoesNotExist()
    }

    @Test fun unreadableSignInsAreListedByWhereTheyAreEntered() = runComposeUiTest {
        val vault = FakeSecretVault()
        val graph = testGraph(secretVault = vault)
        runBlocking {
            graph.prefs.set(ProxyPasswordPref, "hunter2")
            graph.prefs.set(trackerAccountPref(TrackerService.ANILIST), TrackerAccount("t", null, 9, "Ann", "id"))
            graph.prefs.set(extensionSecretPref("sample.ext", "password"), "s3cret")
            vault.loseKey()
        }
        privacy(graph)
        val groups = listOf(
            str(SettingsRes.string.secrets_group_network),
            str(SettingsRes.string.secrets_group_trackers),
            str(SettingsRes.string.secrets_group_extensions),
        )
        val expected = str(SettingsRes.string.secrets_unreadable, groups.joinToString(", "))
        waitUntil { onAllNodesWithText(expected, substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(expected, substring = true).performScrollTo().assertExists()
    }

    @Test fun aLostProxySignInIsMarkedOnTheProxyRow() = runComposeUiTest {
        val vault = FakeSecretVault()
        val graph = testGraph(secretVault = vault)
        runBlocking {
            graph.prefs.set(ProxyPasswordPref, "hunter2")
            vault.loseKey()
        }
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                SettingsScreen(SettingsSection.NETWORK, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}), settingsViewModel = remember { testSettingsViewModel(graph) })
            }
        }
        val warning = str(SettingsRes.string.secrets_sign_in_unreadable)
        waitUntil { onAllNodesWithText(warning, substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("proxy-row").assertTextContains(warning, substring = true)
        onNodeWithContentDescription(str(SettingsRes.string.secrets_warning), useUnmergedTree = true).assertExists()
    }

    @Test fun aProxySignInTheStoreWithholdsSaysItIsKeptInsteadOfAskingForIt() = runComposeUiTest {
        val vault = FakeSecretVault()
        val db = testDatabase()
        runBlocking { testGraph(db = db, secretVault = vault).prefs.set(ProxyPasswordPref, "hunter2") }
        vault.available = false
        val graph = testGraph(db = db, secretVault = vault)
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                SettingsScreen(SettingsSection.NETWORK, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}), settingsViewModel = remember { testSettingsViewModel(graph) })
            }
        }
        val kept = str(SettingsRes.string.secrets_sign_in_withheld)
        waitUntil { onAllNodesWithText(kept, substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("proxy-row").assertTextContains(kept, substring = true)
        onNodeWithText(str(SettingsRes.string.secrets_sign_in_unreadable), substring = true).assertDoesNotExist()
    }

    @Test fun theSecretsRowTakesNoFocusSinceItDoesNothing() = runComposeUiTest {
        privacy(testGraph())
        onNodeWithTag("secrets-row").performScrollTo().assert(SemanticsMatcher.keyNotDefined(SemanticsActions.RequestFocus))
    }

    @Test fun aLostTrackerSignInIsMarkedOnTheTrackerRow() = runComposeUiTest {
        val vault = FakeSecretVault()
        val graph = testGraph(secretVault = vault)
        runBlocking {
            graph.prefs.set(trackerAccountPref(TrackerService.ANILIST), TrackerAccount("t", null, 9, "Ann", "id"))
            vault.loseKey()
        }
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                SettingsScreen(SettingsSection.TRACKERS, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}), settingsViewModel = remember { testSettingsViewModel(graph) })
            }
        }
        val warning = str(SettingsRes.string.secrets_sign_in_unreadable)
        waitUntil { onAllNodesWithText(warning, substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(warning, substring = true).performScrollTo().assertExists()
    }
}
