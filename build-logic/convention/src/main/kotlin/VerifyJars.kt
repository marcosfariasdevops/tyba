import org.gradle.api.Action
import org.gradle.api.Task
import org.gradle.api.file.Directory
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import java.io.File

// why: a JDK can hold a library the app brings too (the JetBrains Runtime has jogl), whose classes would mix with the jar's; jdk.compiler runs the program
private const val MODULES = "java.se,jdk.compiler,jdk.httpserver,jdk.jfr,jdk.management,jdk.security.auth,jdk.unsupported"

/**
 * Fails the task when the JVM's verifier refuses a class of the jars in [dir], which otherwise shows only when a user reaches it (#1620).
 * A class under [prefix], the app's own, may not name an absent one either.
 * [program] (scripts/package/VerifyJars.java) loads them, in a JVM of its own: the Gradle daemon would keep the memory of 35000 classes.
 */
class VerifyJars(private val dir: Provider<Directory>, private val program: Provider<RegularFile>, private val prefix: String) : Action<Task> {
    override fun execute(task: Task) {
        val java = File(System.getProperty("java.home"), "bin/java").path
        val process = ProcessBuilder(java, "--limit-modules", MODULES, program.get().asFile.path, dir.get().asFile.path, prefix).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText().trim()
        check(process.waitFor() == 0) { "classes that do not verify:\n$output" }
        task.logger.info(output)
    }
}
