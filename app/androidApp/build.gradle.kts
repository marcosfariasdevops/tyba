import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.HostTestBuilder
import com.android.build.api.variant.SigningConfigInfo
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.TaskProvider
import java.io.File
import java.security.KeyStore

plugins {
    id("tyba.android.application")
    id("tyba.compose")
    alias(libs.plugins.baselineprofile)
}

// why: ADR 0009, the prebuilt wireproxy release per ABI, pinned by sha256 (checked against the release's checksums.txt)
val wireproxyVersion = "v1.1.3"
val wireproxyAbis = mapOf(
    "arm64-v8a" to ("linux_arm64" to "370e00bd2167960d1ecd1c3c1439715bbaa94a0a110a2040468670c9af6021b6"),
    "armeabi-v7a" to ("linux_arm" to "19bbc5571f8f7a00e35f6f0d653201f25de2ce1a25659e4a45fb9e00929c954c"),
    "x86_64" to ("linux_amd64" to "e88c1d090740373fc606c1bafd81d9a5eadc642cce5667616e20e9d7a444f51c"),
    "x86" to ("linux_386" to "e24340318d5e9ea5f9e5746ec80370736d8712c76c5fa9868d449d69d2373244"),
)

// why: Android needs a versionCode that grows with every release; X.Y.Z[-alpha.N|-beta.N] maps to ((X*100+Y)*100+Z)*1000+pre, with pre = N
// for alpha, 400+N for beta and 999 for stable, so a stable build outranks its own prereleases (0.10.0-alpha.19 is 1_000_019).
// X <= 20 keeps the final `* 10` ABI slot below Int.MAX_VALUE; anything unparseable (0.0.0 without tags) is treated as stable.
fun versionCodeOf(version: String): Int {
    val match = Regex("""(\d+)\.(\d+)\.(\d+)(?:-(alpha|beta)\.(\d+))?""").matchEntire(version)
    val (x, y, z) = (1..3).map { match?.groupValues?.get(it)?.toInt() ?: 0 }
    require(x <= 20 && y < 100 && z < 100) { "version $version does not fit a versionCode" }
    val n = match?.groupValues?.get(5)?.toIntOrNull() ?: 0
    require(n < 400) { "prerelease number of $version does not fit a versionCode" }
    val pre = when (match?.groupValues?.get(4)) {
        "alpha" -> n
        "beta" -> 400 + n
        else -> 999
    }
    return ((x * 100 + y) * 100 + z) * 1000 + pre
}

// why: Android execs only from nativeLibraryDir, so each ABI's binary goes into jniLibs as <abi>/libwireproxy.so
val fetchWireproxy = wireproxyAbis.map { (abi, release) ->
    tasks.register<FetchArchive>("fetchWireproxy-$abi") {
        url = "https://github.com/windtf/wireproxy/releases/download/$wireproxyVersion/wireproxy_${release.first}.tar.gz"
        sha256 = release.second
        entries = mapOf("wireproxy" to "$abi/libwireproxy.so")
        into = layout.buildDirectory.dir("generated/wireproxy/$abi")
    }
}

// why: ADR 0028, the torrent engine's native library per ABI
val fetchJlibtorrent = Jlibtorrent.ANDROID.map { (abi, artifact) ->
    tasks.register<FetchArchive>("fetchJlibtorrent-$abi") {
        url = artifact.url
        sha256 = artifact.sha256
        entries = mapOf("lib/$abi/libjlibtorrent.so" to "$abi/libjlibtorrent.so")
        into = layout.buildDirectory.dir("generated/jlibtorrent/$abi")
    }
}

// why: ADR 0031 and ADR 0032, these libraries have no prebuilt release, so the app builds them for its four ABIs
val deviceLibraries = listOf("translation", "speech").map { name ->
    tasks.register<BuildDeviceLibrary>("${name}Library") {
        library = name
        target = "android"
        crate = layout.settingsDirectory.dir("core/sharedLogic/$name")
        script = layout.settingsDirectory.file("scripts/package/device-library.sh")
        androidSdk = androidComponents.sdkComponents.sdkDirectory
        into = layout.buildDirectory.dir("generated/$name")
    }
}
// why: both may have to install the same Rust compiler first, which rustup cannot do twice at once
deviceLibraries.zipWithNext { first, next -> next.configure { mustRunAfter(first) } }

