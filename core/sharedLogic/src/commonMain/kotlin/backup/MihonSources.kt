package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/**
 * A Mihon source an import mapped to an [extension], kept so that an export can name it: Mihon makes its source ids from what only its own
 * extensions know. [works]: how many works that import had of it. How Mihon writes its addresses: whole when [base] is null, else without
 * [base], with a leading slash or not ([slash]). [before] and [after] are what stands around a work's id there, null when its addresses do not have it.
 */
@Serializable
public data class MihonSourceLink(
    val id: Long,
    val name: String,
    val extension: String,
    val works: Int,
    val base: String?,
    val slash: Boolean = true,
    val before: String? = null,
    val after: String = "",
) {
    /** Mihon's address of the work [seriesId], whose page is [url]; null when neither tells it. */
    internal fun linkOf(seriesId: String, url: String): String? = before?.let { it + seriesId + after } ?: pageOf(url)

    /** The page [url] as Mihon writes it; null for a blank one. */
    internal fun pageOf(url: String): String? = when {
        url.isBlank() -> null
        base == null -> url
        else -> (if (slash) "/" else "") + (pathUnder(base, url) ?: withoutHost(url)).trimStart('/')
    }
}

private val sourceList = ListSerializer(MihonSourceLink.serializer())

// why: synced, since the works it is needed for are too; lenient, since a later version of the app on another device may know more of a source
internal val MihonSourcesPref: Pref<List<MihonSourceLink>> = Pref(
    "import.mihonSources",
    PrefScope.SYNCED,
    emptyList(),
    { lenientJson.encodeToString(sourceList, it) },
    { s -> runCatching { lenientJson.decodeFromString(sourceList, s) }.getOrNull() },
)

/** What is left of [url] after [base]; null when it is not under it. */
private fun pathUnder(base: String, url: String): String? {
    val root = base.trimEnd('/')
    val rest = if (url.startsWith(root)) url.substring(root.length) else return null
    return rest.takeIf { it.isEmpty() || it[0] == '/' || it[0] == '?' }
}

private fun withoutHost(url: String): String {
    if ("://" !in url) return url
    val rest = url.substringAfter("://")
    val at = rest.indexOfFirst { it == '/' || it == '?' }
    return if (at < 0) "" else rest.substring(at)
}

/** These sources with what a later import [found], which wins for a source both have. */
internal fun List<MihonSourceLink>.learned(found: List<MihonSourceLink>): List<MihonSourceLink> {
    val ids = found.mapTo(HashSet()) { it.id }
    return filter { it.id !in ids } + found
}

/** The source of [extension] that serves [url], else the one with the most works: Mihon has a source for each language where an extension here has one. */
internal fun List<MihonSourceLink>.ofExtension(extension: String, url: String): MihonSourceLink? {
    val all = filter { it.extension == extension }.sortedByDescending { it.works }
    return all.firstOrNull { it.base != null && pathUnder(it.base, url) != null } ?: all.firstOrNull()
}

/** What the comics of an import tell about their Mihon sources, whose names are [names]. */
internal fun mihonSourcesOf(resolved: List<ResolvedWork>, names: Map<Long, String>): List<MihonSourceLink> = resolved
    .filter { it.work.type == ContentType.COMIC }
    .groupBy { it.work.entry.source }
    .map { (id, works) ->
        val url = works.first().work.entry.url
        // why: a source that writes its addresses in more than one shape has none to build a new one from
        val around = works.map { aroundId(it.work.entry.url, it.seriesId) }.distinct().singleOrNull()
        MihonSourceLink(
            id = id,
            name = names[id].orEmpty(),
            extension = works.first().source,
            works = works.size,
            base = if (webAddress(url) != null) null else works.first().link.removeSuffix("/" + url.trimStart('/')),
            slash = url.startsWith("/"),
            before = around?.first,
            after = around?.second.orEmpty(),
        )
    }

private fun aroundId(url: String, seriesId: String): Pair<String, String>? {
    val parts = url.split(seriesId)
    if (parts.size != 2) return null
    val (before, after) = parts
    // why: an id inside a longer word is there by chance
    val apart = before.lastOrNull()?.isLetterOrDigit() != true && after.firstOrNull()?.isLetterOrDigit() != true
    return if (apart) before to after else null
}
