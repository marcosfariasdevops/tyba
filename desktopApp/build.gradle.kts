import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.compose.desktop.application.tasks.AbstractJLinkTask
import java.util.Locale

plugins {
    id("tyba.jvm")
    id("tyba.kover")
    id("tyba.compose")
    // why: #715, Compose Hot Reload (:desktopApp:hotRun, on a seeded library through scripts/dev/hot.sh); the catalog pins the release matching Compose 1.12.2 (docs/build-performance.md)
    alias(libs.plugins.compose.hot.reload)
}

// why: the packaged launcher, native archives and installers are configured per host, so the host OS and architecture are read during
// configuration through providers, which records them as configuration-cache inputs
val host = providers.systemProperty("os.name").zip(providers.systemProperty("os.arch")) { name, arch ->
    val os = name.lowercase(Locale.ROOT)
    val osName = when {
        "windows" in os -> "windows"
        "mac" in os -> "macos"
        else -> "linux"
    }
    osName to "$osName-" + if (arch in setOf("aarch64", "arm64")) "arm64" else "x64"
}.get()
val hostOs = host.first
val hostTarget = host.second

// why: jlibtorrent has no build for Windows on ARM, where torrents are unavailable (DesktopModule)
val fetchJlibtorrent = Jlibtorrent.DESKTOP[hostTarget]?.let { artifact ->
    val fetch = tasks.register<FetchArchive>("fetchJlibtorrent") {
        url = artifact.url
        sha256 = artifact.sha256
        entries = emptyMap()
        into = layout.buildDirectory.dir("jlibtorrent")
    }
    fetch.map { it.into.file(artifact.file) }
}

dependencies {
    implementation(projects.sharedUI)
    implementation(projects.desktopWebview)
    implementation(compose.desktop.currentOs)
    // why: decodeToSvgPainter draws the window icon, now that loadSvgPainter is deprecated
    implementation(libs.compose.components.resources)
    // why: compose.desktop.currentOs no longer brings the Swing Main dispatcher, so the app crashed at startup
    implementation(libs.coroutines.swing)
    // why: mpv_kmp's Gradle plugin only bundles host libmpv; the Flatpak builds libmpv into /app/lib instead.
    implementation(libs.mpv.kmp.core)
    implementation(libs.mpv.kmp.compose)
    implementation(libs.jna)
    // why: DesktopPlayerPlatform collects its state with collectAsStateWithLifecycle
    implementation(libs.lifecycle.runtime.compose)
    // why: the playlist fetch and the player bridge take AppNetwork's OkHttpClient, which sharedLogic keeps off its API (#714)
    implementation(libs.okhttp)
    // why: the native StatusNotifierItem tray (docs/ui.md); the unixsocket transport is the JDK's own AF_UNIX channel, no native library
    implementation(libs.dbus.java.core)
    implementation(libs.dbus.java.unixsocket)
    // why: jmDNS (device sync) logs through SLF4J; without a provider it prints a warning at start
    runtimeOnly(libs.slf4j.nop)
    // why: ADR 0028, the torrent engine finds its native library on the class path, and jpackage packages only for the host
    fetchJlibtorrent?.let { runtimeOnly(files(it)) }
    testImplementation(projects.testing)
    // why: a journey puts its own files in the place of the system's picker (LocalFilePick)
    testImplementation(projects.featureSettings)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.koin.test)
    testImplementation(libs.koin.compose)
    // why: UiShots (:desktopApp:shots) renders the real App offscreen with an in-memory Room library
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.room.runtime)
    testImplementation(libs.coroutines.test)
    // why: gives the test the lifecycle API to run App under a RESUMED lifecycle owner (the test host never starts one)
    testImplementation(libs.lifecycle.runtime.compose)
    testImplementation(libs.sqlite.bundled)
    // why: a journey's heap step reads the size of the app's image memory cache
    testImplementation(libs.coil.compose)
}

optInExperimentalCoroutinesApiInTests()

extensions.configure<KoverProjectExtension> {
    // why: shots and journey render the real App (screenshots, verify-tyba) and need -P inputs, so they are no unit tests to measure
    currentProject { instrumentation { disabledForTestTasks.addAll("shots", "journey") } }
}

