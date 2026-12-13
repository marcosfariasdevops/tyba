import org.gradle.api.DefaultTask
import org.gradle.api.file.ArchiveOperations
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.MapProperty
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

/**
 * Downloads the prebuilt wireproxy release [version] for each ABI in [abis] (ABI to release asset), checks it against [shas] (ABI to sha256)
 * and puts the binary as `<abi>/libwireproxy.so` in [jniLibs]; the archives stay in [cache].
 */
// why: cacheable, so a new worktree takes the binaries from the build cache instead of downloading them again
@CacheableTask
abstract class FetchWireproxy : DefaultTask() {
    @get:Input abstract val version: Property<String>

    @get:Input abstract val abis: MapProperty<String, String>

    @get:Input abstract val shas: MapProperty<String, String>

    @get:OutputDirectory abstract val cache: DirectoryProperty

    @get:OutputDirectory abstract val jniLibs: DirectoryProperty

    @get:Inject abstract val fs: FileSystemOperations

    @get:Inject abstract val archives: ArchiveOperations

    @TaskAction
    fun fetch() {
        for ((abi, asset) in abis.get()) {
            val archive = cache.get().asFile.resolve("wireproxy_${asset}_${version.get()}.tar.gz")
            if (!archive.exists()) {
                archive.parentFile.mkdirs()
                val url = "https://github.com/windtf/wireproxy/releases/download/${version.get()}/wireproxy_$asset.tar.gz"
                val part = File(archive.path + ".part")
                URI(url).toURL().openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
                val got = MessageDigest.getInstance("SHA-256").digest(part.readBytes()).joinToString("") { "%02x".format(Locale.ROOT, it) }
                check(got == shas.get().getValue(abi)) { "wireproxy checksum mismatch for $url: $got" }
                part.renameTo(archive)
            }
            val dir = jniLibs.get().asFile.resolve(abi)
            fs.copy {
                from(archives.tarTree(archives.gzip(archive))) { include("wireproxy") }
                into(dir)
                rename("wireproxy", "libwireproxy.so")
                filePermissions { unix("rwxr-xr-x") }
            }
        }
    }
}
