import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    id("tyba.jvm")
    id("tyba.kover")
    id("tyba.compose")
    alias(libs.plugins.kotlin.serialization)
    // why: #715, Compose Hot Reload (:desktopApp:hotRunJvm); the Compose plugin on the root classpath brings it, so its version follows `compose` in the catalog
    id("org.jetbrains.compose.hot-reload")
}

dependencies {
    implementation(projects.sharedUI)
    implementation(compose.desktop.currentOs)
    // why: decodeToSvgPainter draws the window icon, now that loadSvgPainter is deprecated
    implementation(libs.compose.components.resources)
    // why: compose.desktop.currentOs no longer brings the Swing Main dispatcher, so the app crashed at startup
    implementation(libs.coroutines.swing)
    // why: mpv_kmp's Gradle plugin only bundles host libmpv; the Flatpak builds libmpv into /app/lib instead.
    implementation(libs.mpv.kmp.core)
    implementation(libs.mpv.kmp.compose)
    implementation(libs.jna)
    // why: the native StatusNotifierItem tray (docs/ui.md); the unixsocket transport is the JDK's own AF_UNIX channel, no native library
    implementation(libs.dbus.java.core)
    implementation(libs.dbus.java.unixsocket)
    // why: jmDNS (device sync) logs through SLF4J; without a provider it prints a warning at start
    runtimeOnly(libs.slf4j.nop)
    testImplementation(projects.testing)
    testImplementation(libs.kotlin.test)
    // why: UiShots (:desktopApp:shots) renders the real App offscreen with an in-memory Room library
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.room.runtime)
    testImplementation(libs.coroutines.test)
    // why: gives the test the lifecycle API to run App under a RESUMED lifecycle owner (the test host never starts one)
    testImplementation(libs.navigation.compose)
    testImplementation(libs.sqlite.bundled)
    // why: a journey's heap step reads the size of the app's image memory cache
    testImplementation(libs.coil.compose)
    // why: the shots seed signs the fake-channel extension with a throwaway Ed25519 key
    testImplementation(libs.bouncycastle)
}

// why: UiShots needs a display-less render of ~60 frames; keep it out of `check`, run it with `./gradlew :desktopApp:shots` (-Pshots=<glob> for some)
tasks.test {
    filter.excludeTestsMatching("*.shots.*")
    filter.excludeTestsMatching("*.verify.*")
    // why: ComicFixtureTest seeds the fixture extensions from harness/fixtures, so a changed fixture must not replay a cached pass (#451)
    inputs.dir(rootProject.file("harness/fixtures")).withPropertyName("fixtures").withPathSensitivity(PathSensitivity.RELATIVE)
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
    systemProperty("fixtures.dir", rootProject.file("harness/fixtures").absolutePath)
    systemProperty("shots.dir", rootProject.layout.buildDirectory.dir("shots").get().asFile.absolutePath)
    outputs.upToDateWhen { false }
    testLogging.showStandardStreams = true
}

// why: one scripted user journey over the real App for the verify-tyba skill; -Pjourney=<file> -PjourneyOut=<dir>
tasks.register<Test>("journey") {
    group = "verification"
    classpath = sourceSets.test.get().runtimeClasspath
    testClassesDirs = sourceSets.test.get().output.classesDirs
    filter.includeTestsMatching("*.verify.Journey")
    providers.gradleProperty("journey").orNull?.let { systemProperty("journey.file", rootProject.file(it).absolutePath) }
    systemProperty("journey.out", rootProject.file(providers.gradleProperty("journeyOut").orNull ?: "build/verify/journey").absolutePath)
    systemProperty("fixtures.dir", rootProject.file("harness/fixtures").absolutePath)
    outputs.upToDateWhen { false }
    testLogging.showStandardStreams = true
    // why: -PjourneyJfr records the journey with JFR's profile settings into journey.jfr beside its evidence, for the hot methods and allocations
    systemProperty("journey.jfr", providers.gradleProperty("journeyJfr").isPresent)
}

// why: FileKit's Linux picker talks D-Bus through dbus-java, which reads the uid from jdk.security.auth (UnixSystem);
// the rest is what :desktopApp:suggestRuntimeModules lists. scripts/package/portable.sh links the same list.
// why: jdk.management registers the DiagnosticCommand MBean the memory diagnostics read native memory tracking through, and without jdk.jfr
// JDK 25 exposes only jfrConfigure on it (docs/performance.md)
val runtimeModules = listOf("java.desktop", "java.instrument", "java.management", "java.sql", "jdk.jfr", "jdk.management", "jdk.security.auth", "jdk.unsupported")

