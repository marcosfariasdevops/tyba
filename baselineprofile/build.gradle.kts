plugins {
    id("tyba.android.test")
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "io.gitlab.marcosfariasdev.tyba.baselineprofile"
    defaultConfig {
        // why: Macrobenchmark and baseline profile generation need API 28; the module matches the app's minSdk from the catalog
        minSdk = libs.versions.android.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    targetProjectPath = ":app:androidApp"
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
