package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteTree
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BGrant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BRepo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExtensionDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.takeFrom
import kotlinx.serialization.Serializable

/**
 * Every Extension trust rule of ADR 0004 (repo key pinning), 0005 (user-granted domains) and 0009 (manual install):
 * who owns an id, downgrades, the new-domain approval, grants, host matching and restore.
 * Every write to repos, extensions and grants goes through this file.
 */

// why: a single label such as "com" would match every host under it, and ADR 0004 forbids wildcards; localhost stays for dev servers, as repos allow it
private val DOMAIN = Regex("localhost|([a-z0-9-]+\\.)+[a-z0-9-]+")

// why: extensions.repoUrl is a foreign key to repos, so manual installs hang off a keyless row that is never fetched (ADR 0004)
public const val LOCAL_REPO: String = "local:"

/**
 * The official extension repo (ADR 0004): pre-added with this pinned key, so it never asks for trust on first use.
 * The key is release-critical: rotating it means an app release.
 */
public const val OFFICIAL_REPO_URL: String = "https://marcosfariasdevops.github.io/tyba-official-extensions/index.json"

// why: the repo's first home (GitLab Pages) now only redirects; installs made before the move still store it
private const val OLD_OFFICIAL_REPO_URL = "https://marcosfariasdev.gitlab.io/tyba-official-extensions/index.json"

/** The Ed25519 public key (base64) of [OFFICIAL_REPO_URL]; see ADR 0004. */
public const val OFFICIAL_REPO_KEY: String = "YWMBT5N16kYiNiggoVWeCOisk4KEmsg5DGfS5k+fG6E="

// why: a removal is the user's choice on this device and must survive upgrades; device-scoped, so neither synced nor backed up
internal val OfficialRepoRemovedPref: Pref<Boolean> = boolPref("${DEVICE_PREFIX}repos.officialRemoved", PrefScope.DEVICE, false)

/**
 * Adds the official repo unless the user removed it; an existing row is kept.
 * A row stored under the old GitLab Pages URL moves to [OFFICIAL_REPO_URL] first, with its installed extensions (same key).
 */
public suspend fun Library.seedOfficialRepo() {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val dao = db.extensions()
            val old = dao.repo(OLD_OFFICIAL_REPO_URL) ?: return@immediateTransaction
            dao.insertRepos(listOf(Repo(OFFICIAL_REPO_URL, OFFICIAL_REPO_KEY, old.addedAtMillis)))
            dao.moveInstalled(OLD_OFFICIAL_REPO_URL, OFFICIAL_REPO_URL)
            dao.deleteRepo(OLD_OFFICIAL_REPO_URL)
        }
    }
    if (prefValue(OfficialRepoRemovedPref)) return
    db.extensions().insertRepos(listOf(Repo(OFFICIAL_REPO_URL, OFFICIAL_REPO_KEY, clock())))
}

/** Re-adds the official repo after the user removed it. */
public suspend fun Library.addOfficialRepo() {
    set(OfficialRepoRemovedPref, false)
    seedOfficialRepo()
}

public val Repo.isLocal: Boolean get() = url == LOCAL_REPO
public val InstalledExtension.isLocal: Boolean get() = repoUrl == LOCAL_REPO

// why: no repo vouches for the code, so even a first install asks to approve every domain; updates are a reinstall
public suspend fun Library.installUnsigned(ext: UnsignedExtension, approved: Set<String> = emptySet()): InstallResult = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        val dao = db.extensions()
        val m = ext.manifest
        val existing = dao.installed(m.id)
        checkInstall(existing, m, LOCAL_REPO, approved)?.let { return@immediateTransaction it }
        if (existing == null) dao.deleteGrantsOf(m.id)
        dao.insertRepos(listOf(Repo(LOCAL_REPO, "", clock())))
        dao.upsertInstalled(InstalledExtension(m.id, LOCAL_REPO, m.name, m.version, ext.manifestBytes.decodeToString(), ext.bundleBytes.decodeToString(), "", clock()))
        InstallResult.Installed
    }
}

public suspend fun Library.trustRepo(preview: RepoPreview) {
    when (preview.key) {
        KeyCheck.Mismatch -> throw ExtensionRejected("repo key changed; remove and re-add the repo")
        is KeyCheck.FirstUse -> db.extensions().insertRepos(listOf(Repo(preview.url, preview.index.publicKey, clock())))
        KeyCheck.Trusted -> if (preview.url == OFFICIAL_REPO_URL && db.extensions().repo(preview.url) == null) addOfficialRepo()
    }
}

