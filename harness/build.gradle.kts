plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

kotlin { jvmToolchain(libs.versions.jdk.get().toInt()) }

dependencies {
    implementation(projects.sharedLogic)
    implementation(libs.bouncycastle)
    implementation(libs.ktor.client.core)
    runtimeOnly(libs.slf4j.nop)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.coroutines.test)
}

application {
    mainClass = "io.gitlab.marcosfariasdev.tyba.harness.MainKt"
    applicationName = "tyba-harness"
}
