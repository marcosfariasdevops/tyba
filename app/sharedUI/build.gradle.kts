plugins {
    id("tyba.kmp.library")
    id("tyba.kover")
    id("tyba.compose")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.aboutlibraries)
}

kotlin {
    // why: Robolectric reads the merged manifest (ui-test-manifest's ComponentActivity, which runComposeUiTest launches), resources and assets
    enableAndroidHostTest(includeAndroidResources = true)
    // why: UiTest, the base class of a screen test, is an expect class whose Android host actual carries Robolectric's runner, and expect/actual classes are still Beta
    targets.configureEach { compilations.matching { "test" in it.name.lowercase() }.configureEach { compileTaskProvider.configure { compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes") } } }
    android {
        androidResources { enable = true }
    }
    sourceSets {
        commonMain.dependencies {
            api(projects.core.sharedLogic)
            // why: #1016, the shared UI the features and the apps build on (PlayerUi, PlayerPlatform, BookReadAloud reach the apps through it)
            api(projects.app.uiCore)
            // why: #1016, the comic and book readers App draws as overlays
            implementation(projects.app.feature.reader)
            // why: the player and watch together screens App draws
            implementation(projects.app.feature.player)
            // why: the subscriptions and media link screens App draws
            implementation(projects.app.feature.subscriptions)
            implementation(projects.app.feature.settings)
            // why: #725, App resolves the graph the entry points start with koinInject, and the UI modules share their Compose, Lifecycle and Koin stack
            implementation(libs.bundles.ui.compose)
            implementation(libs.bundles.ui.lifecycle)
            implementation(libs.bundles.ui.koin)
            // why: :app:androidApp and :app:desktopApp draw the video surface with Box/Modifier helpers and have no Compose foundation of their own.
            api(libs.compose.foundation)
            implementation(libs.material3.navigation.suite)
            implementation(libs.adaptive)
            implementation(libs.adaptive.layout)
            implementation(libs.filekit.dialogs.compose)
            implementation(libs.coil.compose)
            implementation(libs.navigationevent.compose)
            // why: #952, a ViewModel per destination with its SavedStateHandle, declared with viewModelOf and taken with koinViewModel (docs/ui.md)
            implementation(libs.lifecycle.viewmodel.savedstate)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.compose.ui.test)
            implementation(libs.coroutines.test)
            // why: the screen tests (TestHost) build the app's graph from the fakes and the in-memory Room library of :testing, on the JVM and on the Android host
            implementation(projects.testing)
            // why: MihonImportScreenTest serves a repo index from a MockEngine
            implementation(libs.ktor.client.mock)
            implementation(libs.sqlite.bundled)
            // why: PushedRoutesTest serializes the routes' saved state
            implementation(libs.savedstate)
        }
        // why: the Android docs run Compose UI host tests on Robolectric, whose runner is JUnit 4; kotlin.test binds to JUnit 4 through :testing
        matching { it.name == "androidHostTest" }.configureEach {
            dependencies {
                implementation(libs.robolectric)
                implementation(libs.junit4)
                implementation(libs.compose.ui.test.manifest)
            }
        }
        jvmTest.dependencies {
            // why: the reader tests that stay here (AnimatedPageRequestsTest, PagePreloadLayoutTest) drive zoomimage, which :app:feature:reader keeps to itself
            implementation(libs.zoomimage.compose.coil3)
            // why: ThumbnailRetryUiTest reads the network exception and response types that :app:ui-core's fetcher throws
            implementation(libs.coil.network.ktor3)
            // why: QrImageTest encodes with ZXing, which :app:feature:settings keeps to itself
            implementation(libs.zxing.core)
            implementation(libs.roborazzi.compose.desktop)
            implementation(libs.roborazzi.core)
            // why: #725, KoinModulesTest checks that every module resolves
            implementation(libs.koin.test)
        }
    }
}

optInExperimentalCoroutinesApiInTests()
robolectricOffline()

// why: the Compose plugin wires the resources of the Android target only as assets (the variant and its device test), never onto the host test
// classpath, while the host run reads them with the JVM resources library from the classpath. The plugin's own asset copy of the Android main
// variant already holds them under composeResources/<package>/, the layout that reader expects
kotlin.sourceSets.matching { it.name == "androidHostTest" }.configureEach {
    // why: the plugin registers the copy task (an internal class) once the Android variant exists, so it is matched lazily by name; the device test has a copy of its own
    resources.srcDir(tasks.named { it.startsWith("copy") && it.endsWith("ComposeResourcesToAndroidAssets") && "Test" !in it })
    // why: the strings and fonts of ui-core and the feature modules live in the same layout (tyba.ui.library); list each module the shell builds on
    resources.srcDir(hostTestComposeResourcesOf(projects.app.uiCore, projects.app.feature.reader, projects.app.feature.player, projects.app.feature.subscriptions, projects.app.feature.settings))
}

// why: testDatabase() (:testing) opens an in-memory Room without a Context and the bundled SQLite of the host, which only the JVM variants
// offer; Compose, Material and the rest of the UI run their Android variants on Robolectric
androidHostTestOnJvmVariants(
    libraries = setOf(
        libs.room.runtime.get().module.toString(),
        libs.sqlite.core.get().module.toString(),
        libs.sqlite.bundled.get().module.toString(),
        libs.quickjs.get().module.toString(),
    ),
)

// why: zoomimage brings coroutines-swing, which makes Swing the Main of every :app:sharedUI test and breaks the navigation tests' teardown; the desktop App brings its own
configurations.matching { it.name.startsWith("jvmTest") }.configureEach { exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-swing") }

// why: ADR 0015, the screen goldens: ScreenshotTest renders the main destinations per window size class and theme. Kept out of jvmTest so a
// golden run never rides on the other tests' load; `check` runs verifyScreenshots, `recordScreenshots` rewrites the goldens.
tasks.named<Test>("jvmTest") {
    filter.excludeTestsMatching("*.screenshots.*")
    filter.excludeTestsMatching("*.captures.*")
    // why: in the light gate the tests run in halves, on a runner each (#2249). UI_TEST_SHARD says which half this run keeps; a class goes
    // by the hash of its file's name up to the first '$', so it is in exactly one half, with its nested classes, and a new test needs no
    // list. Here and not in an init script: a reused configuration cache entry could not load an init script's filter (#2331)
    val shard = providers.environmentVariable("UI_TEST_SHARD").orNull?.toInt()
    if (shard != null) {
        exclude(
            Spec<FileTreeElement> { element ->
                !element.isDirectory && element.name.endsWith(".class") &&
                    Math.floorMod(element.name.removeSuffix(".class").substringBefore('$').hashCode(), 2) != shard
            },
        )
    }
}

// why: Gradle's default heap of 512 MB ran out at about 1800 of this module's UI tests in one JVM: the worker then hung
// on an OutOfMemoryError until the job's timeout, with no test named
tasks.withType<Test>().configureEach { maxHeapSize = "1g" }

// why: #2511, what the screen tests leave outside the heap grows with each class, up to 6 GB on the desktop and over 4.5 GB on Android in one
// JVM, and the desktop tests' runner of 16 GB went down under it. A new JVM every 120 classes stays under 3 GB and costs two to four minutes
tasks.withType<Test>().matching { it.name == "jvmTest" || it.name == "testAndroidHostTest" }.configureEach { setForkEvery(120) }

// why: a golden waits on the real clock until its screen stops changing (ScreenshotTest.settle), so 300 of them in one JVM took 6 to 10 min
// (#1505). Each part takes the tests whose names start with its prefixes and Rest takes every other one, so a new test always runs.
// The configuration cache runs the parts side by side
val screenshotParts = mapOf("Feed" to listOf("feed"), "Library" to listOf("library", "series"))

fun screenshotPart(name: String, mode: String, select: TestFilter.() -> Unit) = tasks.register<Test>(name) {
    val compilation = kotlin.targets.getByName("jvm").compilations.getByName("test")
    classpath = files(compilation.output.allOutputs, compilation.runtimeDependencyFiles)
    testClassesDirs = compilation.output.classesDirs
    filter.select()
    // why: run beside jvmTest, the two test JVMs load the runner enough to expose the UI tests' timing races
    mustRunAfter(tasks.named("jvmTest"))
    val dir = layout.projectDirectory.dir("src/jvmTest/screenshots")
    // why: the goldens are what a recording writes, one part beside the other, so only the verification reads them as an input
    if (mode == "verify") inputs.dir(dir) else inputs.file(dir.file("fonts.conf"))
    // why: fixed fonts, zone and locale are what make a golden the same on every machine
    environment("FONTCONFIG_FILE", dir.file("fonts.conf").asFile.path)
    jvmArgs("-Duser.timezone=UTC", "-Duser.language=en", "-Duser.country=US", "-Dfile.encoding=UTF-8")
    systemProperty("roborazzi.test.$mode", "true")
    systemProperty("screenshots.dir", dir.dir("golden").asFile.path)
    systemProperty("roborazzi.output.dir", layout.buildDirectory.dir("screenshots").get().asFile.path)
    testLogging.showStandardStreams = false
}

fun screenshotTasks(name: String, mode: String): TaskProvider<Task> {
    val parts = screenshotParts.map { (part, prefixes) ->
        screenshotPart("$name$part", mode) { prefixes.forEach { includeTestsMatching("*.screenshots.*.$it*") } }
    }
    val rest = screenshotPart("${name}Rest", mode) {
        includeTestsMatching("*.screenshots.*")
        screenshotParts.values.flatten().forEach { excludeTestsMatching("*.screenshots.*.$it*") }
    }
    return tasks.register(name) {
        group = "verification"
        dependsOn(parts, rest)
    }
}
screenshotTasks("recordScreenshots", "record")
// why: a recording writes into the source tree, which is no output of the task, so it must run even when nothing it reads changed
tasks.withType<Test>().named { it.startsWith("recordScreenshots") }.configureEach {
    outputs.upToDateWhen { false }
    outputs.cacheIf { false }
}
val verifyScreenshots = screenshotTasks("verifyScreenshots", "verify")

// why: a translation's words are longer than the goldens' English ones, so the same scenes are also laid out in Portuguese on a phone,
// where a line is shortest. Nothing is compared to a picture: LayoutCheck reads the text on screen
val verifyLayoutPt = screenshotPart("verifyLayoutPt", "verify") { includeTestsMatching("*.screenshots.*") }
verifyLayoutPt.configure { systemProperty("layout.language", "pt-BR") }
verifyScreenshots.configure { dependsOn(verifyLayoutPt) }

// why: the captures the home page and the README show (docs/site.md). Every release records them from its own code (release.yml), in each
// of the page's languages, so the language is the JVM's
val captures = mapOf("en" to "US", "pt" to "BR", "zh" to "CN").mapValues { (language, country) ->
    tasks.register<Test>("recordCaptures${language.replaceFirstChar(Char::uppercase)}") {
        val compilation = kotlin.targets.getByName("jvm").compilations.getByName("test")
        classpath = files(compilation.output.allOutputs, compilation.runtimeDependencyFiles)
        testClassesDirs = compilation.output.classesDirs
        filter.includeTestsMatching("*.captures.*")
        // why: one more test JVM beside the goldens' would slow them towards their limit for a screen to settle
        mustRunAfter(tasks.named("jvmTest"), (screenshotParts.keys + "Rest").map { tasks.named("verifyScreenshots$it") }, tasks.named("verifyLayoutPt"))
        val dir = layout.projectDirectory.dir("src/jvmTest/captures")
        inputs.dir(dir)
        val recorded = layout.buildDirectory.dir("captures/$language")
        outputs.dir(recorded)
        environment("FONTCONFIG_FILE", dir.file("fonts.conf").asFile.path)
        jvmArgs("-Duser.timezone=UTC", "-Duser.language=$language", "-Duser.country=$country", "-Dfile.encoding=UTF-8")
        systemProperty("roborazzi.test.record", "true")
        systemProperty("captures.dir", recorded.get().asFile.path)
        systemProperty("captures.covers", dir.dir("covers").asFile.path)
        maxHeapSize = "2g"
    }
}
tasks.register("recordCaptures") {
    group = "documentation"
    dependsOn(captures.values)
}
// why: a screen change that breaks a capture shows on its pull request, not in the middle of a release; one language is enough for that
verifyScreenshots.configure { dependsOn(captures.getValue("en")) }
tasks.named("check") { dependsOn(verifyScreenshots) }

compose.resources {
    packageOfResClass = "io.gitlab.marcosfariasdev.tyba.sharedui.resources"
}

// Settings > About reads these from composeResources/files: the files are generated under buildDirectory and merged with the source
// resources into the custom Compose resources directory.
val generatedAboutDir = layout.buildDirectory.dir("generated/about")
val generatedLibrariesFile = layout.buildDirectory.file("generated/aboutLibraries/files/about/libraries.json")
val generatedComposeResources = layout.buildDirectory.dir("generated/composeResources/commonMain")

aboutLibraries {
    // why: a POM says the licence of Telegram's Kotlin library, not those of the native ones inside it (ADR 0029), and the torrent engine comes from a GitHub release, which has none (ADR 0028)
    collect { configPath = layout.settingsDirectory.dir("config/aboutlibraries") }
    export {
        outputFile.set(generatedLibrariesFile)
        excludeFields.addAll("developers", "funding")
    }
}

// why: only a packaging build (-PappVersion) shows the tags' release notes; any other build shows CHANGELOG.md alone, so a new tag changes
// no input of aboutFiles and of every task that reads sharedUI's resources (#438)
val changelogCommand = listOfNotNull("sh", layout.settingsDirectory.file("scripts/release/changelog.sh").asFile.path, "--no-tags".takeUnless { providers.gradleProperty("appVersion").isPresent })
val releaseNotes = providers.exec { commandLine(changelogCommand) }.standardOutput.asText

val aboutFiles = tasks.register<AboutFiles>("aboutFiles") {
    version.set(project.version.toString())
    changelog.set(releaseNotes)
    license.set(layout.settingsDirectory.file("LICENSE"))
    outputDir.set(generatedAboutDir)
}

val aboutComposeResources = tasks.register<AboutComposeResources>("aboutComposeResources") {
    sourceDir.set(layout.projectDirectory.dir("src/commonMain/composeResources"))
    aboutDir.set(aboutFiles.flatMap { it.outputDir })
    libraries.set(generatedLibrariesFile)
    outputDir.set(generatedComposeResources)
    dependsOn("exportLibraryDefinitions")
}

// why: the provider carries the producer dependency, so every Compose resources task depends on the task that writes the custom directory
compose.resources {
    customDirectory("commonMain", aboutComposeResources.flatMap { it.outputDir })
}
