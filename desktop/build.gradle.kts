plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
}

kotlin {
    jvmToolchain(21)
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
        }
        jvmTest.dependencies { implementation(libs.kotlin.test) }
    }
}

compose.desktop {
    application {
        mainClass = "io.gitlab.marcosfariasdev.tyba.desktop.MainKt"
        // why: the Flatpak builds libmpv into /app/lib (player comes in a later step).
        jvmArgs("-Djna.library.path=/app/lib", "-Dmpv.kmp.native.dir=/app/lib")
        nativeDistributions {
            packageName = "tyba"
            packageVersion = "1.0.0"
            modules("java.desktop", "jdk.unsupported")
        }
    }
}
