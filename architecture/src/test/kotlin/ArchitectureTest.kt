package io.gitlab.marcosfariasdev.tyba.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.declaration.KoFunctionDeclaration
import com.lemonappdev.konsist.api.ext.list.withTopLevel
import com.lemonappdev.konsist.api.provider.KoNameProvider
import com.lemonappdev.konsist.api.provider.modifier.KoVisibilityModifierProvider
import kotlin.test.Test
import kotlin.test.assertTrue

/** Architecture rules over the whole repo's Kotlin source, read from the project root. */
class ArchitectureTest {
    private val project = Konsist.scopeFromProject()
    private val sharedLogic = Konsist.scopeFromProject(moduleName = "sharedLogic")
    private val base = "io.gitlab.marcosfariasdev.tyba"
    private val mainSets = listOf("/src/commonMain/", "/src/jvmSharedMain/", "/src/jvmMain/", "/src/androidMain/", "/src/main/")

    private fun assertNone(rule: String, found: List<String>) = assertTrue(found.isEmpty(), "$rule: $found")

    private fun KoFunctionDeclaration.where() = "${containingFile.name}: $name"

    /**
     * A function on `PrefStore` whose whole body is `pref(XPref)`, `prefValue(XPref)` or `set(XPref, itsOwnParameter)`,
     * with or without `prefs.`, adds a name to learn and no behaviour: callers use `pref`, `set` or `rememberPref` on the public Pref instead.
     * Allowed: a setter of a fixed value (it names a domain action, like `declineArchiveOffer`), and a function over
     * an internal Pref (it is the only way in from outside core).
     */
    @Test fun noFunctionOnlyForwardsToAPublicPref() {
        val sources = sharedLogic.files.filter { "/src/commonMain/" in it.path }
        val hidden = sources.flatMap { it.properties() }
            .filter { p -> p.hasInternalModifier || p.hasPrivateModifier }
            .filter { it.type?.name?.startsWith("Pref<") == true }
            .map { it.name }
            .toSet()
        val forward = Regex("""^=\s*(?:prefs\.)?(?:prefValue|pref|set)\((\w+)(?:,\s*(\w+))?\)$""")
        val found = sources.flatMap { it.functions(includeNested = false) }
            .withTopLevel()
            .filter { it.receiverType?.name == "PrefStore" && it.hasExpressionBody }
            .filter { f ->
                val body = f.text.substringAfter(")", "").substringAfter("=", "").let { "=" + it.trim() }
                val m = forward.matchEntire(body.lines().joinToString(" ") { it.trim() }) ?: return@filter false
                val (pref, arg) = m.destructured
                val params = f.parameters.map { it.name }
                (arg.isEmpty() || arg in params) && pref !in hidden
            }
            .map { it.where() }
        assertNone("use pref/set/rememberPref on the Pref instead of these pass-throughs", found)
    }

    // why: a link from an extension, a peer or a backup must reach the system only through openWeb (ADR 0004); tests override openUri in fakes
    @Test fun onlyOpenWebOpensAUri() {
        val found = project.files.filter { f -> mainSets.any { f.path.contains(it) } && f.name != "OpenWeb" && f.text.contains(".openUri(") }.map { it.path }
        assertNone("open links with openWeb, which accepts only web addresses", found)
    }

    private fun importsOf(module: String, prefix: String): List<String> {
        val files = project.files.filter { it.path.contains("/$module/src/") }
        assertTrue(files.isNotEmpty(), "no files found for $module: is the project root right?")
        return files.flatMap { f -> f.imports.filter { it.name.startsWith(prefix) }.map { "${f.name}: ${it.name}" } }
    }

    @Test fun sharedLogicNeverImportsCompose() {
        val found = importsOf("sharedLogic", "androidx.compose") + importsOf("sharedLogic", "org.jetbrains.compose")
        assertNone("sharedLogic holds no UI code", found)
    }

    @Test fun modulesOnlyDependDownTheLayers() {
        val base = "io.gitlab.marcosfariasdev.tyba"
        val found = importsOf("extension-api", "$base.sharedlogic") + importsOf("extension-api", "$base.sharedui") +
            importsOf("sharedLogic", "$base.sharedui") + importsOf("sharedLogic", "$base.desktop") +
            importsOf("sharedUI", "$base.desktop")
        assertNone("extension-api < sharedLogic < sharedUI < the apps", found)
    }

    /** ADR 0002: a source file's directory is its package relative to the module's base package. */
    @Test fun sourceDirectoriesOmitThePackagePrefix() {
        // why: :testing declares the packages of the code it fakes, to reach its internal members; :architecture is not listed, its tests sit in no module's package
        val modulePackages = mapOf(
            "extension-api" to "$base.extensionapi",
            "sharedLogic" to "$base.sharedlogic",
            "sharedUI" to "$base.sharedui",
            "androidApp" to base,
            "desktopApp" to "$base.desktop",
            "harness" to "$base.harness",
        )
        val found = project.files.mapNotNull { f ->
            val (module, rest) = Regex("""/([^/]+)/src/[^/]+/kotlin/(.*)$""").find(f.path)?.destructured ?: return@mapNotNull null
            val basePackage = modulePackages[module] ?: return@mapNotNull null
            val dir = rest.substringBeforeLast("/", "").replace('/', '.')
            val expected = listOf(basePackage, dir).filter { it.isNotEmpty() }.joinToString(".")
            if (f.packagee?.name == expected) null else "${f.path.substringAfter("/$module/")}: ${f.packagee?.name}, expected $expected"
        }
        assertNone("a file's directory is its package below the module's base package", found)
    }

