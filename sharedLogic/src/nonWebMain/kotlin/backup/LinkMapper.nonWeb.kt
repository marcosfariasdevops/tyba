package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExtensionDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkClaim
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.hostAllowed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.linkDomain
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifestOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.servedDomains

/** What each link of an import turned out to be, and why the others are nothing here. */
internal class MappedLinks(private val claims: Map<String, LinkClaim>, private val reasons: Map<String, SkipReason>) {
    /** What [link] names when that is one of [wanted]. */
    fun claim(link: ForeignLink, wanted: Set<UrlKind>): LinkClaim? = (link.claim ?: claims[link.url])?.takeIf { it.target.kind in wanted }

    fun reason(link: ForeignLink): SkipReason = reasons[link.url] ?: SkipReason.NOT_RECOGNISED
}

/**
 * Finds what the links of a file are here: the installed extensions whose domains hold a link's host are asked in turn, the exact host first
 * and then in the order they were installed, until the `resolveUrl` of one claims it.
 */
internal class LinkMapper(private val extensions: ExtensionDao, private val sourceCalls: SourceCalls) {
    private class Candidate(val id: String, val domains: List<String>, val resolves: Boolean)

    private suspend fun installed(): List<Candidate> {
        val granted = extensions.listGrants().groupBy({ it.extensionId }, { it.domain })
        return extensions.list().sortedBy { it.installedAtMillis }.mapNotNull { e ->
            // why: a bundle that never names resolveUrl cannot implement it, so its runtime need not start
            e.manifestOrNull()?.let { m -> Candidate(e.id, m.servedDomains(granted[e.id].orEmpty()), resolves = "resolveUrl" in e.code) }
        }
    }

    // why: only these are asked, not every extension, since a list of links is what the user watched
    private fun List<Candidate>.serving(host: String): List<Candidate> = filter { hostAllowed(host, it.domains) }.sortedByDescending { host in it.domains }

    /** The hosts of [links] that no installed extension serves. Starts no extension. */
    suspend fun unservedHosts(links: Collection<ForeignLink>): Set<String> {
        val hosts = links.filter { it.claim == null }.mapNotNullTo(LinkedHashSet()) { linkDomain(it.url) }
        if (hosts.isEmpty()) return emptySet()
        val installed = installed()
        return hosts.filterTo(LinkedHashSet()) { installed.serving(it).isEmpty() }
    }

    /** Asks the extensions about [links]. Each is opened once a round for all of its links, and a link it fails on does not stop the rest. */
    suspend fun map(links: Collection<ForeignLink>): MappedLinks {
        val claims = HashMap<String, LinkClaim>()
        val reasons = HashMap<String, SkipReason>()
        val hosts = links.filter { it.claim == null }.associate { it.url to linkDomain(it.url) }
        if (hosts.isEmpty()) return MappedLinks(claims, reasons)
        val installed = installed()
        val serving = hosts.values.filterNotNull().distinct().associateWith { installed.serving(it) }
        for ((url, host) in hosts) if (host != null && serving.getValue(host).isEmpty()) reasons[url] = SkipReason.NO_SOURCE
        for (round in 0 until (serving.values.maxOfOrNull { it.size } ?: 0)) {
            val asked = hosts.entries.filter { it.key !in claims }.mapNotNull { (url, host) -> host?.let { serving[it] }?.getOrNull(round)?.let { it to url } }
            for ((extension, urls) in asked.groupBy({ it.first }, { it.second })) {
                if (extension.resolves) ask(extension.id, urls, claims, reasons)
            }
        }
        return MappedLinks(claims, reasons)
    }

    private suspend fun ask(extensionId: String, urls: List<String>, claims: MutableMap<String, LinkClaim>, reasons: MutableMap<String, SkipReason>) {
        sourceCalls.forEachOfSource(
            extensionId,
            urls,
            onOutcome = { url, outcome -> if (outcome != CallOutcome.Ok) reasons[url] = SkipReason.FAILED },
            each = { runtime, url ->
                // why: caught here and not as the item's outcome, which the error log keeps: a file can have thousands of links an extension throws on
                runCatchingExceptions { runtime.resolveUrl(url) }
                    .onSuccess { target -> if (target != null && target.kind != UrlKind.OTHER && target.id.isNotBlank()) claims[url] = LinkClaim(extensionId, runtime.sourceId, target) }
                    .onFailure { reasons[url] = SkipReason.FAILED }
            },
        )
    }
}
