plugins {
    id("tyba.kmp.library")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    // why: the extension contract is what third-party code compiles against (ADR 0002), so the style the guide only asks for is a build rule here
    explicitApi()
    sourceSets {
        commonMain.dependencies { api(libs.serialization.json) }
    }
}
