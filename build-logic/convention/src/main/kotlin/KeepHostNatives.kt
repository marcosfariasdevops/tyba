import org.gradle.api.Action
import org.gradle.api.Task
import org.gradle.api.file.Directory
import org.gradle.api.provider.Provider

private val TARGET = Regex("(linux|macos|windows)/(arm64|x64)/.+")

/**
 * Removes the native libraries of every other system from the jars in [dir] whose name starts with [library], as an action after ProGuard.
 * [host] is the folder of the ones that stay, such as `linux/x64`.
 */
class KeepHostNatives(private val dir: Provider<Directory>, private val library: String, private val host: String) : Action<Task> {
    override fun execute(task: Task) {
        val jars = dir.get().asFile.listFiles { f -> f.name.startsWith(library) && f.name.endsWith(".jar") }!!
        // why: a renamed library would keep all six systems without a word
        check(jars.isNotEmpty()) { "No $library jar in ${dir.get().asFile}" }
        jars.forEach { jar -> dropEntries(jar) { TARGET.matches(it) && !it.startsWith("$host/") } }
    }
}
