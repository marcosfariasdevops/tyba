import org.gradle.api.Action
import org.gradle.api.Task
import org.gradle.api.file.Directory
import org.gradle.api.provider.Provider
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Puts the `java` command of the JDK in [javaHome] into the [runtime] jlink made, as an action after it.
 *
 * Compose has jlink strip every command, and the WebView helper process starts with `java` (#1624). Only this one goes back:
 * it is under 100 KB, its libraries are in the runtime already, and keytool and the others have no use in a package.
 */
class BundleJava(private val javaHome: Provider<String>, private val runtime: Provider<Directory>) : Action<Task> {
    override fun execute(task: Task) {
        val commands = File(javaHome.get(), "bin")
        val java = checkNotNull(listOf("java", "java.exe").map(commands::resolve).firstOrNull { it.isFile }) { "no java command in $commands" }
        val bin = runtime.get().asFile.resolve("bin")
        Files.createDirectories(bin.toPath())
        Files.copy(java.toPath(), bin.resolve(java.name).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES)
    }
}
