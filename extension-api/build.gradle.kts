plugins {
    id("tyba.kmp.library")
    id("tyba.kover")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    // why: the extension contract is what third-party code compiles against (ADR 0003), so the style the guide only asks for is a build rule here
    explicitApi()
    sourceSets {
        commonMain.dependencies { api(libs.serialization.json) }
        commonTest.dependencies { implementation(libs.kotlin.test) }
    }
}
