package io.gitlab.marcosfariasdev.tyba.core.extension

import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Repo
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

// why: extensions.repoUrl is a foreign key to repos, so manual installs hang off a keyless row that is never fetched (ADR 0009)
public const val LOCAL_REPO: String = "local:"

public val Repo.isLocal: Boolean get() = url == LOCAL_REPO
public val InstalledExtension.isLocal: Boolean get() = repoUrl == LOCAL_REPO

private const val MAX_BYTES = 16 * 1024 * 1024

public class UnsignedExtension(public val manifest: Manifest, public val manifestBytes: ByteArray, public val bundleBytes: ByteArray)

public fun parseUnsignedExtension(manifest: ByteArray, bundle: ByteArray): UnsignedExtension {
    if (bundle.isEmpty()) throw ExtensionRejected("empty bundle")
    val m = runCatching { lenientJson.decodeFromString<Manifest>(manifest.decodeToString()) }
        .getOrElse { throw ExtensionRejected("bad manifest: ${it.message}") }
    requireLoadable(m)
    return UnsignedExtension(m, manifest, bundle)
}

public fun readExtensionArchive(bytes: ByteArray): UnsignedExtension {
    val files = when {
        bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() -> unzip(bytes)
        bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte() -> untar(GZIPInputStream(ByteArrayInputStream(bytes)).readLimited())
        bytes.size >= 262 && bytes.copyOfRange(257, 262).decodeToString() == "ustar" -> untar(bytes)
        else -> throw ExtensionRejected("not a .zip, .jar, .tar or .tar.gz")
    }.filterKeys { "__MACOSX" !in it }
    fun depth(path: String) = path.count { it == '/' }
    val manifest = files.keys.filter { it.substringAfterLast('/') == "manifest.json" }.minByOrNull(::depth)
        ?: throw ExtensionRejected("no manifest.json in the archive")
    val scripts = files.keys.filter { it.endsWith(".js") }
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
        val size = field(124, 12).trim().ifEmpty { "0" }.toLongOrNull(8) ?: throw ExtensionRejected("bad tar header")
        val type = header[156].toInt().toChar()
        at += 512
        if (size > MAX_BYTES || at + size > bytes.size) throw ExtensionRejected("bad tar entry: $name")
        if (type == '0' || type == '\u0000') put(name.removePrefix("./"), bytes.copyOfRange(at, at + size.toInt()))
        at += ((size + 511) / 512 * 512).toInt()
    }
}

// why: no repo vouches for the code, so even a first install asks to approve every domain; updates are a reinstall
public suspend fun Library.installUnsigned(ext: UnsignedExtension, approved: Boolean = false): InstallResult {
    val dao = db.extensions()
    val m = ext.manifest
    val existing = dao.installed(m.id)
    if (existing != null && !existing.isLocal) throw ExtensionRejected("${m.id} is installed from a repo; uninstall it first")
    val newDomains = domainsNeedingApproval(existing?.parsedManifest(), m)
    if (newDomains.isNotEmpty() && !approved) return InstallResult.NeedsApproval(newDomains)
    if (existing == null) dao.deleteGrantsOf(m.id)
    dao.insertRepos(listOf(Repo(LOCAL_REPO, "", clock())))
    dao.upsertInstalled(InstalledExtension(m.id, LOCAL_REPO, m.name, m.version, ext.manifestBytes.decodeToString(), ext.bundleBytes.decodeToString(), "", clock()))
    return InstallResult.Installed
}
