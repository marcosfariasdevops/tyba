plugins { id("tyba.kmp") }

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
        // why: the architecture rules read the whole repo's Kotlin source; they run here because :testing sees every module's files from the root
        jvmTest.dependencies { implementation(libs.konsist) }
        // why: kotlin.test's @Test needs its JUnit actual in a main source set too
        jvmMain.dependencies {
            api(kotlin("test-junit"))
            // why: the Showcase scenario signs the fake-channel extension with a throwaway Ed25519 key
            implementation(libs.bouncycastle)
        }
    }
}

// why: ArchitectureTest (Konsist) reads every Kotlin file of the repo, not only its classpath, so they are inputs of the test task;
// otherwise the build cache replays a pass after a change in another module breaks a rule (#451)
val repoKotlin = rootProject.fileTree(rootProject.layout.projectDirectory) {
    include("**/*.kt", "**/*.kts")
    exclude(".git/**", "**/build/**", "**/.gradle/**", "**/.kotlin/**")
}
tasks.named<Test>("jvmTest") {
    inputs.files(repoKotlin).withPropertyName("repoKotlin").withPathSensitivity(PathSensitivity.RELATIVE)
}
