// why: ci.yml's gradle-home job runs the gate's tasks only to fill the Gradle home. The tests job runs on arm64, so on this x64 job its
// test results miss the build cache (the test runtime classpath differs by architecture) and every test would run again (#2052)
gradle.lifecycle.beforeProject {
    tasks.withType<AbstractTestTask>().configureEach {
        onlyIf("gradle-home runs no tests") { false }
    }
}
