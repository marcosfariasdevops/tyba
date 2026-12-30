plugins {
    id("tyba.kmp.library")
    id("tyba.kover")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    // why: the extension contract is what third-party code compiles against (ADR 0003), so the style the guide only asks for is a build rule here
    explicitApi()
    // why: a change to what third-party code compiles against is a versioned API change (ADR 0004), so checkKotlinAbi fails until the dump
    // in api/ is updated (docs/extensions.md); the DSL is still experimental in Kotlin 2.4
    @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class)
    abiValidation()
    sourceSets {
        commonMain.dependencies { api(libs.serialization.json) }
        commonTest.dependencies { implementation(libs.kotlin.test) }
    }
}