/** [approved] is the set of new domains the user agreed to; a manifest that needs any other domain asks again. */
public suspend fun Library.install(repoUrl: String, entry: IndexEntry, approved: Set<String> = emptySet()): InstallResult {
    val dao = db.extensions()
    val repo = dao.repo(repoUrl) ?: throw ExtensionRejected("repo not trusted")
    fun resolve(rel: String) = URLBuilder(repoUrl).takeFrom(rel).buildString()
    // why: the signature covers the downloaded bytes, so keep them raw
    val manifestBytes = http.getLimited(resolve(entry.manifest), MAX_BYTES)
    val bundleBytes = http.getLimited(resolve(entry.bundle), MAX_BYTES)
    val verified = verifyExtension(decodeKey(repo.publicKey), manifestBytes, bundleBytes, entry.signature)
    val m = verified.manifest
    return db.useWriterConnection { tx ->
        tx.immediateTransaction {
            checkInstall(dao.installed(m.id), m, repoUrl, approved)?.let { return@immediateTransaction it }
            dao.upsertInstalled(
                InstalledExtension(m.id, repoUrl, m.name, m.version, manifestBytes.decodeToString(), verified.code, entry.signature, clock()),
            )
            // a grant restored before this extension was installed applies only if this manifest accepts it
            dao.grantsOf(m.id).forEach { g ->
                val kept = runCatching { acceptGrant(m, g) }.getOrNull()
                if (kept != g) dao.removeGrant(m.id, g)
                if (kept != null && kept != g) dao.addGrants(listOf(Grant(m.id, kept)))
            }
            InstallResult.Installed
        }
    }
}

/**
 * Whether [incoming] may be installed over [existing] from [repoUrl] ([LOCAL_REPO] for a manual install).
 * Throws [ExtensionRejected] when the id belongs to another repo (or to a repo, for a manual install) or when a repo install
 * is older than the installed version; returns the domains that still need approval, or null to go ahead.
 */
internal fun checkInstall(existing: InstalledExtension?, incoming: Manifest, repoUrl: String, approved: Set<String>): InstallResult.NeedsApproval? {
    if (existing != null && existing.repoUrl != repoUrl) {
        throw ExtensionRejected(if (repoUrl == LOCAL_REPO) "${incoming.id} is installed from a repo; uninstall it first" else "${incoming.id} is installed from another repo")
    }
    // a manual install may go back a version: installing again replaces (ADR 0004)
    if (existing != null && repoUrl != LOCAL_REPO && semver(incoming.version) < semver(existing.version)) {
        throw ExtensionRejected("${incoming.id} ${incoming.version} is older than the installed ${existing.version}")
    }
    // why: a previous API major may no longer decode as a Manifest, but its approved domains still apply.
    val installedDomains = existing?.let { runCatching { lenientJson.decodeFromString<InstalledDomains>(it.manifest).domains }.getOrNull() }.orEmpty()
    val newDomains = domainsNeedingApproval(installedDomains, incoming)
    return if (!approved.containsAll(newDomains)) InstallResult.NeedsApproval(newDomains) else null
}

@Serializable
private data class InstalledDomains(val domains: List<String>)

// why: grants are keyed by id with no foreign key, so a later unsigned install of the same id must not inherit them
public suspend fun Library.uninstall(id: String) {
    awaitStoreWrites()
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            dropExtension(db.extensions(), id)
            db.settings().delete(webViewCookiesPref(id).key)
            db.settings().delete(webViewUserAgentPref(id).key)
        }
    }
    val dir = webViewStorageDir(id)
    webView?.clearStorage(id, dir)
    dir.deleteTree()
}

internal suspend fun dropExtension(dao: ExtensionDao, id: String) {
    dao.deleteGrantsOf(id)
    dao.deleteInstalled(id)
}

public suspend fun Library.removeRepo(url: String) {
    awaitStoreWrites()
    val removedIds = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val dao = db.extensions()
            val ids = dao.installedFrom(url).map { it.id }
            dropRepo(dao, url)
            for (id in ids) {
                db.settings().delete(webViewCookiesPref(id).key)
                db.settings().delete(webViewUserAgentPref(id).key)
            }
            ids
        }
    }
    if (url == OFFICIAL_REPO_URL) set(OfficialRepoRemovedPref, true)
    for (id in removedIds) {
        val dir = webViewStorageDir(id)
        webView?.clearStorage(id, dir)
        dir.deleteTree()
    }
}

// the FK cascades the repo's extensions and their store
internal suspend fun dropRepo(dao: ExtensionDao, url: String) {
    dao.installedFrom(url).forEach { dao.deleteGrantsOf(it.id) }
    dao.deleteRepo(url)
}

public fun normalizeDomain(input: String): String = input.trim().lowercase().substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
    .substringBefore(':').trimEnd('.')