// why: UiShots needs a display-less render of ~60 frames; keep it out of `check`, run it with `./gradlew :desktopApp:shots` (-Pshots=<glob> for some)
tasks.test {
    filter.excludeTestsMatching("*.shots.*")
    filter.excludeTestsMatching("*.verify.*")
    // why: ComicFixtureTest seeds the fixture extensions from harness/fixtures, so a changed fixture must not replay a cached pass (#451)
    inputs.dir(layout.settingsDirectory.dir("harness/fixtures")).withPropertyName("fixtures").withPathSensitivity(PathSensitivity.RELATIVE)
}
tasks.register<Test>("shots") {
    group = "verification"
    classpath = sourceSets.test.get().runtimeClasspath
    testClassesDirs = sourceSets.test.get().output.classesDirs
    filter.includeTestsMatching("*.shots.*")
    // why: one class per size (PhoneShots, TabletShots, DesktopShots), each in its own JVM
    maxParallelForks = 3
    // -Pshots=feed-* renders only the shots whose name matches the glob
    providers.gradleProperty("shots").orNull?.let { systemProperty("shots.only", it) }
    systemProperty("fixtures.dir", layout.settingsDirectory.dir("harness/fixtures").asFile.absolutePath)
    systemProperty("shots.dir", layout.settingsDirectory.dir("build/shots").asFile.absolutePath)
    outputs.upToDateWhen { false }
    testLogging.showStandardStreams = true
}

// why: one scripted user journey over the real App for the verify-tyba skill; journey.sh writes build/verify/journey-request.properties
tasks.register<Test>("journey") {
    group = "verification"
    classpath = sourceSets.test.get().runtimeClasspath
    testClassesDirs = sourceSets.test.get().output.classesDirs
    filter.includeTestsMatching("*.verify.Journey")
    systemProperty("fixtures.dir", layout.settingsDirectory.dir("harness/fixtures").asFile.absolutePath)
    outputs.upToDateWhen { false }
    testLogging.showStandardStreams = true
    // why: journey.sh writes each run's file, evidence directory and JFR switch into this request file instead of passing -P properties:
    // a new -PjourneyOut per run changed the set of Gradle properties, a configuration cache key, so every journey reconfigured (#1243).
    // The request's jfr switch records the journey with JFR's profile settings into journey.jfr beside the evidence
    systemProperty("journey.request", layout.settingsDirectory.file("build/verify/journey-request.properties").asFile.absolutePath)
    // why: a test body gets a minute by default, less than a long journey takes, such as media-links with its thirty shots
    systemProperty("kotlinx.coroutines.test.default_timeout", "5m")
}

// why: #1556, writes the journey's fixture library into the XDG_DATA_HOME of the client, for the hot run scripts/dev/hot.sh starts next
tasks.register<JavaExec>("hotSeed") {
    group = "Compose Hot Reload: Run"
    description = "Seeds the fixture library into the data dir of a hot run (scripts/dev/hot.sh)"
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = "io.gitlab.marcosfariasdev.tyba.desktop.hot.SeedLibraryKt"
    args(layout.settingsDirectory.dir("harness/fixtures").asFile.absolutePath)
}

// why: FileKit's Linux picker talks D-Bus through dbus-java, which reads the uid from jdk.security.auth (UnixSystem);
// the rest is what :desktopApp:suggestRuntimeModules lists.
// why: jdk.management registers the DiagnosticCommand MBean the memory diagnostics read native memory tracking through, and without jdk.jfr
// JDK 25 exposes only jfrConfigure on it (docs/performance.md)
val runtimeModules = listOf("java.desktop", "java.instrument", "java.management", "java.sql", "jdk.httpserver", "jdk.jfr", "jdk.management", "jdk.security.auth", "jdk.unsupported")

// why: #133, the Temurin jmods of the JDK that runs the build. This JDK ships none (JEP 493), yet ProGuard reads the JDK's classes from
// them; the version must match the build JDK exactly. ProGuard reads only class files, so the Linux x64 jmods serve every host.
val jdkBuild = "25.0.5.1+2"

val hostJmods = tasks.register<Jmods>("jmods-linux-x64") {
    url = "https://github.com/adoptium/temurin25-binaries/releases/download/jdk-${jdkBuild.replace("+", "%2B")}/OpenJDK25U-jmods_x64_linux_hotspot_${jdkBuild.replace("+", "_")}.tar.gz"
    into = layout.buildDirectory.dir("jmods/linux-x64")
}
val proguardJdk = tasks.register<ProguardJdk>("proguardJdk") {
    jmods = hostJmods.flatMap { it.into }
    out = layout.buildDirectory.file("jmods/proguard-jdk.pro")
}
tasks.matching { it.name == "proguardReleaseJars" }.configureEach {
    dependsOn(proguardJdk)
    // why: ProGuard rewrites every class, so a signed jar (BouncyCastle) no longer matches its signature and the JVM refuses to load it
    val shrunk = layout.buildDirectory.dir("compose/tmp/main-release/proguard")
    doLast(StripJarSignatures(shrunk))
    // why: Telegram's jar holds its library for six systems, 90 MB in all, and a package runs on one
    doLast(KeepHostNatives(shrunk, "tdl-coroutines", hostTarget.replace('-', '/')))
    val ownClasses = "io/gitlab/marcosfariasdev/tyba/"
    // why: #1620, the stack maps ProGuard writes can be wrong, so the app's classes stay as compiled and every class is verified in the build
    doLast(RestoreClasses(shrunk, ownClasses))
    val verifier = layout.settingsDirectory.file("scripts/package/VerifyJars.java")
    inputs.file(verifier).withPropertyName("verifier").withPathSensitivity(PathSensitivity.NONE)
    doLast(VerifyJars(shrunk, provider { verifier }, ownClasses))
}

