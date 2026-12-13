package io.gitlab.marcosfariasdev.tyba.architecture

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * ADR 0002: `commonMain` holds no JDK API (`java.*`, `javax.*`); platform code sits in `androidMain`/`jvmMain` behind
 * `expect`/`actual`. Files that still import one are listed by the migration issue that removes them.
 */
class CommonMainJdkImportsTest {
    // why: one allowlist file per migration issue (CommonMainJdkAllowlist<n>.kt), and a file that imports several families is in several
    // lists, so the follow-up pull requests each edit only their own file and do not conflict. An entry is "<module>/<path under commonMain>".
    // Each rule fails on a new offender and on a stale entry (no such import any more, or no such file), so the lists only shrink;
    // the last migration deletes its list and this class.
    private val files = Konsist.scopeFromProject().files.filter { "/src/commonMain/" in it.path }

    private fun key(path: String) = path.substringBeforeLast("/src/commonMain/").substringAfterLast('/') + "/" + path.substringAfter("/src/commonMain/")

    private fun check(issue: Int, allowed: Set<String>, matches: (String) -> Boolean) {
        assertTrue(files.isNotEmpty(), "no commonMain files found: is the project root right?")
        val actual = files.filter { f -> f.imports.any { matches(it.name) } }.map { key(it.path) }.toSet()
        val added = (actual - allowed).sorted()
        val stale = (allowed - actual).sorted()
        assertTrue(added.isEmpty(), "commonMain imports a JDK API of #$issue; move it behind expect/actual in androidMain/jvmMain: $added")
        assertTrue(stale.isEmpty(), "no longer imports a JDK API of #$issue (or is gone); remove it from CommonMainJdkAllowlist$issue: $stale")
    }

    private fun String.under(vararg packages: String) = packages.any { this == it || startsWith("$it.") }

    // why: #718 moved every use to kotlinx-datetime and the expect/actual functions in sharedLogic `time`, so no list is left for this family
    @Test fun timeAndTextImportsNowhere() = check(718, emptySet()) { it.under("java.time", "java.text") }

    @Test fun filesAndArchivesImportsOnlyWhereListed() = check(719, commonMainJdkAllowlist719) { it.under("java.io", "java.nio", "java.util.zip") }

    @Test fun networkImportsOnlyWhereListed() = check(714, commonMainJdkAllowlist714) { it.under("java.net", "javax.net", "javax.jmdns", "okhttp3") }

    // why: #720 moved java.util, java.math, java.lang, java.awt and javax.swing out of commonMain except the BigInteger and Date in Identity's X.509 code, which leaves with #721, so this rule holds both families
    @Test fun cryptoAndUtilImportsOnlyWhereListed() = check(721, commonMainJdkAllowlist721) {
        it.under("java.security", "javax.crypto") || (!it.under("java.util.zip") && it.under("java.util", "java.math", "java.lang", "java.awt", "javax.swing"))
    }

    // why: BouncyCastle is JVM-only too; its code sits behind expect/actual, so no commonMain file imports it and there is no list
    @Test fun noBouncyCastleImportInCommonMain() {
        val found = files.filter { f -> f.imports.any { it.name.under("org.bouncycastle") } }.map { key(it.path) }
        assertTrue(found.isEmpty(), "commonMain imports BouncyCastle; move it behind expect/actual in androidMain/jvmMain: $found")
    }

    // why: a java.*/javax.* package no list above names would escape the rule, so it fails until a list takes it
    @Test fun noOtherJdkPackageIsImported() {
        val known = listOf(
            "java.time", "java.text", "java.io", "java.nio", "java.util", "java.math", "java.lang", "java.awt", "javax.swing",
            "java.net", "javax.net", "javax.jmdns", "java.security", "javax.crypto",
        )
        val found = files.flatMap { f ->
            f.imports.filter { i -> (i.name.under("java") || i.name.under("javax")) && known.none { i.name.under(it) } }
                .map { "${key(f.path)}: ${it.name}" }
        }
        assertTrue(found.isEmpty(), "add the package to a CommonMainJdkAllowlist<n> rule: $found")
    }
}
