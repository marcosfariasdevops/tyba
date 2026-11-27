---
id: 001.6
title: "Android: app-specific baseline profile with a Macrobenchmark generator"
wave: 001
depends_on: []
---

## Goal
Issue #271. Add a `:baselineprofile` module (the androidx.baselineprofile Gradle plugin, a `com.android.test` module) with a Macrobenchmark journey (cold start, switch tabs, scroll the Feed, open an item) that generates an app-specific baseline profile for `:androidApp` on a Gradle managed device, plus a startup and a Feed-scroll Macrobenchmark to measure the gain. `androidx.profileinstaller` (already a dependency since #263) installs the profile on sideloaded installs. Generate and commit `baseline-prof.txt` if the managed device runs on this machine; otherwise land the module, journey and benchmarks and document the generation step.

## Scope
In: the new module, catalog entries, wiring in `:androidApp`, the generated profile when it can be generated, one line in AGENTS.md on how to regenerate.
Not in: CI jobs that run an emulator, changes to app code beyond what the journey needs (none expected), desktop.

## Files
- `settings.gradle.kts`
- `build.gradle.kts`
- `gradle/libs.versions.toml`
- `androidApp/build.gradle.kts`
- `baselineprofile/build.gradle.kts` (new)
- `baselineprofile/src/main/AndroidManifest.xml` (new, only if the plugin needs one)
- `baselineprofile/src/main/kotlin/BaselineProfileGenerator.kt` (new)
- `baselineprofile/src/main/kotlin/StartupBenchmark.kt` (new)
- `baselineprofile/src/main/kotlin/FeedScrollBenchmark.kt` (new)
- `baselineprofile/src/main/kotlin/Journey.kt` (new)
- `androidApp/src/release/generated/baselineProfiles/baseline-prof.txt` (new, generated; only if generation runs here)
- `AGENTS.md`

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #271`, except the last commit of this plan, which ends with `Closes #271`.
- Before each commit run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it).
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`PrefTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`, with targeted tasks; never the full `check`.

### Where things are today (verified)
- Gradle 9.9.1, AGP 9.5.1 (`agp` in `gradle/libs.versions.toml`), Kotlin 2.4.21, JDK 25 (`jdk`), SDK levels `android-compileSdk = 37`, `android-minSdk = 26`, `android-targetSdk = 36`. `profileinstaller = 1.4.1` is already in `:androidApp`.
- `settings.gradle.kts`: `include(":extension-api", ":sharedLogic", ":testing", ":sharedUI", ":androidApp", ":desktopApp", ":harness")`, type-safe project accessors on.
- Root `build.gradle.kts` declares every plugin with `alias(libs.plugins.x) apply false`; spotless (ktlint) applies to every subproject, kover only to the `measured` list (leave the new module out of it).
- `androidApp/build.gradle.kts`: `plugins { id("tyba.android.application"); alias(libs.plugins.kotlin.compose) }`, namespace and applicationId `io.gitlab.marcosfariasdev.tyba`, release `isMinifyEnabled = true`, ABI splits (arm64-v8a, armeabi-v7a, x86_64, x86 + universal), a `fetchWireproxy` task that adds prebuilt binaries to jniLibs (cached in `build/wireproxy-cache`).
- The convention plugins (`build-logic/convention/src/main/kotlin/Conventions.kt`) cover `com.android.application` and the KMP library only; one test module does not justify a new convention (AGENTS.md: a setting goes there when more than one module needs it), so configure SDK levels and the JDK inline from the catalog (`libs.versions.android.compileSdk.get().toInt()` etc., `kotlin { jvmToolchain(libs.versions.jdk.get().toInt()) }` or the AGP built-in Kotlin equivalent the app module uses).
- The machine has /dev/kvm and an Android SDK (`sdk.dir` in local.properties) but no system images. `:androidApp:compileReleaseKotlin` is a real task here.
- The bottom navigation destinations are Feed, Library, Browse (ADR 0046); a fresh install has no subscriptions, so the Feed may be empty.