// why: #1624, an extension's WebView runs in a process of its own, which the app starts with the java of its runtime
tasks.withType<AbstractJLinkTask>().configureEach { doLast(BundleJava(javaHome, destinationDir)) }

// why: jpackage packages only for the OS it runs on (packageDistributionForCurrentOS), so the host decides which launcher and native files
// the package gets; the names follow Compose's app resources folders (windows-x64, macos-arm64, ...)
// why: the Windows package bundles libmpv and both packages the WireGuard helper (ADR 0009), each pinned by hash; Linux gets them from the
// Flatpak's modules. shinchiro's build is the usual libmpv for Windows
val wireproxy = "https://github.com/windtf/wireproxy/releases/download/v1.1.3/wireproxy_"
val natives = mapOf(
    "windows-x64" to listOf(
        // why: mpv-kmp looks for mpv-2.dll, libmpv.dll or mpv.dll, not shinchiro's libmpv-2.dll
        Triple(
            "https://github.com/shinchiro/mpv-winbuild-cmake/releases/download/20261111/mpv-dev-x86_64-20261111-git-bcde6b93cc.7z",
            "273c079b11ea5575822f972756f4c9a71149a5c10130353abeb8586738938452",
            mapOf("libmpv-2.dll" to "mpv-2.dll"),
        ),
        // why: an extension's WebView opens the system's WebView2 through this loader, which the runtime does not install (#2004); its BSD
        // licence goes with it
        Triple(
            "https://api.nuget.org/v3-flatcontainer/microsoft.web.webview2/1.0.4443.33/microsoft.web.webview2.1.0.4443.33.nupkg",
            "a570cb0767db31c525040c4f889aa32cedbd71ff92d5fc2e0e98b85f9530d44b",
            mapOf("runtimes/win-x64/native/WebView2Loader.dll" to "WebView2Loader.dll", "LICENSE.txt" to "WebView2Loader-LICENSE.txt"),
        ),
        Triple("${wireproxy}windows_amd64.tar.gz", "bce041ea9fe0f8a3351301dcbe29cdf6a523bb25cf9c62f17ebb5699a8051d0f", mapOf("wireproxy.exe" to "wireproxy.exe")),
    ),
    "macos-arm64" to listOf(
        Triple("${wireproxy}darwin_arm64.tar.gz", "28d34342c48c309b628d9c06ab4efc05b82fba49821f360605c02139c02547a5", mapOf("wireproxy" to "wireproxy")),
    ),
    "macos-x64" to listOf(
        Triple("${wireproxy}darwin_amd64.tar.gz", "5d89742a0f381d9508d3ad828a0d300dceee24fa49015427eaff42a23f7a50bd", mapOf("wireproxy" to "wireproxy")),
    ),
)
val fetchNatives = natives[hostTarget].orEmpty().mapIndexed { i, (archive, sha, members) ->
    tasks.register<FetchArchive>("fetchNatives-$hostTarget-$i") {
        url = archive
        sha256 = sha
        entries = members
        into = layout.buildDirectory.dir("natives/$hostTarget-$i")
    }
}
// why: ADR 0031 and ADR 0032, these libraries have no prebuilt release, so each package builds them for its own machine
val deviceLibraries = listOf("translation", "speech").map { name ->
    tasks.register<BuildDeviceLibrary>("${name}Library") {
        library = name
        target = "desktop"
        crate = layout.settingsDirectory.dir("sharedLogic/$name")
        script = layout.settingsDirectory.file("scripts/package/device-library.sh")
        into = layout.buildDirectory.dir("$name-library")
    }
}
// why: both may have to install the same Rust compiler first, which rustup cannot do twice at once
deviceLibraries.zipWithNext { first, next -> next.configure { mustRunAfter(first) } }
val appResources = tasks.register<Sync>("appResources") {
    fetchNatives.forEach { from(it.flatMap { task -> task.into }) }
    deviceLibraries.forEach { from(it.flatMap { task -> task.into }) }
    from(layout.settingsDirectory.file("docs/licenses/tinytranslate.txt")) { rename { "TinyTranslate-LICENSE.txt" } }
    from(layout.settingsDirectory.file("docs/licenses/tinyasr.txt")) { rename { "TinyASR-LICENSE.txt" } }
    into(layout.buildDirectory.dir("app-resources/$hostTarget"))
}
tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(appResources) }

