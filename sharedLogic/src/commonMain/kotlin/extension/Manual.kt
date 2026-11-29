package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

internal const val MAX_BYTES = 16 * 1024 * 1024

public class UnsignedExtension(public val manifest: Manifest, public val manifestBytes: ByteArray, public val bundleBytes: ByteArray)

public fun parseUnsignedExtension(manifest: ByteArray, bundle: ByteArray): UnsignedExtension {
    if (bundle.isEmpty()) throw ExtensionRejected("empty bundle")
    val text = strictUtf8(manifest)
    requireApiOf(text)
    val m = runCatching { lenientJson.decodeFromString<Manifest>(text) }
        .getOrElse { throw ExtensionRejected("bad manifest: ${it.message}") }
    requireLoadable(m)
    strictUtf8(bundle)
    return UnsignedExtension(m, manifest, bundle)
}

public fun readExtensionArchive(bytes: ByteArray): UnsignedExtension = try {
    readArchive(bytes)
} catch (e: java.io.IOException) {
    // why: a truncated or corrupt archive (bad CRC, short stream) is untrusted input and reads as a refused extension
    throw ExtensionRejected("corrupt archive: ${e.message}", e)
}

private fun readArchive(bytes: ByteArray): UnsignedExtension {
    val files = when {
        bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() -> unzip(bytes)
        bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte() -> untar(GZIPInputStream(ByteArrayInputStream(bytes)).readLimited())
        bytes.size >= 262 && bytes.copyOfRange(257, 262).decodeToString() == "ustar" -> untar(bytes)
        else -> throw ExtensionRejected("not a .zip, .jar, .tar or .tar.gz")
    }.filterKeys { "__MACOSX" !in it && !it.substringAfterLast('/').startsWith("._") }
    fun depth(path: String) = path.count { it == '/' }
    val manifests = files.keys.filter { it.substringAfterLast('/') == "manifest.json" }
    val shallowest = manifests.minOfOrNull(::depth) ?: throw ExtensionRejected("no manifest.json in the archive")
    val manifest = manifests.filter { depth(it) == shallowest }.singleOrNull() ?: throw ExtensionRejected("several manifest.json in the archive")
    // why: the bundle must come from the manifest's own folder, or two extensions in one archive could pair up wrongly
    val folder = manifest.removeSuffix("manifest.json")
    val scripts = files.keys.filter { it.startsWith(folder) && it.endsWith(".js") }
    // why: a tyba-extensions folder ships dist/index.js beside its sources, so prefer the built bundle
    val bundle = scripts.singleOrNull()
        ?: scripts.filter { it.substringAfterLast('/') == "index.js" }.minByOrNull { (if ("dist/" in it) 0 else 100) + depth(it) }
        ?: throw ExtensionRejected(if (scripts.isEmpty()) "no .js bundle in the archive" else "several .js files and no index.js")
    return parseUnsignedExtension(files.getValue(manifest), files.getValue(bundle))
}

private fun InputStream.readLimited(): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (true) {
        val n = read(buf)
        if (n < 0) return out.toByteArray()
        out.write(buf, 0, n)
        if (out.size() > MAX_BYTES) throw ExtensionRejected("archive is larger than 16 MB")
    }
}

private fun unzip(bytes: ByteArray): Map<String, ByteArray> = buildMap {
    var total = 0
    ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
        while (true) {
            val e = zip.nextEntry ?: break
            if (e.isDirectory) continue
            val data = zip.readLimited()
            total += data.size
            if (total > MAX_BYTES) throw ExtensionRejected("archive is larger than 16 MB")
            put(e.name, data)
        }
    }
}

private fun untar(bytes: ByteArray): Map<String, ByteArray> = buildMap {
    var at = 0
    while (at + 512 <= bytes.size) {
        val header = bytes.copyOfRange(at, at + 512)
        if (header.all { it == 0.toByte() }) break
        fun field(from: Int, len: Int) = header.copyOfRange(from, from + len).decodeToString().trimEnd('\u0000', ' ')
        val prefix = field(345, 155)
        val name = field(0, 100).let { if (prefix.isEmpty()) it else "$prefix/$it" }
        val size = field(124, 12).trim().ifEmpty { "0" }.toLongOrNull(8)?.takeIf { it >= 0 } ?: throw ExtensionRejected("bad tar header")
        val type = header[156].toInt().toChar()
        at += 512
        if (size > MAX_BYTES || at + size > bytes.size) throw ExtensionRejected("bad tar entry: $name")
        if (type == '0' || type == '\u0000') put(name.removePrefix("./"), bytes.copyOfRange(at, at + size.toInt()))
        at += ((size + 511) / 512 * 512).toInt()
    }
}
