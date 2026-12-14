import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.TaskProvider

/**
 * Registers `releaseApks`: copies the signed release APKs from [apks] to build/apk under their release names, the universal APK with the
 * plain [apkName] and each ABI's own APK with its ABI appended.
 */
fun Project.registerReleaseApks(apks: Provider<Directory>, apkName: String): TaskProvider<Sync> = tasks.register("releaseApks", Sync::class.java) {
    description = "Copies the signed release APKs to build/apk under their release names."
    from(apks) { include("*.apk") }
    into(layout.buildDirectory.dir("apk"))
    rename("""androidApp-universal-release\.apk""", "$apkName.apk")
    rename("""androidApp-(.+)-release\.apk""", "$apkName-$1.apk")
}
