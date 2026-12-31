package io.gitlab.marcosfariasdev.tyba.sharedlogic.views

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

/** A list that keeps saved views (docs/library.md). [key] names it in the stored keys, so it never changes. */
public enum class ViewSurface(internal val key: String) {
    /** The Feed's Recent and Inbox. */
    FEED("feed"),

    /** The Library's All works. */
    COLLECTION("collection"),
}

/** The [ViewFacet.kind] of a pick of a subscription group, whose [ViewFacet.id] is the group's id on the device that saved it. */
public const val GROUP_FACET: String = "GROUP"

/**
 * One pick of a saved view: the value [id] of the facet [kind], kept or, [excluded], left out. [kind] is text and not an enum, so a facet a newer
 * version added is still read, kept and told of. [name] is what the pick was called when it was saved, to name it once it is gone.
 */
public data class ViewFacet(val kind: String, val id: String, val excluded: Boolean = false, val name: String? = null, val scope: String? = null)

/**
 * What a saved view asks of its list: the choice, never its results. [mode] and [sort] are the list's own names for its tab and its order, null when it
 * has none; [text] is a search the user chose to save, and [hideFinished] a choice over the preference every view starts from, null to follow it.
 */
public data class ViewQuery(
    val facets: List<ViewFacet> = emptyList(),
    val mode: String? = null,
    val sort: String? = null,
    val text: String? = null,
    val hideFinished: Boolean? = null,
)

/** A named [query] of one list. [readable] is false when a newer version wrote it in a form this one does not know, so it cannot be shown as it was meant. */
public data class SavedView(val id: String, val name: String, val query: ViewQuery, val createdAtMillis: Long = 0, val readable: Boolean = true)

/**
 * What a saved view comes to on this device: its [query] with the picks that still name something, and the ones that are [gone]. [unreadable] says that
 * it holds a facet, or a form, only a newer version knows.
 */
public data class ViewFit(val query: ViewQuery, val gone: List<ViewFacet> = emptyList(), val unreadable: Boolean = false) {
    /** Whether the list would read wider than the view was saved: all it includes of a facet is gone, or part of it cannot be read. */
    public val blocked: Boolean get() = unreadable || gone.any { !it.excluded && !query.facets.includes(it.kind) }

    /** The [gone] picks the view can lose for good: not the only ones it includes of a facet, without which it would show every value. */
    public val removable: List<ViewFacet> get() = if (unreadable) emptyList() else gone.filter { it.excluded || query.facets.includes(it.kind) }
}

private fun List<ViewFacet>.includes(kind: String) = any { !it.excluded && it.kind == kind }

/** This view on this device: [kinds] are the facets its list knows, and [now] is a pick as this device has it, or null when it is gone. */
public fun SavedView.fit(kinds: Set<String>, now: (ViewFacet) -> ViewFacet?): ViewFit {
    val (known, unknown) = query.facets.partition { it.kind in kinds }
    val found = known.map { it to now(it) }
    return ViewFit(query.copy(facets = found.mapNotNull { it.second }), found.filter { it.second == null }.map { it.first }, unreadable = !readable || unknown.isNotEmpty())
}

/** The form this version writes. A change an older version would misread raises it; a new facet does not, since every version tells of a facet it does not know. */
private const val VIEW_FORM = 1

@Serializable
private data class WireFacet(val kind: String, val id: String, val out: Boolean = false, val name: String? = null, val scope: String? = null)

@Serializable
private data class WireQuery(val facets: List<WireFacet> = emptyList(), val mode: String? = null, val sort: String? = null, val text: String? = null, val hideFinished: Boolean? = null)

@Serializable
private data class WireView(val form: Int = VIEW_FORM, val name: String = "", val created: Long = 0)

private val viewJson = Json { ignoreUnknownKeys = true }

private val queryKeys = listOf("facets", "mode", "sort", "text", "hideFinished")

