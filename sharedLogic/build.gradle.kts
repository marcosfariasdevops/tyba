import java.util.Properties

plugins {
    id("tyba.kmp.library")
    id("tyba.kover")
    id("tyba.pitest")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// why: #1625, the iOS target is a prototype that only -Pios turns on (KmpLibraryPlugin)
val ios = providers.gradleProperty("ios").isPresent

val jlibtorrent = tasks.register<FetchArchive>("fetchJlibtorrent") {
    url = Jlibtorrent.CLASSES.url
    sha256 = Jlibtorrent.CLASSES.sha256
    entries = emptyMap()
    into = layout.buildDirectory.dir("jlibtorrent/classes")
}

// why: the torrent engine's test runs the real library, on the machine that tests
val jlibtorrentNative = providers.systemProperty("os.name").zip(providers.systemProperty("os.arch")) { name, arch ->
    val os = if (name.startsWith("Windows")) {
        "windows"
    } else if (name.startsWith("Mac")) {
        "macos"
    } else {
        "linux"
    }
    Jlibtorrent.DESKTOP.getValue("$os-" + if (arch in setOf("aarch64", "arm64")) "arm64" else "x64")
}
val fetchJlibtorrentNative = tasks.register<FetchArchive>("fetchJlibtorrentNative") {
    url = jlibtorrentNative.map { it.url }
    sha256 = jlibtorrentNative.map { it.sha256 }
    entries = emptyMap()
    into = layout.buildDirectory.dir("jlibtorrent/native")
}

kotlin {
    enableAndroidHostTest()
    // why: Room KMP needs TybaDatabaseConstructor as an expect object whose actuals KSP generates, and expect/actual classes are still Beta
    compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes")
    // why: :sharedLogic is the shared library every module compiles against, so public is a rule and not a convention
    explicitApi()
    // why: #720, atomics come from kotlin.concurrent.atomics (multiplatform stdlib) instead of java.util.concurrent.atomic, and the stdlib still marks them experimental
    sourceSets.configureEach { languageSettings.optIn("kotlin.concurrent.atomics.ExperimentalAtomicApi") }
    sourceSets {
        commonMain.dependencies {
            api(projects.extensionApi)
            // why: its Instant, LocalDate and TimeZone are in the public API of this module
            api(libs.kotlinx.datetime)
            implementation(libs.quickjs)
            // why: the HttpClient of the network and extension APIs is in this module's public API
            api(libs.ktor.client.core)
            implementation(libs.ksoup)
            implementation(libs.markdown)
            // why: gzip and a byte cap wrap the backup JSON as Okio sinks and sources, with no java.io stream in commonMain
            implementation(libs.serialization.json.okio)
            implementation(libs.serialization.protobuf)
            // why: TybaDatabase is a public RoomDatabase; consumers that name it need the superclass on their compile classpath
            api(libs.room.runtime)
            implementation(libs.sqlite.bundled)
            api(libs.okio)
            // why: #725, the Koin modules of this library are its public API, so the apps and sharedUI compile against koin-core
            api(project.dependencies.platform(libs.koin.bom))
            api(libs.koin.core)
        }
        // why: #714, the JVM-only network, TLS and discovery libraries serve the platform code only; commonMain reaches them through expect/actual
        getByName("jvmSharedMain").dependencies {
            implementation(libs.bouncycastle)
            implementation(libs.bouncycastle.pkix)
            implementation(libs.jmdns)
            implementation(libs.okhttp)
            implementation(libs.okhttp.doh)
            implementation(libs.ktor.client.okhttp)
            implementation(files(jlibtorrent.map { it.into.file(Jlibtorrent.CLASSES.file) }))
        }
        if (ios) {
            iosMain.dependencies {
                // why: CryptoKit is Swift only; this library ships the Swift bridge to it already compiled
                implementation(libs.cryptography.provider.cryptokit)
                implementation(libs.ktor.client.darwin)
                // why: the loopback proxy's sockets, which the JVM and Android have in java.net
                implementation(libs.ktor.network)
            }
        }
        commonTest.dependencies {
            implementation(projects.testing)
            implementation(libs.kotlin.test)
            implementation(libs.coroutines.test)
            implementation(libs.turbine)
            implementation(libs.kotest.property)
            implementation(libs.ktor.client.mock)
        }
        getByName("jvmSharedTest").dependencies {
            // why: the extension fixtures sign with Ed25519 the way the repo tooling does
            implementation(libs.bouncycastle)
        }
        jvmTest.dependencies {
            implementation(libs.jazzer.junit)
            implementation(libs.junit.jupiter)
            runtimeOnly(libs.junit.platform.launcher)
            // why: the contracts in :testing carry JUnit 4's @Test, which Jupiter skips without a word
            runtimeOnly(libs.junit.vintage.engine)
            runtimeOnly(files(fetchJlibtorrentNative.map { it.into.file(jlibtorrentNative.get().file) }))
        }
        matching { it.name == "androidHostTest" }.configureEach {
            dependencies {
                implementation(libs.kotlin.test.junit5)
                implementation(libs.junit.jupiter)
                runtimeOnly(libs.junit.platform.launcher)
            }
        }
    }
}

optInExperimentalCoroutinesApiInTests()

androidHostTestOnJvmVariants(
    libraries = setOf(
        libs.room.runtime.get().module.toString(),
        libs.sqlite.core.get().module.toString(),
        libs.kotest.framework.engine.get().module.toString(),
        libs.sqlite.bundled.get().module.toString(),
        libs.quickjs.get().module.toString(),
        libs.okhttp.asProvider().get().module.toString(),
    ),
)
// why: the kotest property tests and the other commonTest classes run on JUnit 5 in both test tasks
androidHostTestOnJUnitPlatform()

val localProperties = providers.fileContents(layout.settingsDirectory.file("local.properties")).asText.orElse("")

val generateTrackerClientIds = tasks.register<GenerateTrackerClientIds>("generateTrackerClientIds") {
    outputDir.set(layout.buildDirectory.dir("generated/trackerClientIds/kotlin"))
    for (key in listOf("anilist.clientId.desktop", "anilist.clientId.android", "mal.clientId.desktop", "mal.clientId.android")) {
        ids.put(
            key,
            providers.gradleProperty(key)
                .orElse(providers.environmentVariable(key.replace(".clientId.", "_client_id_").uppercase()))
                .orElse(localProperties.map { text -> Properties().apply { load(text.reader()) }.getProperty(key, "") })
                .orElse(""),
        )
    }
}

kotlin.sourceSets.named("commonMain") { kotlin.srcDir(generateTrackerClientIds) }

tasks.named<Test>("jvmTest") {
    useJUnitPlatform()
    // why: without -Pfuzz Jazzer only replays the committed seeds (seconds); with it each @FuzzTest mutates inputs for its time budget
    if (providers.gradleProperty("fuzz").isPresent) {
        environment("JAZZER_FUZZ", "1")
        // why: Jazzer runs one fuzz test per JVM and skips the rest, so each class gets its own
        forkEvery = 1
        // why: with forkEvery a --tests filter still forks a JVM for every other test class, about 6 minutes of empty forks a night
        include("**/sharedlogic/fuzz/**")
        outputs.upToDateWhen { false }
    }
}

room { schemaDirectory("$projectDir/schemas") }

dependencies {
    add("kspJvm", libs.room.compiler)
    add("kspAndroid", libs.room.compiler)
    if (ios) {
        add("kspIosArm64", libs.room.compiler)
        add("kspIosSimulatorArm64", libs.room.compiler)
    }
}
