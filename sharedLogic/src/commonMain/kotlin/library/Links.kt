package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.PlaylistRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.lruMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExtensionDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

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

/**
 * Finds the extension that claims a URL (ADR 0003), lazily and once per session per (url, context).
 * Order: extensions sharing the context source's idSpace (the source itself first), then the rest; installation order within each.
 */
private const val LINK_CACHE_ENTRIES = 256

public class LinkResolver(
    private val sourceCalls: SourceCalls,
    private val extensions: ExtensionDao,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val scope: CoroutineScope,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher]. */
    private val defaultDispatcher: CoroutineDispatcher,
    private val limitMillis: Long = LINK_RESOLVE_MILLIS,
) {
    private val cache = lruMap<Pair<String, LinkContext>, LinkResolution>(LINK_CACHE_ENTRIES)
    private val handleCache = lruMap<Pair<String, LinkContext>, LinkResolution>(LINK_CACHE_ENTRIES)
    private val lock = Mutex()

    public suspend fun resolve(url: String, context: LinkContext = LinkContext(null)): LinkResolution = resolveCached(url, context, cache) { lookup(url, context) }

    /** Resolves a `@handle` mention against [context]'s source (docs/library.md), lazily and cached per session. */
    public suspend fun resolveHandle(handle: String, context: LinkContext): LinkResolution = if (context.source == null) {
        LinkResolution.Unclaimed
    } else {
        resolveCached(handle, context, handleCache) { lookupHandle(handle, context) }
    }

    /** The item [claim] points at, from its source's detail; throws when the source call fails. */
    public suspend fun item(claim: LinkClaim): PlayItem = sourceCalls.callSource(claim.source, claim.sourceId) { it.detail(claim.target.id) }.item.toPlayItem(claim.source, claim.sourceId)

    /** The playlist [url] as [claim]'s source describes it; null when the source has none, fails, or names another playlist than [claim]'s. */
    public suspend fun playlist(claim: LinkClaim, url: String): PlaylistRef? = runCatching { sourceCalls.callSourceOrNull(claim.source, claim.sourceId) { it.resolvePlaylist(url) } }.getOrNull()?.takeIf { it.id == claim.target.id }

    // why: one timeout-and-cache path for URLs and @handles alike; a failure is a network blip, so only definite answers are cached
    private suspend fun resolveCached(key: String, context: LinkContext, cache: MutableMap<Pair<String, LinkContext>, LinkResolution>, lookup: suspend () -> LinkResolution): LinkResolution {
        val k = key to context
        lock.withLock { cache[k] }?.let { return it }
        val job = scope.async { lookup() }
        // why: the limit is wall-clock time, also under a test's virtual clock, and a stuck extension must not hold the tap
        val result = withContext(defaultDispatcher) { withTimeoutOrNull(limitMillis) { job.await() } }
        if (result == null) {
            job.cancel()
            return LinkResolution.Unclaimed
        }
        // why: a failure can be a network blip, so only definite answers are kept for the session
        if (result !is LinkResolution.Failed) lock.withLock { cache[k] = result }
        return result
    }

    private suspend fun lookupHandle(handle: String, context: LinkContext): LinkResolution {
        val source = context.source ?: return LinkResolution.Unclaimed
        val ext = extensions.observeInstalled().first().firstOrNull { it.id == source } ?: return LinkResolution.Unclaimed
        // why: a bundle that never names resolveHandle cannot implement it; skipping it saves starting its runtime on every tap
        if ("resolveHandle" !in ext.code) return LinkResolution.Unclaimed
        return try {
            sourceCalls.callSourceOrNull(ext.id, context.sourceId) { rt ->
                rt.resolveHandle(handle)?.takeIf { it.kind != UrlKind.OTHER && it.id.isNotBlank() }?.let { LinkResolution.Claimed(LinkClaim(ext.id, rt.sourceId, it)) }
            } ?: LinkResolution.Unclaimed
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
            LinkResolution.Failed(ext.id, e.errorText())
        }
    }

    private suspend fun lookup(url: String, context: LinkContext): LinkResolution {
        val installed = extensions.observeInstalled().first().sortedBy { it.installedAtMillis }
        val spaces = installed.associate { e -> e.id to (runCatching { e.parsedManifest().idSpace }.getOrNull() ?: e.id) }
        val preferred = context.source?.let { spaces[it] ?: it }
        val ordered = installed.sortedBy { e ->
            when {
                e.id == context.source -> 0
                preferred != null && spaces[e.id] == preferred -> 1
                else -> 2
            }
        }
        var failure: LinkResolution.Failed? = null
        for (ext in ordered) {
            // why: a bundle that never names resolveUrl cannot implement it; skipping it saves starting its runtime on every tap
            if ("resolveUrl" !in ext.code) continue
            try {
                val sourceId = context.sourceId.takeIf { ext.id == context.source }
                sourceCalls.callSourceOrNull(ext.id, sourceId) { rt ->
                    rt.resolveUrl(url)?.takeIf { it.kind != UrlKind.OTHER && it.id.isNotBlank() }?.let { return LinkResolution.Claimed(LinkClaim(ext.id, rt.sourceId, it)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: the failure is reported, never fatal here; CancellationException is rethrown above
                if (failure == null) failure = LinkResolution.Failed(ext.id, e.errorText())
            }
        }
        return failure ?: LinkResolution.Unclaimed
    }
}

/** The host a "don't ask again" choice is kept for: lower case, without a leading `www.`. Null when [url] has no host. */
public fun linkDomain(url: String): String? {
    val afterScheme = url.substringAfter("://", "").ifEmpty { return null }
    val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@').substringBefore(':').lowercase()
    return host.removePrefix("www.").takeIf { it.isNotEmpty() && '.' in it }
}

/** Domains whose links open without asking; synced and backed up. */
public val TrustedLinkDomains: Pref<Set<String>> =
    Pref("links.trustedDomains", PrefScope.SYNCED, emptySet(), { it.sorted().joinToString("\n") }) { v -> v.split('\n').filter { it.isNotBlank() }.toSet() }
