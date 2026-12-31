plugins { id("tyba.jvm") }

dependencies {
    testImplementation(libs.kotlin.test)
    testImplementation(libs.konsist)
}

// why: ArchitectureTest (Konsist) reads every Kotlin file of the repo, not only its classpath, so they are inputs of the test task;
// otherwise the build cache replays a pass after a change in another module breaks a rule (#451)
val repoKotlin = fileTree(layout.settingsDirectory) {
    include("**/*.kt", "**/*.kts")
    exclude(".git/**", "**/build/**", "**/.gradle/**", "**/.kotlin/**")
}
tasks.named<Test>("test") {
    // why: Konsist holds the parsed tree of every Kotlin file of the repo, which outgrew Gradle's default of 512 MB
    maxHeapSize = "1g"
    inputs.files(repoKotlin).withPropertyName("repoKotlin").withPathSensitivity(PathSensitivity.RELATIVE)
}
