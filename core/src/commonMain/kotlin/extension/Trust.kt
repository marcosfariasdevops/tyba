package io.gitlab.marcosfariasdev.tyba.core.extension

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.core.library.Grant
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Repo
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.takeFrom

/**
 * Every Extension trust rule of ADR 0003 (repo key pinning), 0005 (user-granted domains) and 0009 (manual install):
 * who owns an id, downgrades, the new-domain approval, grants, host matching and restore.
 * Every write to repos, extensions and grants goes through this file.
 */

private val DOMAIN = Regex("([a-z0-9-]+\\.)*[a-z0-9-]+")

// why: extensions.repoUrl is a foreign key to repos, so manual installs hang off a keyless row that is never fetched (ADR 0009)
public const val LOCAL_REPO: String = "local:"

public val Repo.isLocal: Boolean get() = url == LOCAL_REPO
public val InstalledExtension.isLocal: Boolean get() = repoUrl == LOCAL_REPO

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

public suspend fun Library.trustRepo(preview: RepoPreview) {
    when (preview.key) {
        KeyCheck.Mismatch -> throw ExtensionRejected("repo key changed; remove and re-add the repo")
        is KeyCheck.FirstUse -> db.extensions().insertRepos(listOf(Repo(preview.url, preview.index.publicKey, clock())))
        KeyCheck.Trusted -> {}
    }
}

public suspend fun Library.install(repoUrl: String, entry: IndexEntry, approved: Boolean = false): InstallResult {
    val dao = db.extensions()
    val repo = dao.repo(repoUrl) ?: throw ExtensionRejected("repo not trusted")
    fun resolve(rel: String) = URLBuilder(repoUrl).takeFrom(rel).buildString()
    // why: the signature covers the downloaded bytes, so keep them raw
    val manifestBytes = http.get(resolve(entry.manifest)).readRawBytes()
    val bundleBytes = http.get(resolve(entry.bundle)).readRawBytes()
    val verified = verifyExtension(decodeKey(repo.publicKey), manifestBytes, bundleBytes, entry.signature)
    val m = verified.manifest
    val existing = dao.installed(m.id)
    if (existing != null && existing.repoUrl != repoUrl) throw ExtensionRejected("${m.id} is installed from another repo")
    if (existing != null && semver(m.version) < semver(existing.version)) throw ExtensionRejected("${m.id} ${m.version} is older than the installed ${existing.version}")
    val newDomains = domainsNeedingApproval(existing?.parsedManifest(), m)
    if (newDomains.isNotEmpty() && !approved) return InstallResult.NeedsApproval(newDomains)
    dao.upsertInstalled(
        InstalledExtension(m.id, repoUrl, m.name, m.version, manifestBytes.decodeToString(), verified.code, entry.signature, clock()),
    )
    return InstallResult.Installed
}

// why: grants are keyed by id with no foreign key, so a later unsigned install of the same id must not inherit them
public suspend fun Library.uninstall(id: String): Unit = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        db.extensions().deleteGrantsOf(id)
        db.extensions().deleteInstalled(id)
    }
}

public suspend fun Library.removeRepo(url: String): Unit = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val dao = db.extensions()
        dao.installedFrom(url).forEach { dao.deleteGrantsOf(it.id) }
        dao.deleteRepo(url)
    }
}

public fun normalizeDomain(input: String): String =
    input.trim().lowercase().substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        .substringBefore(':').trimEnd('.')

public suspend fun Library.addGrant(extensionId: String, input: String) {
    val ext = db.extensions().installed(extensionId) ?: throw ExtensionRejected("$extensionId is not installed")
    val domain = normalizeDomain(input)
    requireGrantable(ext.parsedManifest(), domain)
    db.extensions().addGrants(listOf(Grant(extensionId, domain)))
}

public suspend fun Library.removeGrant(extensionId: String, domain: String): Unit =
    db.extensions().removeGrant(extensionId, normalizeDomain(domain))

public fun requireDomain(domain: String) {
    if (!DOMAIN.matches(domain)) throw ExtensionRejected("bad domain: $domain")
}

public fun requireGrantable(m: Manifest, domain: String) {
    if (!m.userDomains) throw ExtensionRejected("${m.id} does not take user-added domains")
    requireDomain(domain)
}

public fun domainsNeedingApproval(installed: Manifest?, update: Manifest): Set<String> =
    update.domains.toSet() - installed?.domains.orEmpty().toSet()

/** True when [host] is one of [domains] or a subdomain of one; case and a trailing dot are ignored. */
public fun hostAllowed(host: String, domains: List<String>): Boolean {
    val h = host.lowercase().trimEnd('.')
    return domains.any { h == it || h.endsWith(".$it") }
}

public fun isAllowed(url: Url, domains: List<String>): Boolean {
    if (url.protocol.name != "https" && url.protocol.name != "http") return false
    return hostAllowed(url.host, domains)
}

/** A chat socket URL is allowed when it is `wss` and its host is one of [domains] or a subdomain of one (same host rule as [isAllowed]). */
public fun isAllowedChatUrl(url: Url, domains: List<String>): Boolean {
    if (url.protocol.name != "wss") return false
    return hostAllowed(url.host, domains)
}

public sealed interface KeyCheck {
    public data object Trusted : KeyCheck
    public data class FirstUse(val fingerprint: String) : KeyCheck
    public data object Mismatch : KeyCheck
}

public fun checkRepoKey(pinned: ByteArray?, presented: ByteArray): KeyCheck = when {
    pinned == null -> KeyCheck.FirstUse(fingerprint(presented))
    pinned.contentEquals(presented) -> KeyCheck.Trusted
    else -> KeyCheck.Mismatch
}
