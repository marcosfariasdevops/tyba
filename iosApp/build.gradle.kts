import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    id("tyba.compose")
    id("tyba.spotless")
    id("tyba.detekt")
}

// why: settings.gradle.kts includes it only with -Pios; it has iOS targets alone, so none of the module conventions fit
kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        // why: static, so the app is one binary with no framework to embed or sign
        target.binaries.framework {
            baseName = "TybaKit"
            isStatic = true
            freeCompilerArgs += "-Xdisable-phases=DevirtualizationAnalysis"
            binaryOption("bundleId", "io.gitlab.marcosfariasdev.tyba.kit")
        }
    }
    sourceSets {
        iosMain.dependencies {
            implementation(projects.sharedUI)
            implementation(libs.bundles.ui.compose)
            implementation(libs.bundles.ui.koin)
            implementation(libs.okio)
            // why: only for its Kotlin view of libmpv's C functions, which a Linux host cannot generate; the libraries come from MPVKit
            // (scripts/ios/libmpv.sh)
            implementation(libs.mpv.kmp.core)
        }
    }
}

tasks.withType<KotlinCompilationTask<*>>().configureEach { compilerOptions.allWarningsAsErrors.set(true) }