// why: #133, the Temurin jmods of the JDK that runs the build. This JDK ships none (JEP 493), yet ProGuard reads the JDK's classes
// from them, and jlink builds each portable target's runtime from that target's jmods; the versions must match the build JDK exactly.
val jdkBuild = "25.0.5.1+2"

// why: cacheable, so a new worktree takes the extracted jmods from the build cache instead of downloading them again
@CacheableTask
abstract class Jmods : DefaultTask() {
    @get:Input abstract val url: Property<String>

    @get:OutputDirectory abstract val into: DirectoryProperty

    @get:Inject abstract val fs: FileSystemOperations

    @get:Inject abstract val archives: ArchiveOperations

    @TaskAction
    fun fetch() {
        val archive = temporaryDir.resolve(url.get().substringAfterLast('/'))
        if (!archive.exists()) {
            val part = File(archive.path + ".part")
            URI(url.get()).toURL().openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            val want = URI(url.get() + ".sha256.txt").toURL().readText().trim().substringBefore(' ')
            val got = MessageDigest.getInstance("SHA-256").digest(part.readBytes()).joinToString("") { "%02x".format(it) }
            check(want == got) { "jmods checksum mismatch for ${url.get()}: $got, want $want" }
            part.renameTo(archive)
        }
        fs.sync {
            from(if (archive.name.endsWith(".zip")) archives.zipTree(archive) else archives.tarTree(archive))
            include("**/*.jmod")
            eachFile { relativePath = RelativePath(true, name) }
            includeEmptyDirs = false
            into(this@Jmods.into)
        }
    }
}

fun jmods(os: String, arch: String) = tasks.register<Jmods>("jmods-$os-$arch") {
    val v = jdkBuild.replace("+", "_")
    val ext = if (os == "windows") "zip" else "tar.gz"
    url = "https://github.com/adoptium/temurin25-binaries/releases/download/jdk-${jdkBuild.replace("+", "%2B")}/OpenJDK25U-jmods_${arch}_${os}_hotspot_$v.$ext"
    into = layout.buildDirectory.dir("jmods/$os-$arch")
}

val hostJmods = jmods("linux", "x64")
val proguardJdk = tasks.register("proguardJdk") {
    val dir = hostJmods.flatMap { it.into }
    val out = layout.buildDirectory.file("jmods/proguard-jdk.pro")
    inputs.dir(dir)
    outputs.file(out)
    doLast {
        out.get().asFile.writeText(
            dir.get().asFile.listFiles()!!.filter { it.name.endsWith(".jmod") }.sorted()
                .joinToString("\n") { "-libraryjars '${it.absolutePath}'(!**.jar;!module-info.class)" } + "\n",
        )
    }
}
tasks.matching { it.name == "proguardReleaseJars" }.configureEach {
    dependsOn(proguardJdk)
    val out = layout.buildDirectory.dir("compose/tmp/main-release/proguard")
    // why: ProGuard rewrites every class, so a signed jar (BouncyCastle) no longer matches its signature and the JVM refuses to load it;
    // OpenJDK does not need a signed JCE provider, so the signature files go
    doLast {
        val signature = Regex("META-INF/[^/]+\\.(SF|RSA|DSA|EC)")
        out.get().asFile.listFiles { f -> f.name.endsWith(".jar") }!!.forEach { jar ->
            val names = ZipFile(jar).use { z -> z.entries().asSequence().map { it.name }.toList() }
            if (names.none { signature.matches(it) }) return@forEach
            val tmp = File(jar.path + ".tmp")
            ZipFile(jar).use { z ->
                ZipOutputStream(tmp.outputStream()).use { zo ->
                    z.entries().asSequence().filterNot { signature.matches(it.name) }.forEach { e ->
                        zo.putNextEntry(ZipEntry(e.name))
                        z.getInputStream(e).use { it.copyTo(zo) }
                        zo.closeEntry()
                    }
                }
            }
            tmp.renameTo(jar)
        }
    }
}

