package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Stable
import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkClaim
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkResolution
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkResolver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem

/**
 * What a tappable link in text does (ADR 0003, docs/ui.md), handed down from its destination's ViewModel: [resolve] a link or [resolveHandle] an
 * `@handle` to what an extension claims, load a claimed [item] or [playlist], and ask [isTrusted] or [trust] whether a link's domain opens
 * without the confirmation.
 */
@Stable
internal class LinkEvents(
    val resolve: suspend (url: String, context: LinkContext) -> LinkResolution,
    val resolveHandle: suspend (handle: String, context: LinkContext) -> LinkResolution,
    val item: suspend (LinkClaim) -> PlayItem,
    val playlist: suspend (claim: LinkClaim, url: String) -> PlaylistRef?,
    val isTrusted: suspend (url: String) -> Boolean,
    val trust: suspend (domain: String) -> Unit,
)

/** Links and their trust (ADR 0003): the claims of the installed extensions, cached for the session, and the domains the user trusts. */
internal class LinkTrustUseCase(private val resolver: LinkResolver, private val gatekeeper: ContentGatekeeper) {
    /** Whether [url]'s domain is one the user trusts, so it opens without the confirmation. */
    suspend fun isTrusted(url: String): Boolean = gatekeeper.isTrustedLink(url)

    /** Opens links to [domain] without the confirmation from now on. */
    suspend fun trust(domain: String) = gatekeeper.setLinkDomainTrusted(domain, trusted = true)

    /** What a destination hands its linked texts. */
    fun events(): LinkEvents = LinkEvents(resolver::resolve, resolver::resolveHandle, resolver::item, resolver::playlist, ::isTrusted, ::trust)
}