compose.desktop {
    application {
        mainClass = "io.gitlab.marcosfariasdev.tyba.desktop.MainKt"
        // why: with no cap the heap grows to a quarter of RAM and never gives it back (1.9-3 GB measured, #8); 512m held at 2000 subscriptions
        // with no OOM, so 768m leaves headroom for image decodes. The periodic GC and free ratios return idle heap to the OS.
        jvmArgs("-Xmx768m", "-XX:G1PeriodicGCInterval=60000", "-XX:MinHeapFreeRatio=10", "-XX:MaxHeapFreeRatio=30", "-XX:+UseCompactObjectHeaders")
        // why: JDK 25 warns on, and a later JDK blocks, native calls (System.loadLibrary from bundled SQLite, JNA, Skiko) without it
        jvmArgs("--enable-native-access=ALL-UNNAMED")
        // why: jpackage's launcher expands $APPDIR to the app folder, where Compose puts the app resources under resources/
        when (hostOs) {
            "windows" -> jvmArgs(
                "-Djna.library.path=\$APPDIR/resources",
                "-Dmpv.kmp.native.dir=\$APPDIR/resources",
                "-Dtyba.wireproxy=\$APPDIR/resources/wireproxy.exe",
                "-Dtyba.webview2=\$APPDIR/resources/WebView2Loader.dll",
            )

            // why: there is no portable libmpv build for macOS to bundle, so the player loads Homebrew's (brew install mpv), whose prefix
            // is /opt/homebrew on Apple silicon and /usr/local on Intel
            "macos" -> (if (hostTarget == "macos-arm64") "/opt/homebrew/lib" else "/usr/local/lib").let { brew ->
                jvmArgs("-Djna.library.path=$brew", "-Dmpv.kmp.native.dir=$brew", "-Dtyba.wireproxy=\$APPDIR/resources/wireproxy")
            }

            // why: the Flatpak builds libmpv into /app/lib. glibc keeps memory that Skia, Coil, QuickJS and mpv free, so resident size
            // climbed to 1.3 GB and stayed after playback closed; a malloc_trim every 30 s gave back 50-230 MB each time
            // (docs/performance.md). Only glibc trims, so only the Linux launcher passes it
            else -> jvmArgs("-Djna.library.path=/app/lib", "-Dmpv.kmp.native.dir=/app/lib", "-XX:TrimNativeHeapInterval=30000")
        }
        nativeDistributions {
            // why: the Flatpak (scripts/package/flatpak.sh) packages the Linux app image, so Linux has no format here
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg)
            // why: this name is the MSI's and the macOS bundle's (Tyba.app); Compose's windows {} settings have no packageName of their own,
            // so one set there landed here and renamed the Linux app image, which the Flatpak reads from app/tyba (#1100)
            packageName = if (hostOs == "linux") "tyba" else "Tyba"
            // why: installers take only digits, so a pre-release like 0.10.0-alpha.1 packages as 0.10.0
            val numericVersion = project.version.toString().substringBefore('-')
            packageVersion = numericVersion
            description = "Video, live and podcast aggregator"
            vendor = "Tyba"
            modules(*runtimeModules.toTypedArray())
            appResourcesRootDir = layout.buildDirectory.dir("app-resources")
            windows {
                iconFile = layout.settingsDirectory.file("packaging/windows/tyba.ico")
                menu = true
                menuGroup = "Tyba"
                // why: the UpgradeCode of the earlier wixl MSI, so a new MSI replaces an installed one instead of installing beside it
                upgradeUuid = "b4a7f362-f5fa-4f0a-9a4e-24f281eda36e"
            }
            macOS {
                packageName = "Tyba"
                bundleID = "io.gitlab.marcosfariasdev.tyba"
                dockName = "Tyba"
                iconFile = layout.settingsDirectory.file("packaging/macos/tyba.icns")
                minimumSystemVersion = "11.0"
                // why: a macOS package refuses a 0.x version, so the DMG lifts the major to 1
                packageVersion = numericVersion.replace(Regex("^0\\."), "1.")
                // why: Compose signs the Apple silicon app ad hoc with the hardened runtime, which opens the microphone only to an app with this entitlement
                entitlementsFile = layout.settingsDirectory.file("packaging/macos/tyba.entitlements")
                // why: macOS ends an app that opens the microphone (voice typing) without saying what for
                infoPlist {
                    extraKeysRawXml = "<key>NSMicrophoneUsageDescription</key><string>Tyba writes what you say in its text fields, on this device.</string>"
                }
            }
        }
        // why: #133, the release image drops the unused Compose and icon classes; shrink only, so crash traces stay readable
        buildTypes.release.proguard {
            obfuscate.set(false)
            optimize.set(false)
            configurationFiles.from(project.file("proguard-rules.pro"), layout.buildDirectory.file("jmods/proguard-jdk.pro"))
        }
    }
}
