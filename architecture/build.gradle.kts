plugins { id("tyba.jvm") }

dependencies {
    testImplementation(libs.kotlin.test)
    // why: the tyba.jvm convention opts in to the coroutines test API, which must resolve
    testImplementation(libs.coroutines.test)
    testImplementation(libs.konsist)
}

// why: ArchitectureTest (Konsist) reads every Kotlin file of the repo, not only its classpath, so they are inputs of the test task;
// otherwise the build cache replays a pass after a change in another module breaks a rule (#451)
val repoKotlin = rootProject.fileTree(rootProject.layout.projectDirectory) {
    include("**/*.kt", "**/*.kts")
    exclude(".git/**", "**/build/**", "**/.gradle/**", "**/.kotlin/**")
}
tasks.named<Test>("test") {
    inputs.files(repoKotlin).withPropertyName("repoKotlin").withPathSensitivity(PathSensitivity.RELATIVE)
}