// why: CI signs with the release key from its secrets (TYBA_APK_KS, TYBA_APK_PASS, TYBA_APK_ALIAS); a local release build
// falls back to the debug key, so it installs for a test but never passes for a published APK
// why: a provider keeps the signing secrets and host home unread until a release build needs them
// why: the lambdas live in a function and capture only its locals, so the configuration cache never has to serialize the build script
fun releaseSigningProvider(projectDir: File): Provider<SigningConfigInfo> {
    val storeType = KeyStore.getDefaultType()
    return providers.environmentVariable("TYBA_APK_KS")
        .orElse(providers.systemProperty("user.home").map { File(it, ".android/debug.keystore").absolutePath })
        .map { path -> File(path).let { if (it.isAbsolute) it else File(projectDir, path) } }
        .zip(
            providers.environmentVariable("TYBA_APK_PASS").orElse("android").zip(
                providers.environmentVariable("TYBA_APK_ALIAS").orElse("androiddebugkey"),
            ) { password, alias -> password to alias },
        ) { storeFile, passwordAndAlias ->
            val (password, alias) = passwordAndAlias
            SigningConfigInfo(storeFile, password, alias, password, storeType)
        }
}
val releaseSigning = releaseSigningProvider(layout.projectDirectory.asFile)

android {
    namespace = "io.gitlab.marcosfariasdev.tyba"
    // why: #438, lint checks the app's code, not its unit tests (src/test, plain JVM and Robolectric), so lint's unit-test and android-test analyses of the debug variant are skipped
    lint { ignoreTestSources = true }
    defaultConfig {
        applicationId = "io.gitlab.marcosfariasdev.tyba"
        versionCode = versionCodeOf(project.version.toString()) * 10
        versionName = project.version.toString()
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // why: naming a file drops the default rules, so they are named too
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    // why: AGP turns on Compose Preview with the Compose plugin and its generate<Variant>ComposePreviewRunfiles task refuses to
    // configure unless every variant has unit tests that package resources, which broke `./gradlew tasks --all` (#348)
    testOptions.unitTests.isIncludeAndroidResources = true
    // why: docs/player.md, the segment lookup's tests build Media3's HLS and DASH models, whose URL helpers call TextUtils.isEmpty and Uri.parse;
    // the android.jar stubs then return defaults instead of throwing, and Media3's own string parsing gives the same result
    testOptions.unitTests.isReturnDefaultValues = true
    // why: #133, one APK per ABI (the native libraries of the other three are most of the weight) plus the universal one
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
            isUniversalApk = true
        }
    }
    // why: the BouncyCastle jars (device sync TLS) each ship META-INF/LICENSE.md, and the release merge refuses duplicates
    packaging {
        resources.excludes += "META-INF/LICENSE.md"
        // why: Android execs only from nativeLibraryDir, which needs extracted libs; it is a Go executable, not a library, so it must not be stripped
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += "**/libwireproxy.so"
        }
    }
}

androidComponents {
    beforeVariants { it.hostTests[HostTestBuilder.UNIT_TEST_TYPE]?.enable = true }
    onVariants { variant ->
        if (variant.buildType == "release") {
            variant.signingConfig.from(releaseSigning)
            // why: the release unit tests exist only for Compose Preview's resource validation; disable the task and clear its inputs
            // and dependencies so test and check do not compile the release variants for nothing
            variant.hostTests[HostTestBuilder.UNIT_TEST_TYPE]?.withTestTaskProvider { testTask ->
                testTask.configure {
                    enabled = false
                    setDependsOn(emptyList<Any>())
                    classpath = files()
                    testClassesDirs = files()
                }
            }
        }
        (fetchWireproxy + fetchJlibtorrent).forEach { variant.sources.jniLibs?.addGeneratedSourceDirectory(it, FetchArchive::into) }
        deviceLibraries.forEach { variant.sources.jniLibs?.addGeneratedSourceDirectory(it, BuildDeviceLibrary::into) }
        // why: each split APK needs its own code, and a device-specific APK may replace the universal one of the same release
        variant.outputs.forEach { out ->
            val abi = out.filters.firstOrNull { it.filterType == com.android.build.api.variant.FilterConfiguration.FilterType.ABI }?.identifier
            val offset = mapOf("armeabi-v7a" to 1, "arm64-v8a" to 2, "x86" to 3, "x86_64" to 4)[abi] ?: 0
            out.versionCode.set(versionCodeOf(project.version.toString()) * 10 + offset)
        }
        // why: the release names: the universal APK keeps the plain one, each ABI's own APK carries its ABI
        if (variant.name == "release") {
            val apkName = "tyba-${project.version}-android"
            registerReleaseApks(variant.artifacts.get(SingleArtifact.APK), apkName)
        }
    }
}