### 1. Catalog and plugin declarations
- In `gradle/libs.versions.toml` add a `benchmark` version (the newest androidx.benchmark / baselineprofile release that supports AGP 9.5; check Google's Maven metadata at https://dl.google.com/dl/android/maven2/androidx/benchmark/group-index.xml and the release notes; write a `# why:` comment if you have to pin an older one), `uiautomator` and `androidx-test-junit` versions; libraries `benchmark-macro-junit4` (`androidx.benchmark:benchmark-macro-junit4`), `androidx-test-junit` (`androidx.test.ext:junit`), `uiautomator` (`androidx.test.uiautomator:uiautomator`); plugins `android-test` (`com.android.test`, `version.ref = "agp"`) and `baselineprofile` (`androidx.baselineprofile`, `version.ref = "benchmark"`).
- Root `build.gradle.kts`: `alias(libs.plugins.android.test) apply false` and `alias(libs.plugins.baselineprofile) apply false`.
- `settings.gradle.kts`: add `":baselineprofile"` to the include list.
Commit.

### 2. The module
`baselineprofile/build.gradle.kts`: plugins `com.android.test` and `androidx.baselineprofile`; `android { namespace = "io.gitlab.marcosfariasdev.tyba.baselineprofile"; compileSdk = catalog; defaultConfig { minSdk = 28; targetSdk = catalog; testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }; targetProjectPath = ":androidApp"; testOptions.managedDevices { a device named `pixel6Api34`: Pixel 6, API 34, `systemImageSource = "aosp"` (x86_64) } }`; `baselineProfile { managedDevices += "pixel6Api34"; useConnectedDevices = false }`; dependencies `implementation(libs.androidx.test.junit)`, `implementation(libs.uiautomator)`, `implementation(libs.benchmark.macro.junit4)`. Use the AGP 9 DSL names that compile (the managed-device DSL moved between AGP versions; follow the AGP 9 docs).
Sources (package `io.gitlab.marcosfariasdev.tyba.baselineprofile`; ADR 0077: the directory omits the package prefix, so files sit directly in `src/main/kotlin/`):
- `Journey.kt`: `fun MacrobenchmarkScope.coldStartAndBrowse()`: `pressHome(); startActivityAndWait()`; wait for the navigation bar (`device.wait(Until.hasObject(By.desc("Library")), 10_000)` or by text; read the real labels from `sharedUI` strings), tap Library, Browse, Feed; fling the Feed's list down and up if it has items; open the first media card if one exists (by its content description or a test tag exposed with `Modifier.semantics { testTagsAsResourceId = true }` only if the app already sets it; do not add app code for this unless nothing else works, and then only that modifier at the root of `App` behind no flag). Every step must tolerate an empty Feed.
- `BaselineProfileGenerator.kt`: `@RunWith(AndroidJUnit4::class) class BaselineProfileGenerator { @get:Rule val rule = BaselineProfileRule(); @Test fun generate() = rule.collect(packageName = "io.gitlab.marcosfariasdev.tyba", includeInStartupProfile = true) { coldStartAndBrowse() } }`.
- `StartupBenchmark.kt` and `FeedScrollBenchmark.kt`: `MacrobenchmarkRule`, `StartupTimingMetric` / `FrameTimingMetric`, each run with `CompilationMode.None()` and `CompilationMode.Partial(BaselineProfileMode.Require)`, `StartupMode.COLD`, 5 iterations.
Commit.

### 3. Wire the app
In `androidApp/build.gradle.kts`: `alias(libs.plugins.baselineprofile)` in `plugins`; `dependencies { baselineProfile(projects.baselineprofile) }`; `baselineProfile { automaticGenerationDuringBuild = false; saveInSrc = true }` (generation is a manual step, so release builds never need an emulator). Keep `implementation(libs.profileinstaller)`. Check: `flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileReleaseKotlin :baselineprofile:assemble`. Commit.

### 4. Generate (best effort, may need the network to download the system image)
Run `flock /tmp/tyba-gradle.lock ./gradlew :androidApp:generateBaselineProfile` (or the task name the plugin prints with `--dry-run`), in the background with a timeout of about 45 minutes. If it produces `androidApp/src/release/generated/baselineProfiles/baseline-prof.txt`, commit it (and `startup-prof.txt` if made). If the managed device cannot start here (no image, no KVM access, emulator crash), do not commit a partial or hand-written profile; say so in your final report with the error's last lines.

### 5. Document
In `AGENTS.md`, add to the "Run" bullet one sentence: regenerate the Android baseline profile with `./gradlew :androidApp:generateBaselineProfile` (Gradle managed device `pixel6Api34`, needs KVM; commit `androidApp/src/release/generated/baselineProfiles/`), and measure with `./gradlew :baselineprofile:pixel6Api34BenchmarkReleaseAndroidTest` (use the real task name). Commit with `Closes #271`.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileReleaseKotlin :baselineprofile:assemble
flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin :desktopApp:compileKotlin
grep -q ':baselineprofile' settings.gradle.kts
```

## Risks
- AGP 9.5 is newer than many baselineprofile plugin releases; if no released plugin supports it, use the newest alpha and say why in a `# why:` catalog comment. If none works at all, stop and report it instead of downgrading AGP.
- `:baselineprofile:assemble` may want the target app's `nonMinifiedRelease` variant, which runs `fetchWireproxy`; it reads `build/wireproxy-cache` or the build cache and only downloads when both are empty.
- The release build is minified (R8); the plugin's `nonMinifiedRelease`/`benchmarkRelease` variants handle that. Keep ProGuard rules untouched unless the generator fails on a stripped class.
- A fresh emulator has an empty Feed, so the generated profile covers start-up, navigation and empty-state screens more than the Feed's cards; note this in your report.
