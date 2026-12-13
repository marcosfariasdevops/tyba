plugins { `kotlin-dsl` }

dependencies {
    // why: the root build puts these plugins on the classpath with their versions (apply false); here they are only compiled against
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.kotlin.compose.gradle.plugin)
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.detekt.gradle.plugin)
    compileOnly("com.diffplug.spotless:spotless-plugin-gradle:${libs.versions.spotless.get()}")
    compileOnly("org.jetbrains.kotlinx:kover-gradle-plugin:${libs.versions.kover.get()}")
}

gradlePlugin {
    plugins {
        register("detekt") { id = "tyba.detekt"; implementationClass = "DetektPlugin" }
        register("spotless") { id = "tyba.spotless"; implementationClass = "SpotlessPlugin" }
        register("kover") { id = "tyba.kover"; implementationClass = "KoverPlugin" }
        register("kmp") { id = "tyba.kmp"; implementationClass = "KmpPlugin" }
        register("kmpLibrary") { id = "tyba.kmp.library"; implementationClass = "KmpLibraryPlugin" }
        register("compose") { id = "tyba.compose"; implementationClass = "ComposePlugin" }
        register("jvm") { id = "tyba.jvm"; implementationClass = "JvmPlugin" }
        register("androidApplication") { id = "tyba.android.application"; implementationClass = "AndroidApplicationPlugin" }
        register("androidTest") { id = "tyba.android.test"; implementationClass = "AndroidTestPlugin" }
    }
}