public suspend fun Library.addGrant(extensionId: String, input: String) {
    val ext = db.extensions().installed(extensionId) ?: throw ExtensionRejected("$extensionId is not installed")
    db.extensions().addGrants(listOf(Grant(extensionId, acceptGrant(ext.parsedManifest(), input))))
}

/** [input] normalised ([normalizeDomain]) and checked for [m] ([requireGrantable]); throws [ExtensionRejected]. */
internal fun acceptGrant(m: Manifest, input: String): String = normalizeDomain(input).also { requireGrantable(m, it) }

/** The stored grants [m] may use: the grantable ones, in order; the rest are ignored (a manifest update can drop userDomains). */
public fun usableGrants(m: Manifest, grants: List<String>): List<String> = grants.filter { runCatching { requireGrantable(m, it) }.isSuccess }

public suspend fun Library.removeGrant(extensionId: String, domain: String): Unit = db.extensions().removeGrant(extensionId, normalizeDomain(domain))

public fun requireDomain(domain: String) {
    if (!DOMAIN.matches(domain)) throw ExtensionRejected("bad domain: $domain")
}

public fun requireGrantable(m: Manifest, domain: String) {
    if (!m.userDomains) throw ExtensionRejected("${m.id} does not take user-added domains")
    requireDomain(domain)
}

public fun domainsNeedingApproval(installed: Manifest?, update: Manifest): Set<String> = domainsNeedingApproval(installed?.domains.orEmpty(), update)

private fun domainsNeedingApproval(installed: List<String>, update: Manifest): Set<String> = update.domains.toSet() - installed.toSet()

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

public enum class RepoRestore { NEW, SAME_KEY, OTHER_KEY }

/** A repo in a backup, compared with the key pinned on this device. [trustedByDefault]: SAME_KEY only; a new repo needs the user's tick. */
public data class RestoreRepo(val url: String, val fingerprint: String, val status: RepoRestore) {
    val trustedByDefault: Boolean get() = status == RepoRestore.SAME_KEY
}

internal suspend fun Library.compareRepos(repos: List<BRepo>): List<RestoreRepo> = repos.mapNotNull { r ->
    if (r.url == LOCAL_REPO) return@mapNotNull null
    // why: a backup is untrusted input; an http or odd-shaped url must not be pinned by "trusted by default"
    if (runCatching { normalizeRepoUrl(r.url) }.getOrNull() != r.url) return@mapNotNull null
    val presented = runCatching { decodeKey(r.publicKey) }.getOrNull() ?: return@mapNotNull null
    // why: a backup is untrusted input and must not pin another key for the official URL
    if (r.url == OFFICIAL_REPO_URL && !presented.contentEquals(decodeKey(OFFICIAL_REPO_KEY))) return@mapNotNull null
    val pinned = db.extensions().repo(r.url)?.publicKey?.let(::decodeKey)
    val status = when (checkRepoKey(pinned, presented)) {
        is KeyCheck.FirstUse -> RepoRestore.NEW
        KeyCheck.Trusted -> RepoRestore.SAME_KEY
        KeyCheck.Mismatch -> RepoRestore.OTHER_KEY
    }
    RestoreRepo(r.url, fingerprint(presented), status)
}

/** Inside the restore transaction. Returns how many backup grants were dropped. [replace]: the local grants go first (ADR 0008). */
internal suspend fun Library.restoreTrust(dao: ExtensionDao, repos: List<BRepo>, grants: List<BGrant>, trusted: Set<String>, addedAtMillis: Long, replace: Boolean = true): Int {
    val offered = compareRepos(repos).associateBy { it.url }
    val keys = repos.associate { it.url to it.publicKey }
    for ((url, r) in offered) {
        if (url !in trusted) continue
        when (r.status) {
            RepoRestore.NEW -> {}
            RepoRestore.SAME_KEY -> continue
            RepoRestore.OTHER_KEY -> dropRepo(dao, url)
        }
        dao.insertRepos(listOf(Repo(url, keys.getValue(url), addedAtMillis)))
    }
    if (replace) dao.deleteAllGrants()
    var dropped = 0
    for (g in grants) {
        val domain = normalizeDomain(g.domain)
        if (runCatching { requireDomain(domain) }.isFailure) {
            dropped++
            continue
        }
        val ext = dao.installed(g.extensionId)
        if (ext != null) {
            val untrusted = ext.repoUrl in offered && ext.repoUrl !in trusted
            if (untrusted || runCatching { acceptGrant(ext.parsedManifest(), domain) }.isFailure) {
                dropped++
                continue
            }
        }
        dao.addGrants(listOf(Grant(g.extensionId, domain)))
    }
    return dropped
}