compose.desktop {
    application {
        mainClass = "io.gitlab.marcosfariasdev.tyba.desktop.MainKt"
        // why: the Flatpak builds libmpv into /app/lib (player comes in a later step).
        jvmArgs("-Djna.library.path=/app/lib", "-Dmpv.kmp.native.dir=/app/lib")
        // why: with no cap the heap grows to a quarter of RAM and never gives it back (1.9-3 GB measured, #8); 512m held at 2000 subscriptions
        // with no OOM, so 768m leaves headroom for image decodes. The periodic GC and free ratios return idle heap to the OS.
        // Keep scripts/package/portable.sh (which bypasses jvmArgs) in step.
        jvmArgs("-Xmx768m", "-XX:G1PeriodicGCInterval=60000", "-XX:MinHeapFreeRatio=10", "-XX:MaxHeapFreeRatio=30", "-XX:+UseCompactObjectHeaders")
        // why: glibc keeps memory that Skia, Coil, QuickJS and mpv free, so resident size climbed to 1.3 GB and stayed after playback closed;
        // a malloc_trim every 30 s gave back 50-230 MB each time (docs/performance.md). Only glibc trims, so scripts/package/portable.sh (Windows, macOS) leaves it out.
        jvmArgs("-XX:TrimNativeHeapInterval=30000")
        // why: JDK 25 warns on, and a later JDK blocks, native calls (System.loadLibrary from bundled SQLite, JNA, Skiko) without it
        jvmArgs("--enable-native-access=ALL-UNNAMED")
        nativeDistributions {
            packageName = "tyba"
            // why: installers take only digits, so a pre-release like 0.10.0-alpha.1 packages as 0.10.0
            val numericVersion = project.version.toString().substringBefore('-')
            packageVersion = numericVersion
            // why: a macOS package refuses a 0.x version, so the DMG/PKG lifts the major to 1
            macOS { packageVersion = numericVersion.replace(Regex("^0\\."), "1.") }
            modules(*runtimeModules.toTypedArray())
        }
        // why: #133, the release image drops the unused Compose and icon classes; shrink only, so crash traces stay readable
        buildTypes.release.proguard {
            obfuscate.set(false)
            optimize.set(false)
            configurationFiles.from(project.file("proguard-rules.pro"), layout.buildDirectory.file("jmods/proguard-jdk.pro"))
        }
    }
}

// scripts/package/portable.sh: the release jars for another OS, with that OS's Skia in place of this host's, and a runtime linked from that
// OS's jmods (jpackage builds only for its own OS)
val jlink = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(libs.versions.jdk.get().toInt()) }.map { it.metadata.installationPath.file("bin/jlink") }
mapOf("windows-x64" to ("windows" to "x64"), "macos-arm64" to ("mac" to "aarch64"), "macos-x64" to ("mac" to "x64")).forEach { (target, jdk) ->
    val jogl = if (jdk.first == "windows") "windows-amd64" else "macosx-universal"
    val runtime = configurations.named("runtimeClasspath")
    val skia = configurations.create("portableSkia-$target") {
        isCanBeConsumed = false
        isTransitive = false
        withDependencies {
            val host = runtime.get().resolvedConfiguration.resolvedArtifacts.first { it.name.startsWith("skiko-awt-runtime-") }
            add(project.dependencies.create("org.jetbrains.skiko:skiko-awt-runtime-$target:${host.moduleVersion.id.version}"))
        }
    }
    tasks.register<Sync>("portableJars-$target") {
        // why: mpv-kmp brings JOGL's natives for every OS; only this target's are kept
        from(tasks.named("proguardReleaseJars")) {
            exclude("*linux-x64*")
            exclude { "-natives-" in it.name && jogl !in it.name }
        }
        from(skia)
        into(layout.buildDirectory.dir("portable/$target/app"))
    }
    val jmods = jmods(jdk.first, jdk.second)
    tasks.register<Exec>("portableRuntime-$target") {
        val out = layout.buildDirectory.dir("portable/$target/runtime")
        val modulePath = jmods.flatMap { it.into }
        // why: a local copy, since the configuration cache cannot store the build script the top-level list belongs to
        val modules = runtimeModules
        inputs.dir(modulePath)
        inputs.property("modules", modules)
        outputs.dir(out)
        doFirst { out.get().asFile.deleteRecursively() }
        executable(jlink.get().asFile)
        argumentProviders.add(
            CommandLineArgumentProvider {
                listOf(
                    "--module-path", modulePath.get().asFile.path, "--add-modules", modules.joinToString(","),
                    // why: --strip-debug also strips native symbols with this host's objcopy, which cannot read Windows or macOS binaries
                    "--strip-java-debug-attributes", "--no-header-files", "--no-man-pages", "--output", out.get().asFile.path,
                )
            },
        )
    }
}
