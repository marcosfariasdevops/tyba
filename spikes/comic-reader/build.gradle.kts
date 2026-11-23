plugins {
    kotlin("jvm") version "2.4.21"
    id("org.jetbrains.compose") version "1.12.2"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
}

kotlin { jvmToolchain(21) }

val zoomimage = "1.7.0"

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("io.github.panpf.zoomimage:zoomimage-compose-coil3:$zoomimage")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-ktor3:3.6.3")
    implementation("io.ktor:ktor-client-okhttp:3.6.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    testImplementation(compose.desktop.uiTestJUnit4)
    testImplementation(kotlin("test"))
}

tasks.test {
    maxHeapSize = "768m"
    forkEvery = 1
    testLogging { showStandardStreams = true; events("passed", "failed") }
}

tasks.register<Copy>("zoomSources") {
    from(configurations.detachedConfiguration(
        dependencies.create("io.github.panpf.zoomimage:zoomimage-compose-jvm:$zoomimage:sources"),
        dependencies.create("io.github.panpf.zoomimage:zoomimage-core-jvm:$zoomimage:sources"),
        dependencies.create("io.github.panpf.zoomimage:zoomimage-compose-coil3-core-jvm:$zoomimage:sources"),
    ).apply { isTransitive = false }.map { zipTree(it) })
    into(layout.buildDirectory.dir("zoomsrc"))
}
