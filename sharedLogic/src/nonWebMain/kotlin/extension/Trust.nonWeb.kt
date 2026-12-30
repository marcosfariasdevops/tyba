package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BGrant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BRepo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExtensionDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import kotlinx.serialization.Serializable

/**
 * The domains that Install on a row naming the [shown] ones approves (ADR 0004): those, for a first install from the official repo ([isOfficial]);
 * none anywhere else or over an [existing] install, so [checkInstall] asks for them.
 */
internal fun approvedByTap(repo: Repo, existing: InstalledExtension?, shown: Set<String>): Set<String> = if (repo.isOfficial && existing == null) shown else emptySet()

/**
 * Whether [incoming] may be installed over [existing] from [repoUrl] ([LOCAL_REPO] for a manual install).
 * Throws [ExtensionRejected] when the id belongs to another repo (or to a repo, for a manual install) or when a repo install
 * is older than the installed version; returns what still needs approval, the domains and the hidden browser that the installed version
 * did not have, or null to go ahead.
 */
internal fun checkInstall(existing: InstalledExtension?, incoming: Manifest, repoUrl: String, approved: Set<String>, approvedHiddenBrowser: Boolean = false): InstallResult.NeedsApproval? {
    if (existing != null && existing.repoUrl != repoUrl) {
        throw ExtensionRejected(if (repoUrl == LOCAL_REPO) "${incoming.id} is installed from a repo; uninstall it first" else "${incoming.id} is installed from another repo")
    }
    // a manual install may go back a version: installing again replaces (ADR 0004)
    if (existing != null && repoUrl != LOCAL_REPO && semver(incoming.version) < semver(existing.version)) {
        throw ExtensionRejected("${incoming.id} ${incoming.version} is older than the installed ${existing.version}")
    }
    // why: a previous API major may no longer decode as a Manifest, but what was approved with it still applies.
    val installed = existing?.let { runCatching { lenientJson.decodeFromString<InstalledAccess>(it.manifest) }.getOrNull() }
    val newDomains = domainsNeedingApproval(installed?.domains.orEmpty(), incoming)
    val newHiddenBrowser = incoming.usesHiddenBrowser && WEBVIEW !in installed?.capabilities.orEmpty()
    if (approved.containsAll(newDomains) && (approvedHiddenBrowser || !newHiddenBrowser)) return null
    return InstallResult.NeedsApproval(incoming, newDomains, newHiddenBrowser, isUpdate = existing != null)
}

@Serializable
private data class InstalledAccess(val domains: List<String>, val capabilities: List<String> = emptyList())

/** [Capability.WEBVIEW] as a manifest writes it. */
private const val WEBVIEW = "webview"

internal suspend fun dropExtension(dao: ExtensionDao, id: String) {
    dao.deleteGrantsOf(id)
    dao.deleteInstalled(id)
}

// the FK cascades the repo's extensions and their store
internal suspend fun dropRepo(dao: ExtensionDao, url: String) {
    dao.installedFrom(url).forEach { dao.deleteGrantsOf(it.id) }
    dao.deleteRepo(url)
}

/** [input] normalised ([normalizeDomain]) and checked for [m] ([requireGrantable]); throws [ExtensionRejected]. */
internal fun acceptGrant(m: Manifest, input: String): String = normalizeDomain(input).also { requireGrantable(m, it) }

internal suspend fun compareRepos(db: TybaDatabase, repos: List<BRepo>): List<RestoreRepo> = repos.mapNotNull { r ->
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
internal suspend fun restoreTrust(db: TybaDatabase, repos: List<BRepo>, grants: List<BGrant>, trusted: Set<String>, addedAtMillis: Long, replace: Boolean = true): Int {
    val dao = db.extensions()
    val offered = compareRepos(db, repos).associateBy { it.url }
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
