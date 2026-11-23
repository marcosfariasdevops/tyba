@file:OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
}

kotlin {
    jvmToolchain(25)
    jvm()
    sourceSets {
        jvmMain.dependencies {
            implementation(project(":ui"))
            implementation(compose.desktop.currentOs)
            // why: compose.desktop.currentOs no longer brings the Swing Main dispatcher, so the app crashed at startup
            implementation(libs.coroutines.swing)
            // why: mpv_kmp's Gradle plugin only bundles host libmpv; the Flatpak builds libmpv into /app/lib instead.
            implementation(libs.mpv.kmp.core)
            implementation(libs.mpv.kmp.compose)
            implementation(libs.jna)
            // why: the native StatusNotifierItem tray (ADR 0032); the unixsocket transport is the JDK's own AF_UNIX channel, no native library
            implementation(libs.dbus.java.core)
            implementation(libs.dbus.java.unixsocket)
            // why: jmDNS (device sync) logs through SLF4J; without a provider it prints a warning at start
            runtimeOnly(libs.slf4j.nop)
        }
        jvmTest.dependencies {
            implementation(project(":testing"))
            implementation(libs.kotlin.test)
            // why: UiShots (scripts/shots.sh) renders the real App offscreen with an in-memory Room library
            implementation(compose.uiTest)
            implementation(libs.room.runtime)
            implementation(libs.coroutines.test)
            // why: gives the test the lifecycle API to run App under a RESUMED lifecycle owner (the test host never starts one)
            implementation(libs.navigation.compose)
            implementation(libs.sqlite.bundled)
            // why: the shots seed signs the fake-channel extension with a throwaway Ed25519 key
            implementation(libs.bouncycastle)
        }
    }
}

// why: UiShots needs a display-less render of ~60 frames; keep it out of `check`, run it with `./gradlew :desktop:shots` (scripts/shots.sh)
tasks.withType<Test>().matching { it.name == "jvmTest" }.configureEach { filter.excludeTestsMatching("*.shots.*"); filter.excludeTestsMatching("*.verify.*") }
tasks.register<Test>("shots") {
    group = "verification"
    val t = kotlin.jvm().compilations["test"]
    classpath = t.runtimeDependencyFiles + t.output.allOutputs
    testClassesDirs = t.output.classesDirs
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
    val t = kotlin.jvm().compilations["test"]
    classpath = t.runtimeDependencyFiles + t.output.allOutputs
    testClassesDirs = t.output.classesDirs
    filter.includeTestsMatching("*.verify.Journey")
    providers.gradleProperty("journey").orNull?.let { systemProperty("journey.file", rootProject.file(it).absolutePath) }
    systemProperty("journey.out", rootProject.file(providers.gradleProperty("journeyOut").orNull ?: "build/verify/journey").absolutePath)
    systemProperty("fixtures.dir", rootProject.file("harness/fixtures").absolutePath)
    outputs.upToDateWhen { false }
    testLogging.showStandardStreams = true
}

compose.desktop {
    application {
        mainClass = "io.gitlab.marcosfariasdev.tyba.desktop.MainKt"
        // why: the Flatpak builds libmpv into /app/lib (player comes in a later step).
        jvmArgs("-Djna.library.path=/app/lib", "-Dmpv.kmp.native.dir=/app/lib")
        // why: with no cap the heap grows to a quarter of RAM and never gives it back (1.9-3 GB measured, #8); 512m held at 2000 subscriptions
        // with no OOM, so 768m leaves headroom for image decodes. The periodic GC and free ratios return idle heap to the OS.
        // Keep scripts/portable.sh (which bypasses jvmArgs) in step.
        jvmArgs("-Xmx768m", "-XX:G1PeriodicGCInterval=60000", "-XX:MinHeapFreeRatio=10", "-XX:MaxHeapFreeRatio=30")
        // why: JDK 25 warns on, and a later JDK blocks, native calls (System.loadLibrary from bundled SQLite, JNA, Skiko) without it
        jvmArgs("--enable-native-access=ALL-UNNAMED")
        nativeDistributions {
            packageName = "tyba"
            // why: installers take only digits, so a pre-release like 0.10.0-alpha.1 packages as 0.10.0
            val numericVersion = project.version.toString().substringBefore('-')
            packageVersion = numericVersion
            // why: a macOS package refuses a 0.x version, so the DMG/PKG lifts the major to 1
            macOS { packageVersion = numericVersion.replace(Regex("^0\\."), "1.") }
            // why: FileKit's Linux picker talks D-Bus through dbus-java, which reads the uid from jdk.security.auth (UnixSystem);
            // the rest is what :desktop:suggestRuntimeModules lists
            modules("java.desktop", "java.instrument", "java.management", "java.sql", "jdk.security.auth", "jdk.unsupported")
        }
    }
}

// scripts/portable.sh: the app's jars for another OS, with that OS's Skia in place of this host's (jpackage builds only for its own OS)
listOf("windows-x64", "macos-arm64", "macos-x64").forEach { target ->
    val runtime = configurations.named("jvmRuntimeClasspath")
    val skia = configurations.create("portableSkia-$target") {
        isCanBeConsumed = false
        isTransitive = false
        withDependencies {
            val host = runtime.get().resolvedConfiguration.resolvedArtifacts.first { it.name.startsWith("skiko-awt-runtime-") }
            add(project.dependencies.create("org.jetbrains.skiko:skiko-awt-runtime-$target:${host.moduleVersion.id.version}"))
        }
    }
    tasks.register<Sync>("portableJars-$target") {
        from(tasks.named("jvmJar"))
        from(runtime.map { c -> c.filter { "linux-x64" !in it.name } })
        from(skia)
        into(layout.buildDirectory.dir("portable/$target/app"))
        // why: androidx and org.jetbrains.androidx publish jars with the same file name, so a cached jar takes its group as a prefix
        eachFile { file.parentFile?.parentFile?.parentFile?.parentFile?.takeIf { it.parentFile?.name == "files-2.1" }?.let { name = "${it.name}-$name" } }
    }
}
