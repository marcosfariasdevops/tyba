plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

kotlin {
    jvmToolchain(21)
    jvm()
    android {
        namespace = "io.gitlab.marcosfariasdev.tyba.core"
        compileSdk = 37
        minSdk = 26
    }
    sourceSets {
        commonMain.dependencies {
            api(project(":extension-api"))
            implementation(libs.quickjs)
            implementation(libs.ktor.client.core)
            implementation(libs.ksoup)
            implementation(libs.bouncycastle)
            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)
        }
        jvmMain.dependencies { implementation(libs.ktor.client.okhttp) }
        androidMain.dependencies { implementation(libs.ktor.client.okhttp) }
        commonTest.dependencies {
            implementation(project(":testing"))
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
