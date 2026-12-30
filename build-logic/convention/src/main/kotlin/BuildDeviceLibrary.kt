import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import javax.inject.Inject

/**
 * Builds [library], `translation` (ADR 0031) or `speech` (ADR 0032), from its [crate] for [target], `desktop` or `android`, into [into] with [script]. It needs
 * Rust, and Android's needs the NDK.
 */
@DisableCachingByDefault(because = "the machine's linker and C library are part of the result")
abstract class BuildDeviceLibrary : DefaultTask() {
    @get:Input abstract val library: Property<String>

    @get:Input abstract val target: Property<String>

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val crate: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val script: RegularFileProperty

    /** The Android SDK, whose newest NDK builds the library when ANDROID_NDK_HOME names none. */
    @get:Internal abstract val androidSdk: DirectoryProperty

    @get:OutputDirectory abstract val into: DirectoryProperty

    @get:Inject abstract val exec: ExecOperations

    @TaskAction
    fun build() {
        exec.exec {
            androidSdk.orNull?.let { environment("ANDROID_HOME", it.asFile.path) }
            // why: the sh of Git for Windows takes forward slashes
            commandLine("sh", script.get().asFile.invariantSeparatorsPath, library.get(), target.get(), into.get().asFile.invariantSeparatorsPath)
        }
    }
}
