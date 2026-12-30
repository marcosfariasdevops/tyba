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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.ktor.http.Url
import kotlinx.serialization.Serializable

/**
 * Every Extension trust rule of ADR 0004 (repo key pinning), 0005 (user-granted domains) and 0009 (manual install):
 * who owns an id, downgrades, the approval of new domains and of the hidden browser, grants, host matching and restore.
 * Every write to repos, extensions and grants goes through this file and `ExtensionRepository`.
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

/** The Ed25519 public key (base64) of [OFFICIAL_REPO_URL]; see ADR 0004. */
public const val OFFICIAL_REPO_KEY: String = "YWMBT5N16kYiNiggoVWeCOisk4KEmsg5DGfS5k+fG6E="

// why: a removal is the user's choice on this device and must survive upgrades; device-scoped, so neither synced nor backed up
internal val OfficialRepoRemovedPref: Pref<Boolean> = boolPref("${DEVICE_PREFIX}repos.officialRemoved", PrefScope.DEVICE, false)

public val Repo.isLocal: Boolean get() = url == LOCAL_REPO
public val InstalledExtension.isLocal: Boolean get() = repoUrl == LOCAL_REPO

/** Whether this is the official repo under the key the app ships with; its address alone proves nothing. */
public val Repo.isOfficial: Boolean get() = url == OFFICIAL_REPO_URL && runCatching { decodeKey(publicKey).contentEquals(decodeKey(OFFICIAL_REPO_KEY)) }.getOrDefault(false)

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

/** Whether the extension may open pages in the hidden browser (`webview`). */
public val Manifest.usesHiddenBrowser: Boolean get() = Capability.WEBVIEW in capabilities

/** An address an extension may reach, with its subdomains unless it is a host of the local network. [addedByUser]: the user added it, also when the manifest signs it too; [granted]: added as a grant, which can be removed. */
public data class ReachableAddress(val host: String, val addedByUser: Boolean, val granted: Boolean)

/** The addresses [m] may reach, each once: its own, then the usable ones of [grants], then the hosts of the `server` values in [settings]. One of its own that is also a grant is the user's, so the grant can be removed. */
public fun reachableAddresses(m: Manifest, grants: List<String>, settings: Map<String, String?>): List<ReachableAddress> {
    val set = settings.mapNotNull { (key, value) -> value?.let { key to it } }.toMap()
    val servers = serverGrants(m, normalizedSettings(m, set))
    val usable = usableGrants(m, grants)
    // why: a stored grant outlives the manifest that signs the same host, so it must stay in sight and removable
    val own = m.domains.map { ReachableAddress(it, addedByUser = it in usable, granted = it in usable) }
    val granted = usable.map { ReachableAddress(it, addedByUser = true, granted = true) }
    val server = (servers.domains + servers.exact).map { ReachableAddress(it, addedByUser = true, granted = false) }
    return (own + granted + server).distinctBy { it.host }
}

internal suspend fun dropExtension(dao: ExtensionDao, id: String) {
    dao.deleteGrantsOf(id)
    dao.deleteInstalled(id)
}

// the FK cascades the repo's extensions and their store
internal suspend fun dropRepo(dao: ExtensionDao, url: String) {
    dao.installedFrom(url).forEach { dao.deleteGrantsOf(it.id) }
    dao.deleteRepo(url)
}

public fun normalizeDomain(input: String): String = input.trim().lowercase().substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
    .substringBefore(':').trimEnd('.')

/** [input] normalised ([normalizeDomain]) and checked for [m] ([requireGrantable]); throws [ExtensionRejected]. */
internal fun acceptGrant(m: Manifest, input: String): String = normalizeDomain(input).also { requireGrantable(m, it) }

/** The stored grants [m] may use: the grantable ones, in order; the rest are ignored (a manifest update can drop userDomains). */
public fun usableGrants(m: Manifest, grants: List<String>): List<String> = grants.filter { runCatching { requireGrantable(m, it) }.isSuccess }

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
