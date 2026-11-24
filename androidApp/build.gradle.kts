plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

kotlin { jvmToolchain(25) }

android {
    namespace = "io.gitlab.marcosfariasdev.tyba"
    compileSdk = 37
    defaultConfig {
        applicationId = "io.gitlab.marcosfariasdev.tyba"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = project.version.toString()
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // TODO: signingConfig from a CI variable (keystore + passwords); unsigned until then.
        }
    }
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
    }
}

dependencies {
    implementation(project(":ui"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.muxer)
    implementation(libs.work.runtime)
    implementation(libs.biometric)
    implementation(libs.fragment)
    // why: ADR 0034, the in-app pairing scanner: CameraX for frames, ZXing core to decode them (no ML Kit or Play Services)
    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    implementation(libs.zxing.core)
    // why: jmDNS (device sync) logs through SLF4J; without a provider it prints a warning at start
    runtimeOnly(libs.slf4j.nop)
}
