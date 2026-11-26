plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

kotlin {
    // why: :sharedLogic is the shared library every module compiles against, so public is a rule and not a convention
    explicitApi()
    jvmToolchain(libs.versions.jdk.get().toInt())
    jvm()
    android {
        namespace = "io.gitlab.marcosfariasdev.tyba.sharedlogic"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
    }
    sourceSets {
        commonMain.dependencies {
            api(projects.extensionApi)
            implementation(libs.quickjs)
            implementation(libs.ktor.client.core)
            implementation(libs.ksoup)
            implementation(libs.serialization.protobuf)
            implementation(libs.bouncycastle)
            implementation(libs.bouncycastle.pkix)
            implementation(libs.jmdns)
            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)
            api(libs.okhttp)
            implementation(libs.okhttp.doh)
            implementation(libs.ktor.client.okhttp)
        }
        commonTest.dependencies {
            implementation(projects.testing)
            implementation(libs.kotlin.test)
            implementation(libs.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
    }
}

room { schemaDirectory("$projectDir/schemas") }

dependencies {
    add("kspJvm", libs.room.compiler)
    add("kspAndroid", libs.room.compiler)
}
