plugins {
    id("tyba.jvm")
    id("tyba.kover")
    alias(libs.plugins.kotlin.serialization)
    application
}

dependencies {
    implementation(projects.core.sharedLogic)
    // why: record loads the pages of an extension with webview in the system's web engine, as the app does (#2402)
    implementation(projects.app.desktopWebview)
    implementation(libs.bouncycastle)
    implementation(libs.ktor.client.core)
    runtimeOnly(libs.slf4j.nop)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.coroutines.test)
}

optInExperimentalCoroutinesApiInTests()

application {
    mainClass = "io.gitlab.marcosfariasdev.tyba.harness.MainKt"
    applicationName = "tyba-harness"
    // why: JDK 25 warns on native calls without it, and looking for the web engine goes through JNA
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}
