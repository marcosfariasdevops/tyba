package io.gitlab.marcosfariasdev.tyba.architecture

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertTrue

/** ADR 0002 keeps platform APIs in platform source sets, including jvmSharedMain. */
class CommonMainJdkImportsTest {
    @Test fun commonCodeImportsNoJvmApis() {
        val files = Konsist.scopeFromProject().files.filter { "/src/commonMain/" in it.path }
        assertTrue(files.isNotEmpty(), "no commonMain files found: is the project root right?")
        val platformPackages = listOf("java", "javax", "okhttp3", "org.bouncycastle")
        val found = files.flatMap { file ->
            file.imports.filter { entry -> platformPackages.any { entry.name == it || entry.name.startsWith("$it.") } }
                .map { "${file.path}: ${it.name}" }
        }
        assertTrue(found.isEmpty(), "Move these JVM imports behind a platform interface: $found")
    }
}
