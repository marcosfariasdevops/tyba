package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertEquals

class StringResourcesTest {
    // why: Compose resources show \' as typed, backslash included; Android XML escaping does not apply
    @Test fun noEscapedApostrophes() {
        val fs = systemFileSystem()
        val dirs = listOf("src/commonMain/composeResources", "../ui-core/src/commonMain/composeResources", "../feature-reader/src/commonMain/composeResources", "../feature-player/src/commonMain/composeResources", "../feature-subscriptions/src/commonMain/composeResources", "../feature-settings/src/commonMain/composeResources").map { it.toPath() }
        dirs.forEach { dir ->
            check(fs.metadataOrNull(dir)?.isDirectory == true) { "run from the sharedUI module: " + fs.canonicalize(".".toPath()) + " (missing " + dir + ")" }
        }
        val bad = dirs.flatMap { dir ->
            fs.listRecursively(dir).filter { it.name.endsWith(".xml") && fs.metadataOrNull(it)?.isRegularFile == true }
                .flatMap { f -> fs.read(f) { readUtf8() }.lines().withIndex().filter { "\\'" in it.value }.map { f.relativeTo(dir).toString() + ":" + (it.index + 1) } }
        }.toList()
        assertEquals(emptyList(), bad)
    }
}
