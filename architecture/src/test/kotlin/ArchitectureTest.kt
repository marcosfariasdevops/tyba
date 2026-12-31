package io.gitlab.marcosfariasdev.tyba.architecture

import com.lemonappdev.konsist.api.KoModifier
import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoClassDeclaration
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.declaration.KoFunctionDeclaration
import com.lemonappdev.konsist.api.provider.KoNameProvider
import com.lemonappdev.konsist.api.provider.modifier.KoVisibilityModifierProvider
import kotlin.test.Test
import kotlin.test.assertTrue

/** Architecture rules over the whole repo's Kotlin source, read from the project root. */
class ArchitectureTest {
    private val project = Konsist.scopeFromProject()
    private val sharedLogic = Konsist.scopeFromProject(moduleName = "core/sharedLogic")
    private val base = "io.gitlab.marcosfariasdev.tyba"
    private val mainSets = listOf("/src/commonMain/", "/src/nonWebMain/", "/src/jvmSharedMain/", "/src/skiaMain/", "/src/jvmMain/", "/src/androidMain/", "/src/iosMain/", "/src/main/")
    private val featureResourcePackages = listOf("$base.featurereader.resources", "$base.featureplayer.resources", "$base.featuresubscriptions.resources", "$base.featuresettings.resources")

    private fun assertNone(rule: String, found: List<String>) = assertTrue(found.isEmpty(), "$rule: $found")

    // why: a comment or a string that says a name is not a use of it
    private val commentsAndStrings = Regex(""""{3}[\s\S]*?"{3}|"(?:\\.|[^"\\\n])*"|/\*[\s\S]*?\*/|//[^\n]*""")

    private fun KoFunctionDeclaration.where() = "${containingFile.name}: $name"

    /**
     * A function whose whole body is `pref`, `prefValue`, `prefState` or `set` on a public Pref, with or without `prefs.`, adds a name to learn and no
     * behaviour: callers use `pref`, `set` or `rememberPref` on the Pref instead. Caught: a Pref built from the function's parameters (`screen.pref`,
     * `rateLimitPref(id)`) in any function, and a fixed Pref in a function on `PrefStore`.
     * Allowed: a setter of a fixed value (it names a domain action, like `declineArchiveOffer`), and a function over
     * an internal Pref (it is the only way in from outside core).
     */
    @Test fun noFunctionOnlyForwardsToAPublicPref() {
        val sources = project.files.filter { f -> mainSets.any { f.path.contains(it) } }
        val hiddenProperties = sources.flatMap { it.properties() }
            .filter { p -> p.hasInternalModifier || p.hasPrivateModifier }
            .filter { it.type?.name?.startsWith("Pref<") == true }
            .map { it.name }
        val hiddenFunctions = sources.flatMap { it.functions() }
            .filter { f -> f.hasInternalModifier || f.hasPrivateModifier }
            .filter { it.returnType?.name?.startsWith("Pref<") == true }
            .map { it.name }
        val hidden = (hiddenProperties + hiddenFunctions).toSet()
        val found = sources.flatMap { it.functions() }
            .filter { forwardsToAPref(it, hidden) }
            .map { it.where() }
        assertNone("use pref/set/rememberPref on the Pref instead of these pass-throughs", found)
    }

    private fun forwardsToAPref(f: KoFunctionDeclaration, hidden: Set<String>): Boolean {
        val m = prefForward.matchEntire(bodyOf(f.text)) ?: return false
        val (pref, value) = m.destructured
        val name = pref.substringBefore("(").substringAfterLast(".")
        if (!name.endsWith("pref", ignoreCase = true) || name in hidden) return false
        val params = f.parameters.map { it.name }
        if (value.isNotEmpty() && value !in params) return false
        return f.receiverType?.name == "PrefStore" || identifier.findAll(pref).any { it.value in params }
    }

    // why: the body is what follows the parameter list's closing parenthesis and the return type, as `= x`, `{ x }` or `{ return x }`
    private fun bodyOf(function: String): String {
        var depth = 0
        var end = function.indexOf('(', function.indexOf("fun "))
        while (end in function.indices) {
            if (function[end] == '(') depth++
            if (function[end] == ')' && --depth == 0) break
            end++
        }
        val rest = function.substring(end + 1)
        val start = rest.indexOfFirst { it == '=' || it == '{' }
        if (start < 0) return ""
        val body = rest.substring(start + 1).trim().let { if (rest[start] == '{') it.removeSuffix("}") else it }
        return body.lines().joinToString(" ") { it.trim() }.trim().removePrefix("return ")
    }

