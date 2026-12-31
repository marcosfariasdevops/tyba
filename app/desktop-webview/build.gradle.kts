plugins {
    id("tyba.jvm")
    id("tyba.kover")
    alias(libs.plugins.kotlin.serialization)
}

// why: #2402, the desktop app and tyba-harness drive the same web engines, and the harness must not take the app's UI with them
dependencies {
    implementation(projects.core.sharedLogic)
    implementation(libs.jna)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.coroutines.test)
}

optInExperimentalCoroutinesApiInTests()
