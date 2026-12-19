package io.gitlab.marcosfariasdev.tyba.sharedui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class StringResourcesTest {
    // why: Compose resources show \' as typed, backslash included; Android XML escaping does not apply
    @Test fun noEscapedApostrophes() {
        val dirs = listOf(File("src/commonMain/composeResources"), File("../ui-core/src/commonMain/composeResources"), File("../feature-reader/src/commonMain/composeResources"), File("../feature-player/src/commonMain/composeResources"), File("../feature-subscriptions/src/commonMain/composeResources"), File("../feature-settings/src/commonMain/composeResources"))
        dirs.forEach { dir ->
            check(dir.isDirectory) { "run from the sharedUI module: ${File(".").absolutePath} (missing $dir)" }
        }
        val bad = dirs.flatMap { dir ->
            dir.walk().filter { it.extension == "xml" }
                .flatMap { f -> f.readLines().withIndex().filter { "\\'" in it.value }.map { "${f.relativeTo(dir)}:${it.index + 1}" } }
        }.toList()
        assertEquals(emptyList(), bad)
    }
}
