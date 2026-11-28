plugins {
    id("tyba.detekt")
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

kotlin { jvmToolchain(libs.versions.jdk.get().toInt()) }

android {
    namespace = "io.gitlab.marcosfariasdev.tyba.baselineprofile"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    defaultConfig {
        minSdk = 28
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    targetProjectPath = ":androidApp"
    // why: generation is a manual step on a Gradle managed device (needs KVM), so no connected device is assumed
    testOptions.managedDevices.localDevices {
        create("pixel6Api34") {
            device = "Pixel 6"
            apiLevel = 34
            systemImageSource = "aosp"
            testedAbi = "x86_64"
        }
    }
}

baselineProfile {
    managedDevices += "pixel6Api34"
    useConnectedDevices = false
}

dependencies {
    implementation(libs.androidx.test.junit)
    implementation(libs.uiautomator)
    implementation(libs.benchmark.macro.junit4)
}
