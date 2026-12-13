import com.android.build.api.variant.KotlinMultiplatformAndroidComponentsExtension
import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.attributes.java.TargetJvmEnvironment
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import java.util.Properties

plugins {
    id("tyba.kmp.library")
    id("tyba.kover")
    id("tyba.pitest")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

kotlin {
    enableAndroidHostTest()
    // why: Room KMP needs TybaDatabaseConstructor as an expect object whose actuals KSP generates, and expect/actual classes are still Beta
    compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes")
    // why: :sharedLogic is the shared library every module compiles against, so public is a rule and not a convention
    explicitApi()
    // why: #720, atomics come from kotlin.concurrent.atomics (multiplatform stdlib) instead of java.util.concurrent.atomic, and the stdlib still marks them experimental
    sourceSets.configureEach { languageSettings.optIn("kotlin.concurrent.atomics.ExperimentalAtomicApi") }
    sourceSets {
        commonMain.dependencies {
            api(projects.extensionApi)
            // why: its Instant, LocalDate and TimeZone are in the public API of this module
            api(libs.kotlinx.datetime)
            implementation(libs.quickjs)
            implementation(libs.ktor.client.core)
            implementation(libs.ksoup)
            implementation(libs.markdown)
            // why: gzip and a byte cap wrap the backup JSON as Okio sinks and sources, with no java.io stream in commonMain
            implementation(libs.serialization.json.okio)
            implementation(libs.serialization.protobuf)
            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)
            api(libs.okio)
            // why: #725, the Koin modules of this library are its public API, so the apps and sharedUI compile against koin-core
            api(project.dependencies.platform(libs.koin.bom))
            api(libs.koin.core)
        }
        // why: #714, the JVM-only network, TLS and discovery libraries serve the platform code only; commonMain reaches them through expect/actual
        getByName("jvmSharedMain").dependencies {
            implementation(libs.bouncycastle)
            implementation(libs.bouncycastle.pkix)
            implementation(libs.jmdns)
            implementation(libs.okhttp)
            implementation(libs.okhttp.doh)
            implementation(libs.ktor.client.okhttp)
        }
        commonTest.dependencies {
            implementation(projects.testing)
            implementation(libs.kotlin.test)
            implementation(libs.coroutines.test)
            implementation(libs.turbine)
            implementation(libs.kotest.property)
            implementation(libs.ktor.client.mock)
            // why: the extension fixtures sign with Ed25519 the way the repo tooling does
            implementation(libs.bouncycastle)
        }
        jvmTest.dependencies {
            implementation(libs.jazzer.junit)
            implementation(libs.junit.jupiter)
            runtimeOnly(libs.junit.platform.launcher)
        }
        matching { it.name == "androidHostTest" }.configureEach {
            dependencies {
                implementation(libs.kotlin.test.junit5)
                implementation(libs.junit.jupiter)
                runtimeOnly(libs.junit.platform.launcher)
            }
        }
    }
}

extensions.configure<KotlinMultiplatformAndroidComponentsExtension> {
    val hostJvm = objects.named<TargetJvmEnvironment>(TargetJvmEnvironment.STANDARD_JVM)
    val hostLibraries = setOf(
        libs.room.runtime.get().module.toString(),
        "androidx.sqlite:sqlite",
        "io.kotest:kotest-framework-engine",
        libs.sqlite.bundled.get().module.toString(),
        libs.quickjs.get().module.toString(),
        libs.okhttp.asProvider().get().module.toString(),
    )
    onVariants { variant ->
        variant.hostTests.values.forEach { hostTest ->
            listOf(hostTest.compileConfiguration, hostTest.runtimeConfiguration).forEach { configuration ->
                configuration.resolutionStrategy.dependencySubstitution {
                    all {
                        val dependency = requested as? ModuleComponentSelector
                        if (dependency != null && dependency.moduleIdentifier.toString() in hostLibraries) {
                            // why: use host fixture and JNI libraries, the JVM HTTP client and the engine matching kotest-property-jvm
                            useTarget(
                                variant(dependency) {
                                    attributes {
                                        attribute(TargetJvmEnvironment.TARGET_JVM_ENVIRONMENT_ATTRIBUTE, hostJvm)
                                        attribute(KotlinPlatformType.attribute, KotlinPlatformType.jvm)
                                    }
                                },
                            )
                        }
                    }
                }
            }
            hostTest.configureTestTask { testTask -> testTask.useJUnitPlatform() }
        }
    }
}

extensions.configure<KoverProjectExtension> {
    // why: the coverage floor uses the JVM run of commonTest; the Android compilation runs the same suite as a separate verification
    currentProject { instrumentation { disabledForTestTasks.add("testAndroidHostTest") } }
}

val localProperties = providers.fileContents(layout.settingsDirectory.file("local.properties")).asText.orElse("")

val generateTrackerClientIds = tasks.register<GenerateTrackerClientIds>("generateTrackerClientIds") {
    outputDir.set(layout.buildDirectory.dir("generated/trackerClientIds/kotlin"))
    for (key in listOf("anilist.clientId.desktop", "anilist.clientId.android", "mal.clientId.desktop", "mal.clientId.android")) {
        ids.put(
            key,
            providers.gradleProperty(key)
                .orElse(providers.environmentVariable(key.replace(".clientId.", "_client_id_").uppercase()))
                .orElse(localProperties.map { text -> Properties().apply { load(text.reader()) }.getProperty(key, "") })
                .orElse(""),
        )
    }
}

kotlin.sourceSets.named("commonMain") { kotlin.srcDir(generateTrackerClientIds) }

// why: both test tasks use the JUnit Platform, so kotlin.test must bind to JUnit 5 here; :testing still pins the JUnit 4 variant for the other modules
configurations.configureEach {
    resolutionStrategy.capabilitiesResolution.withCapability("org.jetbrains.kotlin:kotlin-test-framework-impl") {
        select(candidates.first { "junit5" in (it.variantName ?: "") || "junit5" in it.id.displayName })
    }
}

tasks.named<Test>("jvmTest") {
    useJUnitPlatform()
    // why: without -Pfuzz Jazzer only replays the committed seeds (seconds); with it each @FuzzTest mutates inputs for its time budget
    if (providers.gradleProperty("fuzz").isPresent) {
        environment("JAZZER_FUZZ", "1")
        // why: Jazzer runs one fuzz test per JVM and skips the rest, so each class gets its own
        forkEvery = 1
        // why: with forkEvery a --tests filter still forks a JVM for every other test class, about 6 minutes of empty forks a night
        include("**/sharedlogic/fuzz/**")
        outputs.upToDateWhen { false }
    }
}

room { schemaDirectory("$projectDir/schemas") }

dependencies {
    add("kspJvm", libs.room.compiler)
    add("kspAndroid", libs.room.compiler)
}
