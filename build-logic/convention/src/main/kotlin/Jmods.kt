import org.gradle.api.DefaultTask
import org.gradle.api.file.ArchiveOperations
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.RelativePath
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject

/** Downloads a Temurin jmods archive from [url], checks it against the release's `.sha256.txt` and extracts its `*.jmod` files flat into [into]. */
// why: cacheable, so a new worktree takes the extracted jmods from the build cache instead of downloading them again
@CacheableTask
abstract class Jmods : DefaultTask() {
    @get:Input abstract val url: Property<String>

    @get:OutputDirectory abstract val into: DirectoryProperty

    @get:Inject abstract val fs: FileSystemOperations

    @get:Inject abstract val archives: ArchiveOperations

    @TaskAction
    fun fetch() {
        val archive = temporaryDir.resolve(url.get().substringAfterLast('/'))
        if (!archive.exists()) {
            val part = File(archive.path + ".part")
            URI(url.get()).toURL().openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            val want = URI(url.get() + ".sha256.txt").toURL().readText().trim().substringBefore(' ')
            val got = MessageDigest.getInstance("SHA-256").digest(part.readBytes()).joinToString("") { "%02x".format(Locale.ROOT, it) }
            check(want == got) { "jmods checksum mismatch for ${url.get()}: $got, want $want" }
            part.renameTo(archive)
        }
        fs.sync {
            from(if (archive.name.endsWith(".zip")) archives.zipTree(archive) else archives.tarTree(archive))
            include("**/*.jmod")
            eachFile { relativePath = RelativePath(true, name) }
            includeEmptyDirs = false
            into(this@Jmods.into)
        }
    }
}