/** The view stored as [stored] under [id]; null for a value that is no view, which stays stored as it is. */
internal fun savedViewOf(id: String, stored: String): SavedView? {
    val raw = viewObject(stored) ?: return null
    val head = raw.read<WireView>() ?: return null
    if (head.name.isBlank()) return null
    val query = raw.read<WireQuery>()
    return SavedView(id, head.name, query?.toQuery() ?: ViewQuery(), head.created, readable = query != null && head.form <= VIEW_FORM)
}

/** A new view as it is stored. */
internal fun storedView(name: String, query: ViewQuery, createdAtMillis: Long): String = JsonObject(
    mapOf("form" to JsonPrimitive(VIEW_FORM), "name" to JsonPrimitive(name), "created" to JsonPrimitive(createdAtMillis)) + query.toWire(),
).toString()

/** This stored view called [name]; every other field stays, the ones only a newer version knows included. */
internal fun String.withViewName(name: String): String = editView { it + ("name" to JsonPrimitive(name)) }

/** This stored view asking [query] in place of what it asked; its name and the fields only a newer version knows stay. */
internal fun String.withViewQuery(query: ViewQuery): String = editView { it - queryKeys.toSet() + query.toWire() }

/** This stored view with every pick of [kind] that [change] gives another id or name written again; null leaves a pick as it is. */
internal fun String.withViewFacets(kind: String, change: (ViewFacet) -> ViewFacet?): String = editView { view ->
    val facets = view["facets"] as? JsonArray ?: return@editView view
    val next = facets.map { element -> element.changed(kind, change) }
    if (next == facets.toList()) view else view + ("facets" to JsonArray(next))
}

/** This stored view without the picks [gone], whatever they are called now; the only ones it includes of a facet stay, since it would show every value without them. */
internal fun String.withoutViewFacets(gone: List<ViewFacet>): String = editView { view ->
    val facets = view["facets"] as? JsonArray ?: return@editView view
    val picks = facets.map { it to (it as? JsonObject)?.read<WireFacet>()?.toFacet() }
    val lost = gone.mapTo(HashSet()) { it.copy(name = null) }
    val kept = picks.mapNotNull { it.second }.filter { it.copy(name = null) !in lost }
    val left = picks.filter { (_, pick) -> pick == null || pick in kept || (!pick.excluded && !kept.includes(pick.kind)) }
    if (left.size == picks.size) view else view + ("facets" to JsonArray(left.map { it.first }))
}

private fun JsonElement.changed(kind: String, change: (ViewFacet) -> ViewFacet?): JsonElement {
    val raw = this as? JsonObject ?: return this
    val facet = raw.read<WireFacet>()?.takeIf { it.kind == kind }?.toFacet() ?: return this
    val next = change(facet) ?: return this
    return JsonObject(raw + ("id" to JsonPrimitive(next.id)) + (next.name?.let { mapOf("name" to JsonPrimitive(it)) }.orEmpty()))
}

// why: a value that is not a view (an older or a broken one) is never rewritten
private fun String.editView(change: (Map<String, JsonElement>) -> Map<String, JsonElement>): String {
    val raw = viewObject(this) ?: return this
    val next = change(raw)
    return if (next == raw.toMap()) this else JsonObject(next).toString()
}

private fun viewObject(stored: String): JsonObject? = try {
    viewJson.parseToJsonElement(stored) as? JsonObject
} catch (_: SerializationException) {
    null
}

private inline fun <reified T> JsonObject.read(): T? = try {
    viewJson.decodeFromJsonElement<T>(this)
} catch (_: IllegalArgumentException) {
    null
}

private fun WireFacet.toFacet() = ViewFacet(kind, id, out, name, scope)

private fun WireQuery.toQuery() = ViewQuery(facets.map { it.toFacet() }, mode, sort, text, hideFinished)

private fun ViewQuery.toWire(): Map<String, JsonElement> = viewJson.encodeToJsonElement(
    WireQuery.serializer(),
    WireQuery(facets.map { WireFacet(it.kind, it.id, it.excluded, it.name, it.scope) }, mode, sort, text, hideFinished),
).jsonObject
