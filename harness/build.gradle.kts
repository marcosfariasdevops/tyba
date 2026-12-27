plugins {
    id("tyba.jvm")
    id("tyba.kover")
    alias(libs.plugins.kotlin.serialization)
    application
}

dependencies {
    implementation(projects.sharedLogic)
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
}