    /**
     * ADR 0002: Koin hands the graph to the UI only at a destination, `App` or a `...Screen`, through `koinInject` or
     * `koinViewModel`, and the destination passes it down as parameters. No composable reaches the container itself.
     * Koin's functions are found through the file's `org.koin` imports (aliases included), so a `get` on another object is not one.
     */
    @Test fun composablesTakeTheGraphOnlyAtDestinations() {
        val modules = listOf("/sharedUI/", "/androidApp/", "/desktopApp/")
        val destinationOnly = setOf("koinInject", "koinViewModel")
        val files = project.files.filter { f -> modules.any { it in f.path } && mainSets.any { it in f.path } }
        val wildcards = files.flatMap { f -> f.imports.filter { it.name.startsWith("org.koin.") && it.isWildcard }.map { "${f.name}: ${it.name}" } }
        val found = files.flatMap { f ->
            val koin = f.imports.filter { it.name.startsWith("org.koin.") && !it.isWildcard }
                .map { it.alias?.name ?: it.name.substringAfterLast('.') }

            // why: not after a dot, so the name is called or read as itself (get(), KoinPlatform.getKoin()), not as a member of another object
            fun uses(names: List<String>) = names.takeIf { it.isNotEmpty() }?.let { Regex("""(?<![.\w])(?:${it.joinToString("|") { n -> Regex.escape(n) }})\b""") }
            val locator = uses(koin.filter { it !in destinationOnly })
            val injection = uses(koin.filter { it in destinationOnly })
            f.functions(includeNested = true, includeLocal = true)
                .filter { fn -> fn.annotations.any { it.name == "Composable" } }
                .flatMap { fn ->
                    listOfNotNull(
                        "${fn.where()} reaches the container".takeIf { locator?.containsMatchIn(fn.text) == true },
                        "${fn.where()} is not a destination".takeIf { injection?.containsMatchIn(fn.text) == true && fn.name != "App" && !fn.name.endsWith("Screen") },
                    )
                }
        }
        assertNone("composables take the graph as parameters; only a destination calls koinInject or koinViewModel", wildcards + found)
    }

    /**
     * ADR 0002: the graph is Koin's, and each consumer takes the repositories and services it uses as constructor parameters. A type named
     * `Library` in production code is the god object #951 deleted coming back, a facade that hands the whole graph to whoever holds it.
     */
    @Test fun noProductionTypeIsNamedLibrary() {
        // why: :testing's main source sets hold test fixtures, not production code
        val production = project.files.filter { f -> mainSets.any { it in f.path } && "/testing/src/" !in f.path }
        assertTrue(production.size > 100, "found only ${production.size} files: is the source path right?")
        val found = production.flatMap { f ->
            f.classes(includeNested = true, includeLocal = true).map { it.name } +
                f.interfaces(includeNested = true).map { it.name } +
                f.objects(includeNested = true).map { it.name } +
                f.typeAliases.map { it.name }
        }.filter { it == "Library" }
        assertNone("no production type is named Library: take the repositories and services from the Koin graph", found)
    }

    /** ADR 0002: the root of sharedUI holds only the app entry, and sharedLogic has no `library` package. */
    @Test fun codeLivesInAFeaturePackage() {
        val appEntry = setOf("App", "AppModule", "AppViewModel", "UiModule", "AppViewModelTest", "KoinModulesTest", "StringResourcesTest", "TestHost")
        val found = project.files.filter { f ->
            val pkg = f.packagee?.name
            (pkg == "$base.sharedui" && f.name !in appEntry) || pkg == "$base.sharedlogic.library"
        }.map { "${it.packagee?.name}: ${it.name}" }
        assertNone("put the file in its feature package (sharedlogic.<feature>, sharedui.<feature>), or in core when several features share it", found)
    }

    /** ADR 0002: the Room database is one package, so it can become a module of its own. */
    @Test fun roomLivesInTheDatabasePackage() {
        val database = "$base.sharedlogic.database"
        val annotations = setOf("Entity", "Dao", "Database")
        val parents = listOf("AutoMigrationSpec", "Migration")
        val found = project.files.filter { f -> mainSets.any { it in f.path } && f.packagee?.name != database }.flatMap { f ->
            (f.classes() + f.interfaces()).filter { c -> c.annotations.any { it.name in annotations } || parents.any { c.hasParentWithName(it) } }
                .map { "${f.name}: ${it.name}" } +
                f.functions().filter { fn -> fn.annotations.any { it.name == "TypeConverter" } }.map { "${f.name}: ${it.name}" } +
                f.properties().filter { it.type?.name == "Migration" }.map { "${f.name}: ${it.name}" }
        }
        assertNone("Room entities, DAOs, converters and migrations go in sharedlogic.database", found)
    }

