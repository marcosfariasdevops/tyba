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
        }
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
