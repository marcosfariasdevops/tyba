plugins {
    kotlin("jvm") version "2.4.21"
    id("org.jetbrains.compose") version "1.12.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(compose.desktop.currentOs)
    // why: mpv_kmp's Gradle plugin only bundles host libmpv; the Flatpak builds libmpv into /app/lib instead.
    implementation("com.guyuuan.kmp.mpv:core:0.1.0")
    implementation("com.guyuuan.kmp.mpv:compose:0.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("net.java.dev.jna:jna:5.19.1")
    implementation("co.touchlab:kermit:2.1.0")
}

compose.desktop {
    application {
        mainClass = "MainKt"
        jvmArgs("-Djna.library.path=/app/lib", "-Dmpv.kmp.native.dir=/app/lib")
        nativeDistributions {
            packageName = "tyba-spike-mpv"
            packageVersion = "1.0.0"
            modules("java.desktop", "jdk.unsupported")
        }
    }
}
