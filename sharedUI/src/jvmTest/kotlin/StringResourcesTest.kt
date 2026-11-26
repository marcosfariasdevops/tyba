package io.gitlab.marcosfariasdev.tyba.sharedui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class StringResourcesTest {
    // why: Compose resources show \' as typed, backslash included; Android XML escaping does not apply
    @Test fun noEscapedApostrophes() {
        val dir = File("src/commonMain/composeResources")
        check(dir.isDirectory) { "run from the ui module: ${File(".").absolutePath}" }
        val bad = dir.walk().filter { it.extension == "xml" }
            .flatMap { f -> f.readLines().withIndex().filter { "\\'" in it.value }.map { "${f.relativeTo(dir)}:${it.index + 1}" } }
            .toList()
        assertEquals(emptyList(), bad)
    }
}
