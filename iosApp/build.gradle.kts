import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    id("tyba.compose")
}

// why: #1625, a prototype that settings.gradle.kts includes only with -Pios; it has iOS targets alone, so none of the module conventions fit
kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        // why: static, so the app is one binary with no framework to embed or sign
        target.binaries.framework {
            baseName = "TybaKit"
            isStatic = true
            binaryOption("bundleId", "io.gitlab.marcosfariasdev.tyba.kit")
        }
    }
    sourceSets {
        iosMain.dependencies {
            implementation(projects.sharedUI)
            implementation(libs.bundles.ui.compose)
            implementation(libs.bundles.ui.koin)
            implementation(libs.okio)
        }
    }
}

tasks.withType<KotlinCompilationTask<*>>().configureEach { compilerOptions.allWarningsAsErrors.set(true) }
