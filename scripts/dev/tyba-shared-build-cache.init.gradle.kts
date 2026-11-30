// Local tyba builds share the CI runner's build cache (the forgejo-ci-cache volume): a task CI ran is a cache hit here and the reverse.
// Same JDK on both sides (Temurin 25.0.5.1). Remove this file to go back to ~/.gradle/caches/build-cache-1.
// A template: scripts/dev/setup.sh copies it to ~/.gradle/init.d with the directory set to the volume's real mountpoint.
settingsEvaluated {
    if (rootProject.name == "tyba") {
        buildCache {
            local {
                directory = File("@BUILD_CACHE@")
            }
        }
    }
}
