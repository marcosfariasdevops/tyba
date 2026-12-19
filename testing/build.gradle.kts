plugins {
    id("tyba.kmp")
    id("tyba.kover")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.sharedLogic)
            api(libs.kotlin.test)
            api(libs.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)
        }
        // why: kotlin.test's @Test needs its JUnit actual in a main source set too
        jvmMain.dependencies {
            api(libs.kotlin.test.junit)
            // why: the Showcase scenario signs the fake-channel extension with a throwaway Ed25519 key
            implementation(libs.bouncycastle)
        }
    }
}
