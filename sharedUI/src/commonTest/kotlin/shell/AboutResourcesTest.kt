package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// why: the Android host reads Compose resources through its instrumentation, which UiTest provides with Robolectric
class AboutResourcesTest : UiTest() {
    private suspend fun about(name: String): String = Res.readBytes("files/about/$name").decodeToString()

    @Test
    fun theAboutFilesAreOnTheComposeResourcesClasspath() = runTest {
        val version = about("version.txt").trim()
        assertTrue(version.isNotEmpty() && version != "unknown", "version.txt: '$version'")
        assertEquals(version, appVersion())
        assertTrue(about("CHANGELOG.md").isNotBlank(), "CHANGELOG.md is empty")
        assertTrue(about("LICENSE").isNotBlank(), "LICENSE is empty")
        assertTrue(about("libraries.json").isNotBlank(), "libraries.json is empty")
    }

    @Test
    fun noAboutFileIsGeneratedIntoTheSourceTree() {
        assertFalse(systemFileSystem().exists("src/commonMain/composeResources/files/about".toPath()), "remove the generated files from src/commonMain/composeResources/files/about")
    }
}
