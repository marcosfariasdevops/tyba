package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope

/** ADR 0003: how long one tap waits for the extensions before treating the link as unclaimed. */
public const val LINK_RESOLVE_MILLIS: Long = 3_000

/** A link an installed extension claims: [source] is the extension id, [sourceId] the source of it that answered. */
public data class LinkClaim(val source: String, val sourceId: String?, val target: UrlTarget)

public sealed interface LinkResolution {
    public data class Claimed(val claim: LinkClaim) : LinkResolution

    /** [source] recognised the link but failed on it (private, deleted); [error] is its reason. */
    public data class Failed(val source: String, val error: String) : LinkResolution

    /** No extension claims it, or none answered in time. */
    public data object Unclaimed : LinkResolution
}

/** Where a link was tapped: the item or page's source, for the tie-break. Null: no context, installation order alone. */
public data class LinkContext(val source: String?, val sourceId: String? = null)

/** The host a "don't ask again" choice is kept for: lower case, without a leading `www.`. Null when [url] has no host. */
public fun linkDomain(url: String): String? {
    val afterScheme = url.substringAfter("://", "").ifEmpty { return null }
    val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@').substringBefore(':').lowercase()
    return host.removePrefix("www.").takeIf { it.isNotEmpty() && '.' in it }
}

/** Domains whose links open without asking; synced and backed up. */
public val TrustedLinkDomains: Pref<Set<String>> =
    Pref("links.trustedDomains", PrefScope.SYNCED, emptySet(), { it.sorted().joinToString("\n") }) { v -> v.split('\n').filter { it.isNotBlank() }.toSet() }

/** The domains of the links an extension serves: those of its manifest and those the user [granted] it. */
internal fun Manifest.servedDomains(granted: List<String>): List<String> = (domains + granted).map { it.lowercase().removePrefix("www.") }
