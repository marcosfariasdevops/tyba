import com.diffplug.spotless.LineEnding

plugins {
    `kotlin-dsl`
    // why: build-logic is its own build, so the root build's tyba.spotless and tyba.detekt do not reach it; it applies the same tools with the same configuration (#756)
    alias(libs.plugins.spotless)
    alias(libs.plugins.detekt)
}

dependencies {
    // why: the root build puts these plugins on the classpath with their versions (apply false); here they are only compiled against
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.kotlin.compose.gradle.plugin)
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.detekt.gradle.plugin)
    compileOnly(libs.spotless.gradle.plugin)
    compileOnly(libs.kover.gradle.plugin)
    testImplementation(gradleTestKit())
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlin.test.junit5)
    testRuntimeOnly(libs.junit.platform.launcher)
    // why: config/detekt/detekt.yml configures the Compose rules, and detekt rejects a config key whose plugin is missing
    detektPlugins(libs.compose.rules.detekt)
}

val repoRoot = layout.settingsDirectory.dir("..")

spotless {
    lineEndings = LineEnding.UNIX
    kotlin {
        target("src/**/*.kt")
        ktlint(libs.versions.ktlint.get())
    }
    kotlinGradle { ktlint(libs.versions.ktlint.get()) }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(repoRoot.file("config/detekt/detekt.yml"))
    source.setFrom(layout.projectDirectory.dir("src"))
}

// why: the type-resolved tasks run every rule; the plain detekt task skips the ones that need types (#351), so CI runs this, as it runs detektChecks in the modules
tasks.register("detektChecks") {
    group = "verification"
    description = "Runs the type-resolved detekt tasks over the main and test sources."
    dependsOn("detektMain", "detektTest")
}

// why: the tests run the real task types in a Gradle ProjectBuilder, and the dependency-floor parity test runs a build through TestKit on the Gradle that runs
// this one, so it needs no download; it reads the root build script and the floors file, and VerifyJarsTest the verifier, which are therefore inputs
tasks.test {
    useJUnitPlatform()
    systemProperty("tyba.gradleHome", gradle.gradleHomeDir!!.absolutePath)
    systemProperty("tyba.root", repoRoot.asFile.absolutePath)
    inputs.files(repoRoot.file("build.gradle.kts"), repoRoot.file("gradle/dependency-floors.txt"), repoRoot.file("scripts/package/VerifyJars.java"))
        .withPropertyName("rootBuildInputs").withPathSensitivity(PathSensitivity.NONE)
}

gradlePlugin {
    plugins {
        register("detekt") {
            id = "tyba.detekt"
            implementationClass = "DetektPlugin"
        }
        register("spotless") {
            id = "tyba.spotless"
            implementationClass = "SpotlessPlugin"
        }
        register("kover") {
            id = "tyba.kover"
            implementationClass = "KoverPlugin"
        }
        register("kmp") {
            id = "tyba.kmp"
            implementationClass = "KmpPlugin"
        }
        register("kmpLibrary") {
            id = "tyba.kmp.library"
            implementationClass = "KmpLibraryPlugin"
        }
        register("compose") {
            id = "tyba.compose"
            implementationClass = "ComposePlugin"
        }
        register("uiLibrary") {
            id = "tyba.ui.library"
            implementationClass = "UiLibraryPlugin"
        }
        register("jvm") {
            id = "tyba.jvm"
            implementationClass = "JvmPlugin"
        }
        register("androidApplication") {
            id = "tyba.android.application"
            implementationClass = "AndroidApplicationPlugin"
        }
        register("androidTest") {
            id = "tyba.android.test"
            implementationClass = "AndroidTestPlugin"
        }
        register("coverageRatchet") {
            id = "tyba.coverage.ratchet"
            implementationClass = "CoverageRatchetPlugin"
        }
        register("pitest") {
            id = "tyba.pitest"
            implementationClass = "PitestPlugin"
        }
    }
}