    /**
     * ADR 0002: core holds only what several features share. A commonMain file of `sharedui.core` or `sharedlogic.core` is used by main
     * code of at least two features (the package after `sharedlogic.` or `sharedui.`; the sharedUI root and the apps are one, "app"),
     * or by a core file that is. A Koin module (`*Module`) is exempt, and a ViewModel belongs to its destination, never to core.
     */
    @Test fun coreHoldsOnlyWhatSeveralFeaturesShare() {
        val corePackages = listOf("$base.sharedlogic.core", "$base.sharedui.core")
        val files = project.files.filter { f -> mainSets.any { it in f.path } && "/testing/src/" !in f.path }
        val core = files.filter { it.packagee?.name in corePackages && "/src/commonMain/" in it.path }
        assertTrue(core.size > 10, "found only ${core.size} core files: is the source path right?")
        val feature = Regex("""^${Regex.escape(base)}\.shared(?:logic|ui)\.(\w+)""")
        fun KoFileDeclaration.feature() = feature.find(packagee?.name.orEmpty())?.groupValues?.get(1) ?: "app"

        // the names a core file offers: its non-private top-level declarations
        val offers = core.associateWith { f ->
            val declared: List<KoNameProvider> = f.classes(includeNested = false) + f.interfaces(includeNested = false) +
                f.objects(includeNested = false) + f.functions(includeNested = false) + f.properties(includeNested = false) + f.typeAliases
            declared.filterNot { it is KoVisibilityModifierProvider && it.hasPrivateModifier }.map { it.name }.toSet()
        }
        fun KoFileDeclaration.imports(pkg: String, names: Set<String>) = imports.any { i ->
            val inner = i.name.removePrefix("$pkg.").takeIf { i.name.startsWith("$pkg.") } ?: return@any false
            inner == "*" || inner.substringBefore('.') in names
        }

        val consumers = core.associateWith { f ->
            files.filter { m -> m.packagee?.name !in corePackages && m.feature() != "core" && m.imports(f.packagee!!.name, offers.getValue(f)) }
                .map { it.feature() }.toMutableSet()
        }
        // a core file that other core files use is as shared as their users
        val users = core.associateWith { f ->
            val word = Regex("""\b(?:${offers.getValue(f).joinToString("|") { Regex.escape(it) }})\b""")
            core.filter { g -> g != f && !g.name.endsWith("Module") && offers.getValue(f).isNotEmpty() && word.containsMatchIn(g.text) }
        }
        do {
            var grew = false
            for ((f, us) in users) for (g in us) grew = consumers.getValue(f).addAll(consumers.getValue(g)) || grew
        } while (grew)

        val single = core.filter { f ->
            !f.name.endsWith("Module") && offers.getValue(f).isNotEmpty() && consumers.getValue(f).size < 2
        }.map { "${it.packagee?.name}.${it.name} (used by ${consumers.getValue(it).ifEmpty { setOf("nothing") }.joinToString()})" }
        assertNone("move the file to the one feature package that uses it, or delete it", single)
        val viewModels = core.flatMap { f -> f.classes().filter { it.hasParentWithName("ViewModel") }.map { "${f.name}: ${it.name}" } }
        assertNone("a ViewModel belongs to its destination's feature package, not core", viewModels)
    }

    @Test fun fakesLiveInTheTestingModule() {
        val found = project.classes(includeNested = true)
            .filter { it.name.startsWith("Fake") && !it.containingFile.path.contains("/testing/src/") }
            .map { "${it.containingFile.name}: ${it.name}" }
        assertNone("a Fake* class belongs in :testing", found)
    }

    @Test fun noMockingLibraryIsImported() {
        val found = project.files.flatMap { f ->
            f.imports.filter { i -> listOf("io.mockk", "org.mockito", "org.easymock").any(i.name::startsWith) }.map { "${f.name}: ${it.name}" }
        }
        assertNone("tests use fakes from :testing, not mocks", found)
    }

    // why: a row written from a title string instead of a Setting would not be in the catalogue, so the search could not find it
    @Test fun noSettingsFileWritesARowFromAResourceTitle() {
        val rows = Regex("""\b(?:SwitchRow|ChoiceRow|ActionRow|SettingRow)\(\s*(?:stringResource\()?Res\.string\.\w+""")
        val files = project.files.filter {
            it.path.contains("/sharedUI/src/commonMain/") && (it.name.endsWith("Settings") || it.name == "Language")
        }
        assertTrue(files.size > 10, "found only ${files.size} files: is the source path right?")
        assertNone("build rows from Setting, not a resource title", files.flatMap { f -> rows.findAll(f.text).map { f.name + ": " + it.value.lines().joinToString(" ") }.toList() })
    }
}