    private val identifier = Regex("""\w+""")
    private val prefForward = Regex("""(?:\w+\.)?(?:prefValue|prefState|pref|set)\(((?:\w+\.)*\w+(?:\([\w., ]*\))?)(?:,\s*(\w+))?\)""")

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
        val found = importsOf("core/sharedLogic", "androidx.compose") + importsOf("core/sharedLogic", "org.jetbrains.compose")
        assertNone("sharedLogic holds no UI code", found)
    }

    @Test fun modulesOnlyDependDownTheLayers() {
        val base = "io.gitlab.marcosfariasdev.tyba"
        val found = importsOf("extension-api", "$base.sharedlogic") + importsOf("extension-api", "$base.sharedui") +
            importsOf("extension-api", "$base.uicore") + importsOf("extension-api", "$base.featurereader") + importsOf("extension-api", "$base.featureplayer") +
            importsOf("extension-api", "$base.featuresubscriptions") + importsOf("extension-api", "$base.featuresettings") +
            importsOf("core/sharedLogic", "$base.sharedui") + importsOf("core/sharedLogic", "$base.uicore") + importsOf("core/sharedLogic", "$base.featurereader") + importsOf("core/sharedLogic", "$base.featureplayer") +
            importsOf("core/sharedLogic", "$base.featuresubscriptions") + importsOf("core/sharedLogic", "$base.featuresettings") + importsOf("core/sharedLogic", "$base.desktop") +
            importsOf("app/ui-core", "$base.desktop") + importsOf("app/ui-core", "$base.featurereader") + importsOf("app/ui-core", "$base.featureplayer") +
            importsOf("app/ui-core", "$base.featuresubscriptions") + importsOf("app/ui-core", "$base.featuresettings") +
            importsOf("app/feature/reader", "$base.desktop") + importsOf("app/feature/reader", "$base.featureplayer") + importsOf("app/feature/reader", "$base.featuresubscriptions") + importsOf("app/feature/reader", "$base.featuresettings") +
            importsOf("app/feature/player", "$base.desktop") + importsOf("app/feature/player", "$base.featurereader") + importsOf("app/feature/player", "$base.featuresubscriptions") + importsOf("app/feature/player", "$base.featuresettings") +
            importsOf("app/feature/subscriptions", "$base.desktop") + importsOf("app/feature/subscriptions", "$base.featurereader") + importsOf("app/feature/subscriptions", "$base.featureplayer") +
            importsOf("app/feature/settings", "$base.desktop") + importsOf("app/feature/settings", "$base.featurereader") + importsOf("app/feature/settings", "$base.featureplayer") +
            importsOf("app/feature/settings", "$base.featuresubscriptions") + importsOf("app/feature/subscriptions", "$base.featuresettings") +
            importsOf("app/sharedUI", "$base.desktop")
        assertNone("extension-api < sharedLogic < ui-core < the feature modules < sharedUI < the apps", found)
    }

    // why: #1016, the shared UI core is its own Gradle module; core code never imports a feature or the shell, which would make a cycle
    @Test fun uiCoreOwnsTheSharedPackagesAndImportsOnlyThem() {
        val corePackages = listOf("$base.sharedui.core", "$base.sharedui.detail", "$base.sharedui.itemdialogs", "$base.sharedui.filter")
        fun String?.inCore() = this != null && corePackages.any { this == it || startsWith("$it.") }
        // why: test source sets stay in the modules that test the code, so only main files are held to the module boundary
        val misplaced = project.files.filter { f -> mainSets.any { it in f.path } && f.packagee?.name.inCore() && "/app/ui-core/" !in f.path }
            .map { "${it.path.substringAfterLast("/")}: ${it.packagee?.name}" }
        val allowed = corePackages + "$base.uicore.resources"
        val imports = project.files.filter { "/app/ui-core/" in it.path }.flatMap { f ->
            f.imports.filter { i ->
                i.name.startsWith("$base.sharedui.") && allowed.none { p -> i.name == p || i.name.startsWith("$p.") }
            }.map { "${f.name}: ${it.name}" }
        }
        assertNone("files of sharedui.core, sharedui.detail, sharedui.itemdialogs and sharedui.filter live only in ui-core, and ui-core imports no feature or shell", misplaced + imports)
    }

    // why: #1249, the comic and book readers are their own Gradle module; reader and book never import another feature or the shell, which would make a cycle
    @Test fun featureReaderOwnsTheReaderAndBookPackagesAndImportsOnlyThem() {
        val readerPackages = listOf("$base.sharedui.reader", "$base.sharedui.book")
        fun String?.inReader() = this != null && readerPackages.any { this == it || startsWith("$it.") }
        val misplaced = project.files.filter { f -> mainSets.any { it in f.path } && f.packagee?.name.inReader() && "/app/feature/reader/" !in f.path }
            .map { "${it.path.substringAfterLast("/")}: ${it.packagee?.name}" }
        val allowed = listOf("$base.sharedui.core", "$base.sharedui.detail", "$base.sharedui.itemdialogs", "$base.sharedui.filter", "$base.sharedui.reader", "$base.sharedui.book", "$base.uicore.resources", "$base.featurereader.resources")
        val imports = project.files.filter { "/app/feature/reader/" in it.path }.flatMap { f ->
            f.imports.filter { i ->
                (i.name.startsWith("$base.sharedui.") || featureResourcePackages.any { r -> i.name == r || i.name.startsWith("$r.") }) &&
                    allowed.none { p -> i.name == p || i.name.startsWith("$p.") }
            }.map { i -> "${f.name}: ${i.name}" }
        }
        assertNone("files of sharedui.reader and sharedui.book live only in :app:feature:reader, and :app:feature:reader imports no feature or shell", misplaced + imports)
    }

    // why: #1252, the player and watch together screens are their own Gradle module; player and watch never import another feature or the shell, which would make a cycle
    @Test fun featurePlayerOwnsThePlayerAndWatchPackagesAndImportsOnlyThem() {
        val playerPackages = listOf("$base.sharedui.player", "$base.sharedui.watch")
        fun String?.inPlayer() = this != null && playerPackages.any { this == it || startsWith("$it.") }
        val misplaced = project.files.filter { f -> mainSets.any { it in f.path } && f.packagee?.name.inPlayer() && "/app/feature/player/" !in f.path }
            .map { "${it.path.substringAfterLast("/")}: ${it.packagee?.name}" }
        val allowed = listOf("$base.sharedui.core", "$base.sharedui.detail", "$base.sharedui.itemdialogs", "$base.sharedui.filter", "$base.sharedui.player", "$base.sharedui.watch", "$base.uicore.resources", "$base.featureplayer.resources")
        val imports = project.files.filter { "/app/feature/player/" in it.path }.flatMap { f ->
            f.imports.filter { i ->
                (i.name.startsWith("$base.sharedui.") || featureResourcePackages.any { r -> i.name == r || i.name.startsWith("$r.") }) &&
                    allowed.none { p -> i.name == p || i.name.startsWith("$p.") }
            }.map { i -> "${f.name}: ${i.name}" }
        }
        assertNone("files of sharedui.player and sharedui.watch live only in :app:feature:player, and :app:feature:player imports no feature or shell", misplaced + imports)
    }

    // why: #1254, the subscriptions and media link screens are their own Gradle module; subscriptions and medialink never import another feature or the shell, which would make a cycle
    @Test fun featureSubscriptionsOwnsTheSubscriptionsAndMedialinkPackagesAndImportsOnlyThem() {
        val subscriptionPackages = listOf("$base.sharedui.subscriptions", "$base.sharedui.medialink")
        fun String?.inSubscriptions() = this != null && subscriptionPackages.any { this == it || startsWith("$it.") }
        val misplaced = project.files.filter { f -> mainSets.any { it in f.path } && f.packagee?.name.inSubscriptions() && "/app/feature/subscriptions/" !in f.path }
            .map { "${it.path.substringAfterLast("/")}: ${it.packagee?.name}" }
        val allowed = listOf("$base.sharedui.core", "$base.sharedui.detail", "$base.sharedui.itemdialogs", "$base.sharedui.filter", "$base.sharedui.subscriptions", "$base.sharedui.medialink", "$base.uicore.resources", "$base.featuresubscriptions.resources")
        val imports = project.files.filter { "/app/feature/subscriptions/" in it.path }.flatMap { f ->
            f.imports.filter { i ->
                (i.name.startsWith("$base.sharedui.") || featureResourcePackages.any { r -> i.name == r || i.name.startsWith("$r.") }) &&
                    allowed.none { p -> i.name == p || i.name.startsWith("$p.") }
            }.map { i -> "${f.name}: ${i.name}" }
        }
        assertNone("files of sharedui.subscriptions and sharedui.medialink live only in :app:feature:subscriptions, and :app:feature:subscriptions imports no feature or shell", misplaced + imports)
    }

    @Test fun featureSettingsOwnsTheSettingsPackageAndImportsOnlyIt() {
        val settingsPackages = listOf("$base.sharedui.settings")
        fun String?.inSettings() = this != null && settingsPackages.any { this == it || startsWith("$it.") }
        val misplaced = project.files.filter { f -> mainSets.any { it in f.path } && f.packagee?.name.inSettings() && "/app/feature/settings/" !in f.path }
            .map { "${it.path.substringAfterLast("/")}: ${it.packagee?.name}" }
        val allowed = listOf("$base.sharedui.core", "$base.sharedui.detail", "$base.sharedui.itemdialogs", "$base.sharedui.filter", "$base.sharedui.settings", "$base.uicore.resources", "$base.featuresettings.resources")
        val imports = project.files.filter { "/app/feature/settings/" in it.path }.flatMap { f ->
            f.imports.filter { i ->
                (i.name.startsWith("$base.sharedui.") || featureResourcePackages.any { r -> i.name == r || i.name.startsWith("$r.") }) &&
                    allowed.none { p -> i.name == p || i.name.startsWith("$p.") }
            }.map { i -> "${f.name}: ${i.name}" }
        }
        assertNone("files of sharedui.settings live only in :app:feature:settings, and :app:feature:settings imports no feature or shell", misplaced + imports)
    }

    // why: #2402, the desktop app and the harness drive the same web engines, and the harness takes nothing else of the app
    @Test fun desktopWebViewIsSharedByTheDesktopAppAndTheHarness() {
        val engines = "$base.desktop.webview"
        fun KoFileDeclaration.isIn(module: String) = path.contains("/$module/src/")
        val misplaced = project.files.filter { it.packagee?.name?.within(engines) == true && !it.isIn("app/desktop-webview") }.map { it.path }
        val allowed = listOf(engines, "$base.sharedlogic", "$base.extensionapi")
        val up = importsOf("app/desktop-webview", base).filter { found -> allowed.none { found.substringAfter(": ").within(it) } }
        val users = project.files.filter { f -> f.imports.any { it.name.within(engines) } && listOf("app/desktop-webview", "app/desktopApp", "harness").none { f.isIn(it) } }.map { it.path }
        val app = importsOf("harness", "$base.desktop").filterNot { it.substringAfter(": ").within(engines) } + importsOf("harness", "$base.sharedui")
        assertNone("the WebView drivers live only in desktop-webview, over sharedLogic, for desktopApp and harness", misplaced + up + users + app)
    }

    /** ADR 0002: a source file's directory is its package relative to the module's base package. */
    @Test fun sourceDirectoriesOmitThePackagePrefix() {
        // why: :testing declares the packages of the code it fakes, to reach its internal members; :architecture is not listed, its tests sit in no module's package
        val modulePackages = mapOf(
            "extension-api" to "$base.extensionapi",
            "core/sharedLogic" to "$base.sharedlogic",
            "app/ui-core" to "$base.sharedui",
            "app/feature/reader" to "$base.sharedui",
            "app/feature/player" to "$base.sharedui",
            "app/feature/subscriptions" to "$base.sharedui",
            "app/feature/settings" to "$base.sharedui",
            "app/sharedUI" to "$base.sharedui",
            "app/androidApp" to base,
            "app/desktop-webview" to "$base.desktop.webview",
            "app/desktopApp" to "$base.desktop",
            "app/iosApp" to "$base.ios",
            "harness" to "$base.harness",
        )
        val found = project.files.mapNotNull { f ->
            val (module, rest) = Regex("""/((?:app/feature/|app/|core/)?[^/]+)/src/[^/]+/kotlin/(.*)$""").find(f.path)?.destructured ?: return@mapNotNull null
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
        val modules = listOf("/app/ui-core/", "/app/feature/reader/", "/app/feature/player/", "/app/feature/subscriptions/", "/app/feature/settings/", "/app/sharedUI/", "/app/androidApp/", "/app/desktopApp/", "/app/iosApp/")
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
        val appEntry = setOf("App", "AppModule", "AppViewModel", "UiModule", "AppViewModelTest", "KoinModulesTest", "StringResourcesTest", "TestHost", "TestHost.jvm", "TestHost.android", "TestHost.jvmShared")
        val found = project.files.filter { f ->
            val pkg = f.packagee?.name
            (pkg == "$base.sharedui" && f.name !in appEntry) || pkg == "$base.sharedlogic.library" || pkg?.startsWith("$base.sharedlogic.library.") == true
        }.map { "${it.packagee?.name}: ${it.name}" }
        assertNone("put the file in its feature package (sharedlogic.<feature>, sharedui.<feature>), or in core when several features share it", found)
    }

    /** ADR 0002: the Room database is one package, so it can become a module of its own. */
    @Test fun roomLivesInTheDatabasePackage() {
        val database = "$base.sharedlogic.database"
        val annotations = setOf("Entity", "Dao", "Database", "DatabaseView", "Fts3", "Fts4")
        val parents = listOf("AutoMigrationSpec", "Migration")
        // why: Room's documented `val M = object : Migration(1, 2) { ... }` has no declared type
        val anonymous = Regex("""=\s*object\s*:\s*(?:AutoMigrationSpec|Migration)\b""")
        val found = project.files.filter { f -> mainSets.any { it in f.path } && f.packagee?.name != database }.flatMap { f ->
            (f.classes() + f.interfaces() + f.objects()).filter { c -> c.annotations.any { it.name in annotations } || parents.any { c.hasParentWithName(it) } }
                .map { "${f.name}: ${it.name}" } +
                f.functions().filter { fn -> fn.annotations.any { it.name == "TypeConverter" } }.map { "${f.name}: ${it.name}" } +
                f.properties().filter { it.type?.name == "Migration" || anonymous.containsMatchIn(it.text) }.map { "${f.name}: ${it.name}" }
        }
        assertNone("Room entities, DAOs, converters and migrations go in sharedlogic.database", found)
    }

    // why: #1699, a service beside a video can be replaced or join another one without a change outside integrations and the Koin list that names it
    @Test fun onlyKoinNamesTheVideoServices() {
        val services = listOf("SponsorBlock", "AniSkip", "ReturnYouTubeDislike").map { "$base.sharedlogic.integrations.$it" }
        val main = project.files.filter { f -> mainSets.any { it in f.path } }
        val classes = main.filter { it.packagee?.name == "$base.sharedlogic.integrations" }.flatMap { f -> f.classes().map { "$base.sharedlogic.integrations.${it.name}" } }
        assertNone("a service this rule names is gone: update its list", services - classes.toSet())
        val found = main.filter { "/core/sharedLogic/src/nonWebMain/kotlin/di/" !in it.path }.flatMap { f -> f.imports.filter { i -> i.name in services || i.name.startsWith("$base.sharedlogic.integrations.parse") }.map { "${f.name}: ${it.name}" } }
        assertNone("ask for a SegmentProvider or the VoteProvider, not for the service behind it or its response parser (ADR 0005)", found)
    }

    // why: #1700, a tracker is reached through Tracker; AniSkip alone asks AniList's client, for the MyAnimeList id only AniList knows
    @Test fun onlyTheTrackersPackageCallsATrackersClient() {
        val clients = listOf("AniListClient", "MalClient").map { "$base.sharedlogic.trackers.$it" }
        val main = project.files.filter { f -> mainSets.any { it in f.path } }
        val classes = main.filter { it.packagee?.name == "$base.sharedlogic.trackers" }.flatMap { f -> f.classes().map { "$base.sharedlogic.trackers.${it.name}" } }
        assertNone("a client this rule names is gone: update its list", clients - classes.toSet())
        val found = main.filter { !it.path.endsWith("/integrations/AniSkip.kt") }.flatMap { f -> f.imports.filter { it.name in clients }.map { "${f.name}: ${it.name}" } }
        assertNone("ask Trackers for the service's Tracker, not its client (ADR 0005)", found)
    }

    /**
     * ADR 0002: core holds only what several features share. A file of `sharedui.core` or `sharedlogic.core` (or a subpackage), in any
     * main source set, is used by main code of at least two features (the package after `sharedlogic.` or `sharedui.`; the sharedUI
     * root and the apps are one, "app"), or by a core file that is. An `actual` is judged with its `expect` file (same name without
     * `.android`, `.jvm`, `.jvmShared`, `.nonWeb`, `.skia` or `.ios`), and what a platform file offers counts as one with it. A Koin module (`*Module`) and
     * the apps' platform wiring (`Platform.android.kt`, `Platform.jvm.kt`, `Platform.ios.kt`) are exempt, and a ViewModel belongs to its destination, never to core.
     */
    @Test fun coreHoldsOnlyWhatSeveralFeaturesShare() {
        val corePackages = listOf("$base.sharedlogic.core", "$base.sharedui.core")
        fun String?.inCore() = this != null && corePackages.any { this == it || startsWith("$it.") }
        val files = project.files.filter { f -> mainSets.any { it in f.path } && "/testing/src/" !in f.path }
        val coreFiles = files.filter { it.packagee?.name.inCore() }
        val commonCore = coreFiles.count { "/src/commonMain/" in it.path }
        assertTrue(commonCore > 10, "found only $commonCore commonMain core files: is the source path right?")
        val feature = Regex("""^${Regex.escape(base)}\.shared(?:logic|ui)\.(\w+)""")
        fun KoFileDeclaration.feature() = feature.find(packagee?.name.orEmpty())?.groupValues?.get(1) ?: "app"

        // the names a file offers: its non-private top-level declarations (a local one is not reachable from outside)
        fun KoFileDeclaration.offered(): Set<String> {
            val declared: List<KoNameProvider> = classes(includeNested = false, includeLocal = false) + interfaces(includeNested = false) +
                objects(includeNested = false) + functions(includeNested = false, includeLocal = false) +
                properties(includeNested = false) + typeAliases
            return declared.filterNot { it is KoVisibilityModifierProvider && it.hasPrivateModifier }.map { it.name }.toSet()
        }
        // a unit is a file with its platform actuals, so an actual follows its expect
        val platformSuffix = Regex("""\.(?:android|jvmShared|jvm|nonWeb|skia|ios)$""")
        val common = coreFiles.filter { "/src/commonMain/" in it.path }
        fun KoFileDeclaration.unitKey(): String {
            val module = path.substringBefore("/src/")
            val own = "$module/${packagee?.name}/${name.replace(platformSuffix, "")}"
            if ("/src/commonMain/" in path || common.any { it.path.substringBefore("/src/") == module && "$module/${it.packagee?.name}/${it.name}" == own }) return own
            // an actual in a file of its own name goes with the common file that declares its expect
            val names = offered()
            val expect = common.firstOrNull { it.path.substringBefore("/src/") == module && it.packagee?.name == packagee?.name && it.offered().any { n -> n in names } }
            return expect?.let { "$module/${it.packagee?.name}/${it.name}" } ?: own
        }
        val units = coreFiles.groupBy { it.unitKey() }.values.toList()
        val offers = units.associateWith { u -> u.flatMap { it.offered() }.toSet() }
        fun KoFileDeclaration.imports(pkg: String, names: Set<String>) = imports.any { i ->
            val inner = i.name.removePrefix("$pkg.").takeIf { i.name.startsWith("$pkg.") } ?: return@any false
            inner == "*" || inner.substringBefore('.') in names
        }

        val consumers = units.associateWith { u ->
            files.filter { m -> !m.packagee?.name.inCore() && u.any { f -> m.imports(f.packagee!!.name, offers.getValue(u)) } }
                .map { it.feature() }.toMutableSet()
        }
        val text = coreFiles.associateWith { commentsAndStrings.replace(it.text, " ") }
        // a core file that other core files use is as shared as their users
        val users = units.associateWith { u ->
            val names = offers.getValue(u)
            val word = Regex("""\b(?:${names.joinToString("|") { Regex.escape(it) }})\b""")
            units.filter { v -> v != u && names.isNotEmpty() && v.none { it.name.endsWith("Module") } && v.any { word.containsMatchIn(text.getValue(it)) } }
        }
        do {
            var grew = false
            for ((u, us) in users) for (v in us) grew = consumers.getValue(u).addAll(consumers.getValue(v)) || grew
        } while (grew)

        // why: `Platform.android.kt` and `Platform.jvm.kt` are each app's own platform wiring (androidSyncHost, desktopSyncHost), used by that app and by no feature
        val single = units.filter { u ->
            u.none { f -> f.name.endsWith("Module") || f.name.substringBefore('.') == "Platform" } && offers.getValue(u).isNotEmpty() && consumers.getValue(u).size < 2
        }.map { u -> "${u.first().packagee?.name}.${u.first().name} (used by ${consumers.getValue(u).ifEmpty { setOf("nothing") }.joinToString()})" }
        assertNone("move the file to the one feature package that uses it, or delete it", single)
        val viewModels = coreFiles.flatMap { f -> f.classes().filter { it.hasParentWithName("ViewModel", indirectParents = true) }.map { "${f.name}: ${it.name}" } }
        assertNone("a ViewModel belongs to its destination's feature package, not core", viewModels)
    }

    @Test fun fakesLiveInTheTestingModule() {
        val found = project.classes(includeNested = true)
            .filter { it.name.startsWith("Fake") && !it.containingFile.path.contains("/testing/src/") }
            .map { "${it.containingFile.name}: ${it.name}" }
        assertNone("a Fake* class belongs in :testing", found)
    }

    // why: ADR 0027, only an adapter knows its tool, so replacing one stays inside these files; a longer list is a decision a reviewer sees.
    // A prefix here is a library, its value the paths it may be used in (a file, or a directory ending in a slash)
    private val outsideLibraries = mapOf(
        "androidx.biometric" to listOf("app/androidApp/src/main/kotlin/lock/AndroidOsAuth.kt"),
        "androidx.camera" to listOf("app/androidApp/src/main/kotlin/scan/ScanActivity.kt"),
        "androidx.media3" to listOf("app/androidApp/src/main/kotlin/player/", "app/androidApp/src/main/kotlin/book/BookSpeechService.kt", "app/androidApp/src/main/kotlin/download/AndroidDownloadHost.kt"),
        "androidx.webkit" to listOf("app/androidApp/src/main/kotlin/webview/"),
        "androidx.work" to listOf("app/androidApp/src/main/kotlin/download/", "app/androidApp/src/main/kotlin/notify/AndroidUploads.kt"),
        "com.dokar.quickjs" to listOf("core/sharedLogic/src/nonWebMain/kotlin/extension/Runtime.nonWeb.kt"),
        "com.fleeksoft.ksoup" to listOf(
            "core/sharedLogic/src/nonWebMain/kotlin/backup/MalImport.nonWeb.kt",
            "core/sharedLogic/src/commonMain/kotlin/backup/Opml.kt",
            "core/sharedLogic/src/commonMain/kotlin/book/",
            "core/sharedLogic/src/commonMain/kotlin/download/DashSegments.kt",
            "core/sharedLogic/src/commonMain/kotlin/extension/ChallengeDetector.kt",
            "core/sharedLogic/src/commonMain/kotlin/feed/Rss.kt",
            "core/sharedLogic/src/commonMain/kotlin/subtitle/Convert.kt",
            "core/sharedLogic/src/nonWebMain/kotlin/extension/Runtime.nonWeb.kt",
        ),
        "com.frostwire" to listOf("core/sharedLogic/src/jvmSharedMain/kotlin/torrent/JlibtorrentEngine.jvmShared.kt"),
        "com.github.panpf.zoomimage" to listOf("app/feature/reader/src/commonMain/kotlin/reader/PageRequests.kt", "app/feature/reader/src/commonMain/kotlin/reader/PagedReader.kt"),
        "com.google.common" to listOf("app/androidApp/src/main/kotlin/player/"),
        "com.google.zxing" to listOf(
            "app/androidApp/src/main/kotlin/scan/ScanActivity.kt",
            "app/feature/settings/src/jvmSharedMain/kotlin/settings/QrImage.jvmShared.kt",
            "app/ui-core/src/jvmSharedMain/kotlin/core/QrCode.jvmShared.kt",
        ),
        "com.guyuuan.kmp.mpv" to listOf("app/desktopApp/src/main/kotlin/player/", "app/iosApp/src/iosMain/kotlin/player/"),
        "com.materialkolor" to listOf("app/ui-core/src/commonMain/kotlin/core/Theme.kt", "app/ui-core/src/commonMain/kotlin/detail/DetailBackdrop.kt"),
        "com.mikepenz.aboutlibraries" to listOf("app/feature/settings/src/commonMain/kotlin/settings/AboutSettings.kt"),
        "com.sun.jna" to listOf(
            "app/desktop-webview/src/main/kotlin/",
            "app/desktopApp/src/main/kotlin/awake/",
            "app/desktopApp/src/main/kotlin/DesktopDiagnostics.kt",
            "app/desktopApp/src/main/kotlin/Main.kt",
            "app/desktopApp/src/main/kotlin/player/",
            "app/desktopApp/src/main/kotlin/secrets/",
            "app/desktopApp/src/main/kotlin/voice/",
        ),
        "com.traneptora.jxlatte" to listOf("app/ui-core/src/jvmMain/kotlin/core/JavaImageDecoder.jvm.kt"),
        "dev.g000sha256" to listOf("core/sharedLogic/src/jvmSharedMain/kotlin/telegram/TdlTelegramClient.jvmShared.kt"),
        "dev.whyoleg.cryptography" to listOf("core/sharedLogic/src/iosMain/kotlin/crypto/", "core/sharedLogic/src/iosMain/kotlin/sync/Identity.ios.kt"),
        "io.github.vinceglb.filekit" to listOf(
            "app/feature/reader/src/commonMain/kotlin/book/BookNotes.kt",
            "app/feature/reader/src/commonMain/kotlin/book/CustomFonts.kt",
            "app/feature/settings/src/commonMain/kotlin/settings/CrashReportsUi.kt",
            "app/feature/settings/src/commonMain/kotlin/settings/DataSettings.kt",
            "app/feature/settings/src/commonMain/kotlin/settings/DeviceTranslationScreen.kt",
            "app/feature/settings/src/commonMain/kotlin/settings/FileImports.kt",
            "app/feature/settings/src/commonMain/kotlin/settings/NetworkSettings.kt",
            "app/feature/settings/src/commonMain/kotlin/settings/TrackerSettings.kt",
            "app/feature/settings/src/commonMain/kotlin/settings/VoiceTypingScreen.kt",
            "app/sharedUI/src/commonMain/kotlin/extension/ManualInstall.kt",
            "app/sharedUI/src/commonMain/kotlin/library/LibraryScreen.kt",
            "app/sharedUI/src/commonMain/kotlin/queue/QueueScreen.kt",
            "app/sharedUI/src/commonMain/kotlin/torrents/AddTorrent.kt",
            "app/ui-core/src/commonMain/kotlin/core/CoverViewer.kt",
        ),
        "javax.jmdns" to listOf("core/sharedLogic/src/jvmSharedMain/kotlin/sync/MdnsDiscovery.jvmShared.kt"),
        "okhttp3" to listOf(
            "app/androidApp/src/main/kotlin/player/Media3Engine.kt",
            "app/desktopApp/src/main/kotlin/SessionMediaBridge.kt",
            "app/desktopApp/src/main/kotlin/download/DownloadBridge.kt",
            "app/desktopApp/src/main/kotlin/player/",
            "core/sharedLogic/src/jvmSharedMain/kotlin/extension/PublicOnlyDns.jvmShared.kt",
            "core/sharedLogic/src/jvmSharedMain/kotlin/network/",
            "core/sharedLogic/src/jvmSharedMain/kotlin/sync/OkHttpRelayClients.jvmShared.kt",
        ),
        "org.bouncycastle" to listOf("harness/src/main/kotlin/Harness.kt", "core/sharedLogic/src/jvmSharedMain/kotlin/crypto/", "core/sharedLogic/src/jvmSharedMain/kotlin/sync/Identity.jvmShared.kt"),
        "org.freedesktop.dbus" to listOf("app/desktopApp/src/main/kotlin/Inhibit.kt", "app/desktopApp/src/main/kotlin/SessionBus.kt", "app/desktopApp/src/main/kotlin/secrets/LinuxSecretVault.kt", "app/desktopApp/src/main/kotlin/tray/"),
        "org.glavo.avif" to listOf("app/ui-core/src/jvmMain/kotlin/core/JavaImageDecoder.jvm.kt"),
        "org.intellij.markdown" to listOf("core/sharedLogic/src/commonMain/kotlin/book/Markdown.kt"),
    )

    // why: the foundations of ADR 0027, then what comes with the language, the JDK, Android and iOS
    private val foundations = listOf(
        "androidx.activity", "androidx.annotation", "androidx.compose", "androidx.core", "androidx.fragment", "androidx.lifecycle", "androidx.navigation3", "androidx.navigationevent",
        "androidx.room", "androidx.savedstate", "androidx.sqlite", "androidx.window", "coil3", "io.ktor", "kotlinx", "okio", "org.jetbrains.compose", "org.jetbrains.skia", "org.koin",
        "android", "cnames", "com.sun.net", "java", "javax", "kotlin", "org.w3c.dom", "org.xml.sax", "platform",
    )

    private fun String.within(prefix: String) = this == prefix || startsWith("$prefix.")

    /** `paneDirective` is Material's directive with the focus it moves to a page turned off where that would open the keyboard (docs/ui.md). */
    @Test fun paneScaffoldsDoNotOpenTheKeyboard() {
        // why: Material's builder, constructor, default and copy leave that focus on, and so does a navigator given no directive
        val turnsFocusOn = Regex(
            """calculatePaneScaffoldDirective|PaneScaffoldDirective(\.Default\b|\()|[dD]irective(\([^\n]*\))?\s*\.copy\(""" +
                """|remember(ListDetail|Supporting)PaneScaffoldNavigator(<[^>]*>)?\((?!\s*scaffoldDirective\s*=)""",
        )
        val found = project.files.filter { f -> mainSets.any { f.path.contains(it) } && f.name != "AdaptiveLayout" }
            .filter { turnsFocusOn.containsMatchIn(it.text.replace(commentsAndStrings, "")) }
            .map { it.name }
        assertNone("build and change the directive of a pane scaffold with paneDirective", found)
    }

    @Test fun outsideLibrariesStayInTheirAdapters() {
        val apps = listOf("app/androidApp", "app/desktop-webview", "app/desktopApp", "app/iosApp", "core/sharedLogic", "app/sharedUI", "app/ui-core", "app/feature/reader", "app/feature/player", "app/feature/subscriptions", "app/feature/settings", "extension-api", "harness")
        val files = project.files.mapNotNull { f ->
            val path = apps.firstNotNullOfOrNull { app -> f.path.substringAfterLast("/$app/src/", "").ifEmpty { null }?.let { "$app/src/$it" } }
            path?.takeIf { mainSets.any { set -> set in it } }?.let { it to f }
        }
        assertTrue(files.size > 500, "found only ${files.size} files: is the source path right?")

        val unknown = files.flatMap { (path, f) ->
            f.imports.map { it.name }.filter { i -> !i.within(base) && (outsideLibraries.keys + foundations).none { i.within(it) } }.map { "$path: $it" }
        }
        assertNone("a new outside library goes behind an interface of ours, and its files in outsideLibraries (ADR 0027)", unknown)

        // why: a fully qualified name uses a library as much as an import does
        val use = outsideLibraries.keys.associateWith { Regex("""(?<![\w.])${Regex.escape(it)}\.""") }
        val used = files.flatMap { (path, f) ->
            val code = commentsAndStrings.replace(f.text, " ")
            use.filterValues { it.containsMatchIn(code) }.keys.map { it to path }
        }
        fun String.holds(path: String) = if (endsWith("/")) path.startsWith(this) else path == this
        val stray = used.filter { (library, path) -> outsideLibraries.getValue(library).none { it.holds(path) } }.map { (library, path) -> "$path: $library" }
        assertNone("only the adapter knows its tool: go through the app's own interface (ADR 0027)", stray)

        val stale = outsideLibraries.flatMap { (library, homes) -> homes.filter { home -> used.none { (l, path) -> l == library && home.holds(path) } }.map { "$library: $it" } }
        assertNone("a path that no longer uses the library leaves outsideLibraries", stale)
    }

    // why: Android may answer ::1, and every loopback server of the app is handed out as 127.0.0.1
    @Test fun loopbackServersNameTheirAddress() {
        val found = project.files.filter { f -> mainSets.any { it in f.path } && "getLoopbackAddress" in commentsAndStrings.replace(f.text, " ") }.map { it.path }
        assertNone("bind and dial 127.0.0.1 by its number, not InetAddress.getLoopbackAddress()", found)
    }

    @Test fun noMockingLibraryIsImported() {
        val found = project.files.flatMap { f ->
            f.imports.filter { i -> listOf("io.mockk", "org.mockito", "org.easymock").any(i.name::startsWith) }.map { "${f.name}: ${it.name}" }
        }
        assertNone("tests use fakes from :testing, not mocks", found)
    }

    // why: runBlocking blocks a thread and exists only on the JVM and Android; common code suspends or launches in an injected scope, and a platform's blocking thread bridges in its own source set
    @Test fun commonMainNeverBlocksOnACoroutine() {
        val files = project.files.filter { "/src/commonMain/" in it.path || "/src/nonWebMain/" in it.path }
        assertTrue(files.size > 100, "found only ${files.size} files: is the source path right?")
        val call = Regex("""\brunBlocking\b""")
        val found = files.filter { f -> call.containsMatchIn(commentsAndStrings.replace(f.text, " ")) }.map { "${it.moduleName}: ${it.name}" }
        assertNone("suspend, or launch in an injected CoroutineScope, instead of runBlocking in commonMain or nonWebMain", found)
    }

    // why: a coroutine on a scope nobody holds cannot be cancelled. One that fails has to reach the platform's own handler, which saves a crash
    // report and on Android ends the app: with a handler of its own the app would go on with whatever followed the proxy, the lock or sync dead
    @Test fun scopesHaveAnOwnerAndNoHandlerOfTheirOwn() {
        val files = project.files.filter { f -> mainSets.any { it in f.path } && "/testing/" !in f.path && "/spikes/" !in f.path }.associateWith { commentsAndStrings.replace(it.text, " ") }
        assertTrue(files.size > 500, "found only ${files.size} files: is the source path right?")
        val unheld = Regex("""\bGlobalScope\b|\b(?:MainScope|CoroutineScope)\((?:[^()]|\([^()]*\))*\)\s*\.(?:launch|async)\b""")
        assertNone("launch in an injected CoroutineScope, or keep the scope in a property and cancel it", files.filterValues { unheld.containsMatchIn(it) }.keys.map { it.path })
        // why: the sockets' handler replaces the selector that failed, so nothing is left on a dead one
        val handled = files.filterValues { "CoroutineExceptionHandler" in it }.keys.map { it.path }.filterNot { it.endsWith("/network/KtorSockets.ios.kt") }
        assertNone("leave an exception nobody caught to the platform's handler", handled)
    }

    // why: detekt's InjectDispatcher does not see the iOS source sets; a dispatcher comes from the graph or a parameter whose default it is
    @Test fun iosCodeTakesItsDispatchers() {
        val files = project.files.filter { "/src/iosMain/" in it.path }
        assertTrue(files.size > 50, "found only ${files.size} files: is the source path right?")
        val hardCoded = Regex("""(?<!: CoroutineDispatcher = )\bDispatchers\.(?:IO|Default)\b""")
        // why: one object per process, since its selector holds a thread, so nothing builds it with a dispatcher
        val found = files.filter { !it.path.endsWith("/network/KtorSockets.ios.kt") && hardCoded.containsMatchIn(commentsAndStrings.replace(it.text, " ")) }
        assertNone("take the dispatcher from Koin or as a parameter", found.map { it.path })
    }

    // why: Kotlin 2.4.21 crashes when it links iOS (#1625): for each suspend function or lambda it reads the annotations of the extension receiver's
    // class and supertypes, looking for RestrictsSuspension, and throws on an annotation inside another, as in @Database(autoMigrations =
    // [AutoMigration(1, 2)]) or @Entity(indices = [Index("a")]). The klib compiles, so only a Mac shows it. As a parameter the same class is fine
    @Test fun noSuspendReceiverHasAnAnnotationInsideAnother() {
        val nested = Regex("""[(\[,=]\s*(?:\w+\.)*[A-Z]\w*\s*\(""")
        val classes = project.classes(includeNested = true) + project.interfaces(includeNested = true)
        val refused = classes.filter { c -> c.annotations.any { nested.containsMatchIn(commentsAndStrings.replace(it.text, " ")) } }.map { it.name }.toMutableSet()
        assertTrue(refused.containsAll(listOf("TybaDatabase", "Bookmark")), "found only $refused: is the nested annotation still told apart?")
        do {
            val grew = refused.addAll(classes.filter { c -> c.parents().any { it.name.substringBefore('<') in refused } }.map { it.name })
        } while (grew)
        // why: ios.yml links the common tests of these two modules, and of no other, for the simulator (#1934)
        val linked = listOf("/src/commonMain/", "/src/nonWebMain/", "/src/skiaMain/", "/src/iosMain/", "/src/iosTest/", "/core/sharedLogic/src/commonTest/", "/extension-api/src/commonTest/")
        val files = project.files.filter { f -> linked.any { it in f.path } }
        val receiver = Regex("""\bsuspend\s+(?:inline\s+)?(?:fun\s+)?(?:<[^>]*>\s*)?(?:\w+\.)*?([A-Z]\w*)(?:<[^()]*>)?\??\.(?:\(|`?\w+`?\s*\()""")
        val found = files.flatMap { f -> receiver.findAll(commentsAndStrings.replace(f.text, " ")).filter { it.groupValues[1] in refused }.map { "${f.name}: ${it.value}" } }
        assertNone("the iOS link crashes on a suspend function with this receiver: take it as the first parameter", found)
    }

    // why: the Kotlin docs keep expect/actual for small stateless functions and call expected classes Beta; a platform service with state or
    // dependencies is an interface in commonMain whose implementation the platform's Koin module binds, with a fake in :testing (ADR 0002).
    // Room's KMP setup makes TybaDatabaseConstructor the one expected type. The rule rejects the three forms it can tell from a declaration:
    // an expect type, an expect fun that reads the Koin graph through a Scope, and the factory form, an expect fun that returns a service,
    // which is an interface a class in :testing fakes; a hash, a zip reader or a map an expect fun returns is a value, not a service.
    // A new service written as an expect fun before its fake exists slips past the third form
    @Test fun noExpectTypeAndNoExpectFunIsAService() {
        val expectFunctions = project.functions().filter { it.hasExpectModifier }
        assertTrue(expectFunctions.size > 50, "found only ${expectFunctions.size} expect functions: is the project root right?")
        // why: UiTest is no service but the base class whose Android host actual carries Robolectric's runner (JUnit 4 inherits @RunWith), the one way a commonTest class gets one
        val runnerBase = { c: KoClassDeclaration -> c.name == "UiTest" && c.path.endsWith("/app/sharedUI/src/commonTest/kotlin/TestHost.kt") }
        val types = project.classes(includeNested = true).filter { it.hasExpectModifier && !runnerBase(it) }.map { "${it.containingFile.name}: ${it.name}" } +
            project.interfaces(includeNested = true).filter { it.hasExpectModifier }.map { "${it.containingFile.name}: ${it.name}" } +
            project.objects(includeNested = true).filter { it.hasModifier(KoModifier.EXPECT) && it.parents().none { p -> p.name.substringBefore('<') == "RoomDatabaseConstructor" } }.map { "${it.containingFile.name}: ${it.name}" }
        assertNone("declare a platform service as an interface the platform Koin module binds, not an expect type", types)
        val reaching = expectFunctions.filter { f -> (listOfNotNull(f.receiverType?.name) + f.parameters.map { it.type.name }).any { it == "Scope" } }.map { it.where() }
        assertNone("an expect fun that reads the Koin graph is a service: bind it in the platform Koin module instead", reaching)
        val faked = project.classes(includeNested = true).filter { "/testing/src/" in it.containingFile.path }.flatMap { c -> c.parents().map { it.name.substringBefore('<') } }.toSet()
        val services = project.interfaces(includeNested = true).map { it.name }.filter { it in faked }.toSet()
        assertTrue(services.size > 5, "found only ${services.size} interfaces with a fake in :testing: is the testing path right?")
        val factories = expectFunctions.filter { f -> f.returnType?.name?.substringBefore('<')?.removeSuffix("?") in services }.map { it.where() }
        assertNone("an expect fun that returns a service the tests fake is a factory: bind the service in the platform Koin module instead", factories)
    }

    // why: a row written from a title string instead of a Setting would not be in the catalogue, so the search could not find it
    @Test fun noSettingsFileWritesARowFromAResourceTitle() {
        val rows = Regex("""\b(?:SwitchRow|ChoiceRow|ActionRow|SettingRow)\(\s*(?:stringResource\()?(?:CoreRes|ReaderRes|PlayerRes|SubscriptionsRes|SettingsRes|Res)\.string\.\w+""")
        val files = project.files.filter {
            (it.path.contains("/app/sharedUI/src/commonMain/") || it.path.contains("/app/ui-core/src/commonMain/") || it.path.contains("/app/feature/reader/src/commonMain/") || it.path.contains("/app/feature/player/src/commonMain/") || it.path.contains("/app/feature/subscriptions/src/commonMain/") || it.path.contains("/app/feature/settings/src/commonMain/")) &&
                (it.name.endsWith("Settings") || it.name == "Language")
        }
        assertTrue(files.size > 10, "found only ${files.size} files: is the source path right?")
        assertNone("build rows from Setting, not a resource title", files.flatMap { f -> rows.findAll(f.text).map { f.name + ": " + it.value.lines().joinToString(" ") }.toList() })
    }

    // why: collectAsState keeps collecting while a screen is in the background; the official guidance for Android and Compose Multiplatform is collectAsStateWithLifecycle (lifecycle-runtime-compose)
    @Test fun sharedUiCollectsFlowsWithLifecycle() {
        val collectAsState = Regex("""\bcollectAsState\b""")
        val files = project.files.filter { f -> ("/app/sharedUI/src/" in f.path || "/app/ui-core/src/" in f.path || "/app/feature/reader/src/" in f.path || "/app/feature/player/src/" in f.path || "/app/feature/subscriptions/src/" in f.path || "/app/feature/settings/src/" in f.path) && mainSets.any { f.path.contains(it) } }
        assertTrue(files.size > 100, "found only ${files.size} files: is the source path right?")
        val found = files.filter { collectAsState.containsMatchIn(it.text) }.map { it.path.substringAfter("/src/") }
        assertNone("collect flows with collectAsStateWithLifecycle, not collectAsState", found)
    }

    // why: the library's runComposeUiTest has no Main dispatcher, and collectAsStateWithLifecycle collects on Main.immediate, so a screen test on it passes after another test left
    // a Main set and fails when it runs alone. sharedUI's TestHost wrappers set Main before the screen, end the coroutines that ran on it and reset it after, so nothing a screen
    // test leaves running reaches a later test; only a test that sets Main itself may call the library's function (kotlinx-coroutines-test: setMain and resetMain per test)
    @Test fun screenTestsRunOnTheWrapperOrSetMainThemselves() {
        val library = Regex("""\bandroidx\.compose\.ui\.test\.(?:v2\.)?run(?:Desktop)?ComposeUiTest\b""")
        val setsMain = Regex("""\bsetMain\(""")
        // why: the wrapper is common and each test source set's actual (TestHost.jvm.kt, TestHost.android.kt) calls its platform's library function
        val testHost = Regex("""/app/(?:sharedUI|ui-core|feature/[a-z]+)/src/\w+Test/kotlin/TestHost(\.\w+)?\.kt$""")
        val code = project.files.associateWith { commentsAndStrings.replace(it.text, " ") }
        val users = code.filterValues { library.containsMatchIn(it) }
        assertTrue(users.size >= 3, "found only ${users.size} files on the library's runComposeUiTest: is the pattern right?")
        val found = users
            .filter { (f, text) -> !testHost.containsMatchIn(f.path) && !setsMain.containsMatchIn(text) }
            .map { (f, _) -> "${f.moduleName}: ${f.name}" }
        assertNone("call the wrapper of sharedUI's TestHost, or set Main yourself with setMain and resetMain", found)
    }

    // why: #1424, every card or row takes its art aspect from CardShape (through the item), never from a local literal or the old portrait constant
    @Test fun cardShapesComeFromCardShape() {
        val modules = listOf("/app/ui-core/", "/app/sharedUI/", "/app/feature/reader/", "/app/feature/player/", "/app/feature/subscriptions/", "/app/feature/settings/")
        val allowed = setOf(
            "Media.kt", // draws Thumbnail and the fallback icon's square box
            "Components.kt", // draws skeleton thumbnails
            "TypeArt.kt", // podcast cover beside a waveform is 2.1:1, not a card
            "LanguageFlag.kt", // flags are 3:2
            "QrCode.kt", // QR codes are square
            "Mosaic.kt", // fallback icon inside a mosaic tile
            "DesktopShell.kt", // floating player video surface, not a card
            "ColorPlate.kt", // colour correction swatch is square
            "MiniPlayer.kt", // mini player video surface, not a card
            "PostCard.kt", // a post's image is 16:9, not an item card
        )
        val literal = Regex("""\baspectRatio\([^)]*(?:\bPORTRAIT_ASPECT\b|\b\d+(?:\.\d+)?[fFdD]?\b|\.\d+[fFdD]?\b)[^)]*\)""")
        val files = project.files.filter { f -> modules.any { it in f.path } && f.nameWithExtension !in allowed }
        assertTrue(files.size > 100, "found only ${files.size} files: is the source path right?")
        val found = files.filter { f -> literal.containsMatchIn(commentsAndStrings.replace(f.text, " ")) }.map { it.path.substringAfter("/src/") }
        assertNone("take card art aspects from CardShape, not aspectRatio with a number or PORTRAIT_ASPECT", found)
    }

    // why: #1073, the Android host runs sharedUI's commonTest on Robolectric, which a class gets through UiTest's runner (JUnit 4 inherits
    // @RunWith); a screen test without it fails there only, with a framework class that is not mocked or a missing Android actual
    @Test fun sharedUiScreenTestsExtendUiTest() {
        val composes = Regex("""\brunComposeUiTest\b""")
        val tests = project.classes().filter {
            ("/app/sharedUI/src/commonTest/" in it.path || "/app/ui-core/src/commonTest/" in it.path || "/app/feature/reader/src/commonTest/" in it.path || "/app/feature/player/src/commonTest/" in it.path || "/app/feature/subscriptions/src/commonTest/" in it.path || "/app/feature/settings/src/commonTest/" in it.path) && !it.path.endsWith("/TestHost.kt") &&
                composes.containsMatchIn(commentsAndStrings.replace(it.text, " "))
        }
        assertTrue(tests.size > 100, "found only ${tests.size} screen test classes: is the source path right?")
        val found = tests.filter { c -> c.parents().none { it.name == "UiTest" } }.map { "${it.containingFile.name}: ${it.name}" }
        assertNone("extend UiTest (sharedUI's TestHost), so the Android host runs the screen test on Robolectric", found)
    }
}
