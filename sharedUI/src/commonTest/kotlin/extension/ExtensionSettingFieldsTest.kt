package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_not_saved
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_keychain
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.secrets_store_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_secret_cleartext
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_secret_saved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_server_invalid
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** ADR 0003: the extension page's server, text and secret fields. */
@OptIn(ExperimentalTestApi::class)
class ExtensionSettingFieldsTest : UiTest() {
    private val manifest = """{"id":"e","name":"Ext","version":"1","minApi":"2.0.0","audience":"general","domains":[],"userDomains":true,"capabilities":[],"settings":[{"key":"server","type":"server","title":"Server"},{"key":"user","type":"text","title":"User name"},{"key":"password","type":"secret","title":"Password"}]}"""

    private fun s(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    private fun page(server: String? = null, vault: SecretVault? = null, block: androidx.compose.ui.test.ComposeUiTest.(TestGraph) -> Unit) = runComposeUiTest(400, 1600) {
        val db = testDatabase()
        val graph = testGraph(db, vault)
        runBlocking {
            db.extensions().insertRepos(listOf(Repo("https://r/index.json", "k")))
            db.extensions().upsertInstalled(InstalledExtension("e", "https://r/index.json", "Ext", "1", manifest, "", "sig", 0))
            if (server != null) graph.prefs.set(extensionSettingPref("e", "server"), server)
        }
        requestedExtensionPage.value = null
        setContent { TestHost(graph) { SettingsScreen(SettingsSection.INSTALLED, { }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        // why: the extensions load on the ViewModel's scope, which runs on the real Main dispatcher and not the test's clock, so wait for the row and the page
        waitUntil { onAllNodesWithText("Ext", substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Ext", substring = true).performClick()
        waitUntil { onAllNodesWithTag("ext-setting-password").fetchSemanticsNodes().isNotEmpty() }
        block(graph)
    }

    private fun androidx.compose.ui.test.ComposeUiTest.type(tag: String, text: String) {
        onNodeWithTag(tag).performScrollTo().performTextInput(text)
        onNodeWithTag("$tag-save").performScrollTo().performClick()
        waitForIdle()
    }

    @Test fun aServerAddressIsNormalisedOnSave() = page { graph ->
        type("ext-setting-server", "HTTP://NAS:8096/")
        waitUntil { runBlocking { graph.prefs.prefValue(extensionSettingPref("e", "server")) } == "http://nas:8096" }
    }

    @Test fun aBadServerAddressShowsTheHintAndSavesNothing() = page { graph ->
        type("ext-setting-server", "nas:8096")
        onNodeWithText(s(Res.string.ext_server_invalid)).assertIsDisplayed()
        assertNull(runBlocking { graph.prefs.prefValue(extensionSettingPref("e", "server")) })
    }

    @Test fun textSavesAndClears() = page { graph ->
        type("ext-setting-user", "alice")
        waitUntil { runBlocking { graph.prefs.prefValue(extensionSettingPref("e", "user")) } == "alice" }
        onNodeWithTag("ext-setting-user-clear").performScrollTo().performClick()
        waitUntil { runBlocking { graph.prefs.prefValue(extensionSettingPref("e", "user")) } == null }
    }

    @Test fun aSecretIsStoredOnTheDeviceAndNeverShown() = page { graph ->
        type("ext-setting-password", "hunter2")
        waitUntil { runBlocking { graph.prefs.prefValue(extensionSecretPref("e", "password")) } == "hunter2" }
        assertNull(runBlocking { graph.prefs.prefValue(extensionSettingPref("e", "password")) })
        onNodeWithText("hunter2", substring = true).assertDoesNotExist()
        waitUntil { onAllNodesWithText(s(Res.string.ext_secret_saved)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aSecretTheStoreCannotTakeSaysSoAndIsNotSaved() {
        val vault = FakeSecretVault(SecretBackend.KEYCHAIN).apply { available = false }
        page(vault = vault) { graph ->
            type("ext-setting-password", "hunter2")
            val why = s(SettingsRes.string.secrets_store_unavailable, s(SettingsRes.string.secrets_store_keychain))
            val note = s(SettingsRes.string.secrets_not_saved, why)
            waitUntil { onAllNodesWithText(note).fetchSemanticsNodes().isNotEmpty() }
            assertNull(runBlocking { graph.prefs.prefValue(extensionSecretPref("e", "password")) })
            vault.available = true
            type("ext-setting-password", "hunter2")
            waitUntil { onAllNodesWithText(note).fetchSemanticsNodes().isEmpty() }
        }
    }

    @Test fun aSecretForAPublicHttpServerIsWarnedAbout() = page(server = "http://media.example.com") {
        // why: the server address is a setting the page reads after it opens
        waitUntil { onAllNodesWithText(s(Res.string.ext_secret_cleartext, "media.example.com")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(s(Res.string.ext_secret_cleartext, "media.example.com")).assertExists()
    }

    @Test fun aSecretForAPrivateHttpServerIsNotWarnedAbout() = page(server = "http://192.168.1.10:8096") {
        onNodeWithText(s(Res.string.ext_secret_cleartext, "192.168.1.10:8096")).assertDoesNotExist()
    }
}