// why: the release unit tests exist only for Compose Preview (above); the debug unit tests cover the app's own logic, so `test` keeps
// only them and does not compile the three release variants for nothing
tasks.matching { it.name == "test" }.configureEach {
    setDependsOn(dependsOn.filterNot { it is TaskProvider<*> && it.name.endsWith("ReleaseUnitTest") })
}

// why: generation is manual (an emulator is needed), so release builds never run it; the profile is committed under src/release
baselineProfile {
    automaticGenerationDuringBuild = false
    saveInSrc = true
}

// why: #1096, AndroidRoomTest and the other Robolectric tests get the framework jar from Gradle, not from Maven Central mid-run
robolectricOffline()

val hostSqliteNatives = configurations.dependencyScope("hostSqliteNatives")
val hostSqlite = configurations.resolvable("hostSqlite") {
    extendsFrom(hostSqliteNatives)
    isTransitive = false
}

dependencies {
    baselineProfile(projects.baselineprofile)
    implementation(projects.app.sharedUI)
    implementation(libs.koin.android)
    implementation(libs.androidx.activity.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource.okhttp)
    // why: Media3 takes AppNetwork.okHttp(relay); sharedLogic keeps OkHttp off its API (#714), so the app pins the version it runs with
    implementation(libs.okhttp)
    implementation(libs.media3.muxer)
    // why: docs/player.md, MediaExtractorCompat reads an HLS or DASH segment from the playback cache with the extractors playback uses
    implementation(libs.media3.inspector)
    implementation(libs.work.runtime)
    // why: ADR 0003, ProxyController and ProfileStore for sandboxed AppNetwork-routed WebView
    implementation(libs.androidx.webkit)
    // why: compiles the baseline profiles that Compose and AndroidX ship, which a sideloaded install never gets from the Play Store
    implementation(libs.profileinstaller)
    implementation(libs.biometric)
    implementation(libs.fragment)
    // why: docs/sync.md, the in-app pairing scanner: CameraX for frames, ZXing core to decode them (no ML Kit or Play Services)
    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    implementation(libs.zxing.core)
    // why: jmDNS (device sync) logs through SLF4J; without a provider it prints a warning at start
    runtimeOnly(libs.slf4j.nop)
    // why: #298, watches destroyed activities, fragments and view models for leaks; debug only, so release carries none of it
    debugImplementation(libs.leakcanary.android)
    // why: the Android plugin does not pick kotlin-test's JUnit variant from the test task, as the JVM plugin does
    testImplementation(libs.kotlin.test.junit5)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.koin.test)
    testRuntimeOnly(libs.junit.platform.launcher)
    // why: #767, AndroidRoomTest opens the database with Android Room and the Android bundled driver on Robolectric
    testImplementation(libs.robolectric)
    testImplementation(libs.junit4)
    testImplementation(libs.room.runtime)
    testImplementation(libs.sqlite.bundled)
    testRuntimeOnly(libs.junit.vintage.engine)
    add(hostSqliteNatives.name, libs.androidx.sqlite.bundled.jvm)
}

// why: #767, the Android bundled driver ships only Android ABIs, and it loads androidx.sqlite.driver.bundled.path/name before its own
// library, so the unit tests point it at the same version's natives for the host from the JVM artifact
val hostSqliteDir = providers.systemProperty("os.name").zip(providers.systemProperty("os.arch")) { osName, arch ->
    val os = osName.lowercase()
    val archDir = if (arch in setOf("aarch64", "arm64")) "arm64" else "x64"
    when {
        "windows" in os -> "windows_$archDir"
        "mac" in os -> "osx_$archDir"
        else -> "linux_$archDir"
    }
}
val unpackHostSqlite = tasks.register<Sync>("unpackHostSqlite") {
    description = "Unpacks the host's bundled SQLite natives for the unit tests."
    // why: the provider is read when the lazy task is configured, so the pattern is stored without a script-capturing filter
    include("natives/${hostSqliteDir.get()}/*")
    from({ hostSqlite.get().files.map { zipTree(it) } }) {
        eachFile { path = name }
    }
    includeEmptyDirs = false
    into(layout.buildDirectory.dir("host-sqlite"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    val natives = layout.buildDirectory.dir("host-sqlite")
    inputs.files(unpackHostSqlite).withPropertyName("hostSqlite").withPathSensitivity(PathSensitivity.NONE)
    jvmArgumentProviders += CommandLineArgumentProvider {
        listOf("-Dandroidx.sqlite.driver.bundled.path=${natives.get().asFile}", "-Dandroidx.sqlite.driver.bundled.name=${System.mapLibraryName("sqliteJni")}")
    }
}
