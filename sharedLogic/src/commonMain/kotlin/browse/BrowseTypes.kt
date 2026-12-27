package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.optionalStringPref
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** The content types Browse offers, in the order its type bar lists them. */
public val BROWSE_TYPE_ORDER: List<ContentType> =
    listOf(ContentType.VIDEO, ContentType.LIVE, ContentType.MUSIC, ContentType.PODCAST, ContentType.COMIC, ContentType.BOOK, ContentType.AUDIOBOOK)

/**
 * What a feed section holds: the type the source [declared] for it, else the only type of its source ([sourceTypes]),
 * else the most common type among [firstPage]'s items (a tie goes to the earlier in [BROWSE_TYPE_ORDER]); null when none of them tells.
 */
public fun sectionType(declared: ContentType?, sourceTypes: Set<ContentType>, firstPage: List<Item>?): ContentType? {
    if (declared != null) return declared
    if (sourceTypes.size == 1) return sourceTypes.first()
    val counts = firstPage.orEmpty().groupingBy { it.type }.eachCount()
    return counts.maxOfOrNull { it.value }?.let { top -> BROWSE_TYPE_ORDER.firstOrNull { counts[it] == top } ?: counts.entries.first { it.value == top }.key }
}

/** The types of a source: the ones it [declared] when it declared any, else the types of its sections ([sectionTypes]). */
public fun sourceTypes(declared: Set<ContentType>, sectionTypes: Collection<ContentType?>): Set<ContentType> = declared.ifEmpty { sectionTypes.filterNotNull().toSet() }

/** One pinned section: it shows as a shelf on its type's home and inside its source. */
@Serializable
public data class ShelfPin(val sourceKey: String, val sectionId: String)

/** The pins nobody has edited: the first section of each source, in source order. A source without sections has none. */
public fun defaultPins(sections: List<Pair<String, List<FeedSection>>>): List<ShelfPin> = sections.mapNotNull { (source, list) -> list.firstOrNull()?.let { ShelfPin(source, it.id) } }

/** Adds [pin] at the end, or removes it when it is already there. */
public fun <T> List<T>.togglePin(pin: T): List<T> = if (pin in this) this - pin else this + pin

/** Moves [pin] by [by] places (negative: earlier), stopping at either end; the list is unchanged when [pin] is not in it. */
public fun <T> List<T>.movePin(pin: T, by: Int): List<T> {
    val from = indexOf(pin)
    if (from < 0) return this
    val to = (from + by).coerceIn(0, lastIndex)
    return toMutableList().apply {
        removeAt(from)
        add(to, pin)
    }
}

/**
 * The source keys a search under [type] goes to: those whose types contain it. A source with no declared types ([sources]'s empty set) is in every type.
 * A null [type] is every source. Order is kept.
 */
public fun searchScope(type: ContentType?, sources: List<Pair<String, Set<ContentType>>>): List<String> = sources.filter { (_, types) -> type == null || types.isEmpty() || type in types }.map { it.first }

/** [results] grouped by source: the groups of [order] first, then any other source in the order it first appears; items keep their order. */
public fun groupBySource(results: List<SourcedItem>, order: List<String>): List<Pair<String, List<SourcedItem>>> {
    val by = results.groupBy { it.key }
    return (order.filter { it in by } + by.keys.filter { it !in order }).map { it to by.getValue(it) }
}

private val pinJson = Json { ignoreUnknownKeys = true }
private val pinList = ListSerializer(ShelfPin.serializer())

/** The pinned sections, in shelf order; null until the user first edits them, and then each source's first section stands ([defaultPins]). [BrowsePins] adds those that do not sync. */
public val BrowseShelvesPref: Pref<List<ShelfPin>?> = Pref(
    "browse.shelves",
    PrefScope.SYNCED,
    null,
    { pinJson.encodeToString(pinList, it.orEmpty()) },
    { s -> runCatching { pinJson.decodeFromString(pinList, s) }.getOrNull() },
)

/** All the pinned sections as this device last had them, when some are of a source whose key stays here ([BrowsePins]); else empty. */
public val BrowseLocalShelvesPref: Pref<List<ShelfPin>> = Pref(
    "device.browse.shelves",
    PrefScope.DEVICE,
    emptyList(),
    { pinJson.encodeToString(pinList, it) },
    { s -> runCatching { pinJson.decodeFromString(pinList, s) }.getOrNull() },
)

private val sourceKeyList = ListSerializer(String.serializer())

/** The keys of the sources the user pinned, in the order Browse's list has them; one whose source is not installed here stays stored. [BrowsePins] adds those that do not sync. */
public val BrowseSourcePinsPref: Pref<List<String>> = Pref(
    "browse.sourcePins",
    PrefScope.SYNCED,
    emptyList(),
    { pinJson.encodeToString(sourceKeyList, it) },
    { s -> runCatching { pinJson.decodeFromString(sourceKeyList, s) }.getOrNull() },
)

/** All the pinned sources as this device last had them, when the key of some stays here ([BrowsePins]); else empty. */
public val BrowseLocalSourcePinsPref: Pref<List<String>> = Pref(
    "device.browse.sourcePins",
    PrefScope.DEVICE,
    emptyList(),
    { pinJson.encodeToString(sourceKeyList, it) },
    { s -> runCatching { pinJson.decodeFromString(sourceKeyList, s) }.getOrNull() },
)

/** The content type Browse was last on; null shows the first one there is. */
public val BrowseTypePref: Pref<ContentType?> = Pref(
    "device.browse.type",
    PrefScope.DEVICE,
    null,
    { it?.name.orEmpty() },
    { s -> ContentType.entries.firstOrNull { it.name == s } },
)

/** The source whose chosen channels Browse was last on together, in place of a type ([BrowseTypePref]). */
public val BrowseChannelsPref: Pref<String?> = optionalStringPref("device.browse.channels", PrefScope.DEVICE)

/** What a shelf showed last time: its pin, the section's title as the source gave it, and its type when known. */
@Serializable
public data class ShelfLabel(val pin: ShelfPin, val title: String, val type: ContentType? = null)

private val labelList = ListSerializer(ShelfLabel.serializer())

/** The shelves Browse last showed on this device, in shelf order: what its skeletons draw before the catalog loads. A cache, so device scoped. */
public val BrowseShelfLabelsPref: Pref<List<ShelfLabel>> = Pref(
    "device.browse.shelfLabels",
    PrefScope.DEVICE,
    emptyList(),
    { pinJson.encodeToString(labelList, it) },
    { s -> runCatching { pinJson.decodeFromString(labelList, s) }.getOrNull() },
)
