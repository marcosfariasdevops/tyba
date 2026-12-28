package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The highest age rating the user allows (docs/library.md). Adult sources show only from [ContentRating.EROTICA] up. */
public val MaxContentRatingPref: Pref<ContentRating> = enumPref("content.maxRating", PrefScope.SYNCED, ContentRating.SUGGESTIVE)

/** The quick, temporary SFW switch (docs/library.md): content above Suggestive is blurred or hidden while it is on. Per device. */
public val SfwModePref: Pref<Boolean> = boolPref("device.content.sfwMode", PrefScope.DEVICE, false)

/** How SFW mode treats content above Suggestive. */
public enum class SfwStyle { BLUR, HIDE }

public val SfwStylePref: Pref<SfwStyle> = enumPref("content.sfwStyle", PrefScope.SYNCED, SfwStyle.BLUR)

/** What a list does with one item. */
public enum class ContentVisibility { SHOW, BLUR, HIDE }

/** The rating an item counts as: its own, or the default for its source's [audience]. */
public fun effectiveRating(rating: ContentRating?, audience: Audience): ContentRating = rating ?: when (audience) {
    Audience.GENERAL -> ContentRating.SAFE
    Audience.MIXED -> ContentRating.SUGGESTIVE
    Audience.ADULT -> ContentRating.EROTICA
}

/** Above [max] is always hidden; with [sfwMode] on, above Suggestive is blurred or hidden by [style]. */
public fun contentVisibility(rating: ContentRating, max: ContentRating, sfwMode: Boolean, style: SfwStyle): ContentVisibility = when {
    rating > max -> ContentVisibility.HIDE
    sfwMode && rating > ContentRating.SUGGESTIVE -> if (style == SfwStyle.BLUR) ContentVisibility.BLUR else ContentVisibility.HIDE
    else -> ContentVisibility.SHOW
}

/** Whether the SFW switch is worth offering: with [max] at Suggestive or below it would change nothing. */
public fun sfwModeOffered(max: ContentRating): Boolean = max > ContentRating.SUGGESTIVE

/** The languages the user reads, as comma-separated tags in their order (docs/library.md); empty: the app's language, then English. */
public val ReadingLanguagesPref: Pref<String> = stringPref("content.readingLanguages", PrefScope.SYNCED)

/** The reading languages extensions read as `readingLanguages`: the picked tags, or the app's primary language and English when none is picked. */
public fun readingLanguagesFor(pick: String, appTag: String): List<String> = pick.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    .ifEmpty { listOf(appTag.substringBefore('-').substringBefore('_').lowercase(), "en") }
    .distinct()

/**
 * Whether a source shows content tagged [tag] to someone who reads [pick]: the same tag, or [pick] without a region covers its regions (pt covers pt-BR).
 * es-la, as MangaDex tags Latin American Spanish, is es-419.
 */
public fun languageCovers(pick: String, tag: String): Boolean {
    val p = languageKey(pick)
    val t = languageKey(tag)
    return t == p || t.startsWith("$p-")
}

private fun languageKey(tag: String): String = tag.replace('_', '-').lowercase().let { if (it == "es-la") "es-419" else it }

/** The languages picked for one work (docs/library.md): comma-separated tags from its Series.languages; empty follows ReadingLanguagesPref. */
public fun workLanguagesPref(source: String, seriesId: String): Pref<String> = stringPref("content.work.$source.$seriesId.languages", PrefScope.SYNCED)

/**
 * The languages to ask for a work in (docs/library.md). [pick] (the stored value) when it names tags the work lists, in the pick's order (all of it when the work
 * lists none); else the tags of [seriesLanguages] that [global] covers ([languageCovers]), in [global]'s order; none covered: the
 * work's first language. A work that lists no languages and has no pick gets [global].
 */
public fun effectiveWorkLanguages(pick: String, global: List<String>, seriesLanguages: List<String>): List<String> {
    val picked = pick.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (seriesLanguages.isEmpty()) return picked.ifEmpty { global }
    val named = picked.mapNotNull { p -> seriesLanguages.firstOrNull { it.equals(p, ignoreCase = true) } }.distinct()
    if (named.isNotEmpty()) return named
    val covered = global.flatMap { g -> seriesLanguages.filter { languageCovers(g, it) } }.distinct()
    return covered.ifEmpty { listOf(seriesLanguages.first()) }
}

/** The ratings up to this one, least adult first: what extensions read as `contentRatings`. */
public fun ContentRating.andBelow(): List<ContentRating> = ContentRating.entries.filter { it <= this }

/** The source's audience if present, otherwise the manifest's. */
public fun Manifest.audienceOf(sourceId: String?): Audience = sources.firstOrNull { it.id == sourceId }?.audience ?: audience

/** The most adult audience among the extension's sources (its own when it lists none): what a label or index entry for the whole extension shows. */
public fun Manifest.widestAudience(): Audience = sources.maxOfOrNull { it.audience ?: audience } ?: audience

/** The languages the source publishes in: its own list, else the manifest's. */
public fun Manifest.languagesOf(sourceId: String?): List<String> = sources.firstOrNull { it.id == sourceId }?.languages ?: languages

/** Whether an adult source shows under [max]. */
public fun adultSourcesShown(max: ContentRating): Boolean = max >= ContentRating.EROTICA

/** Whether an adult source shows under [max] with SFW mode [sfwMode]: SFW mode hides them all. */
public fun adultSourcesShown(max: ContentRating, sfwMode: Boolean): Boolean = adultSourcesShown(max) && !sfwMode

/**
 * What every list applies to stored and listed rows (docs/library.md): the limit, SFW mode and its [style].
 * [adultSources] and [mixedSources] are the keys rows carry in [ItemRow.source] for installed adult and mixed sources; [builtInSources] are the
 * keys of the app's own ones, whatever their audience. [storedAdultSources] and [storedMixedSources] are the ids of extensions with an adult or a
 * mixed source among them: a stored row keeps only the id, so it counts by the most adult of its extension's sources.
 * [onLivePage]: stored rows go without those two ([livePage]).
 * [followRatings] are the stored ratings of the series that are followed or in a media link, null while they are read; only [ContentGatekeeper.followGate] has them.
 */
public data class ContentGate(
    val max: ContentRating = ContentRating.PORNOGRAPHIC,
    val sfwMode: Boolean = false,
    val style: SfwStyle = SfwStyle.BLUR,
    val adultSources: Set<String> = emptySet(),
    val mixedSources: Set<String> = emptySet(),
    val builtInSources: Set<String> = emptySet(),
    val storedAdultSources: Set<String> = emptySet(),
    val storedMixedSources: Set<String> = emptySet(),
    val followRatings: Map<SubKey, ContentRating>? = emptyMap(),
    val onLivePage: Boolean = false,
) {
    /** What something of [source] counts as: its own [rating], else the source's default ([effectiveRating]); [stored] as for [visibility]. */
    public fun effective(source: String, rating: ContentRating?, stored: Boolean = false): ContentRating = effectiveRating(rating, audience(source, stored))

    private fun audience(source: String, stored: Boolean = false) = when {
        source in adultSources || (stored && source in storedAdultSources) -> Audience.ADULT
        source in mixedSources || (stored && source in storedMixedSources) -> Audience.MIXED
        else -> Audience.GENERAL
    }

    /**
     * What the creator [creatorId] of [source] counts as where it is a source of its own, as a channel of a built-in source is; null for any
     * other creator, which goes by [source].
     */
    public fun creatorRating(source: String, creatorId: String): ContentRating? = creatorAudience(source, creatorId)?.let { effectiveRating(null, it) }

    /** Who such a creator is for ([creatorRating]); null for any other. */
    public fun creatorAudience(source: String, creatorId: String): Audience? = if (isBuiltInSource(source)) sourceKey(source, creatorId.substringBefore(':')).takeIf { it in builtInSources }?.let { audience(it) } else null

    /**
     * What the gate does with something of [source] rated [rating], made by [creatorId] where that is known: it counts as [effective], and at
     * least as its creator does now ([creatorRating]), since a stored rating is from when it was listed. [stored]: it is of a stored row
     * ([storedAdultSources]), not of a page or a list fetched from its source.
     */
    public fun visibility(source: String, rating: ContentRating?, creatorId: String? = null, stored: Boolean = false): ContentVisibility {
        val creator = creatorId?.let { creatorRating(source, it) }
        val own = effectiveRating(rating, audience(source, stored && !onLivePage))
        return contentVisibility(if (creator == null) own else maxOf(own, creator), max, sfwMode, style)
    }

    public fun visibility(row: ItemRow): ContentVisibility = visibility(row.source, row.contentRating, row.creatorId, isStored(row))

    /**
     * What the gate does with a follow or a media link's member in a list of them (docs/library.md): it counts by [rating], else by its series' stored
     * rating ([followRatings]), else by its source's default, so an unrated channel of a mixed source shows. While the stored ratings are read a series counts as the strictest.
     */
    // why: every list of follows asks here, so whether SFW mode's Blur masks the lists that manage them is decided in this one place
    public fun visibility(follow: MemberKey, rating: ContentRating? = null): ContentVisibility = offPage().visibility(follow.source, rating ?: storedRating(follow), follow.refId, stored = true)

    public fun visibility(follow: Subscription): ContentVisibility = visibility(MemberKey(follow.source, follow.kind, follow.creatorId))

    /** Why a list of [follows] shows none of them under this gate, as [emptiedBy]. */
    public fun followsHiddenBy(follows: List<MemberKey>): HiddenBy? = offPage().emptiedBy(follows, { it.source }, ::storedRating, { it.refId }, { true })

    // why: a list of follows opened from a live page, such as Add member, still lists stored rows and not what the page has fetched
    private fun offPage() = if (onLivePage) copy(onLivePage = false) else this

    private fun storedRating(follow: MemberKey): ContentRating? = when {
        follow.kind != SubscriptionKind.SERIES -> null
        followRatings == null -> ContentRating.PORNOGRAPHIC
        else -> followRatings[follow.subKey]
    }

    /** Whether a notification may name [row]: not when the gate blurs or hides it, since a lock screen shows it to anyone. */
    public fun mayName(row: ItemRow): Boolean = visibility(row) == ContentVisibility.SHOW

    /** [rows] without the ones to hide, in order; blurred ones stay for the UI to blur. */
    public fun <T : ItemRow> visible(rows: List<T>): List<T> = rows.filter { visibility(it) != ContentVisibility.HIDE }

    /** Why [items] show nothing under this gate: null when the list is empty or at least one item shows (or blurs), else [HiddenBy]. */
    public fun <T> emptiedBy(items: List<T>, source: (T) -> String, rating: (T) -> ContentRating?, creatorId: (T) -> String? = { null }, stored: (T) -> Boolean = { false }): HiddenBy? {
        if (items.isEmpty() || items.any { visibility(source(it), rating(it), creatorId(it), stored(it)) != ContentVisibility.HIDE }) return null
        // why: with SFW mode off, an item that would show means SFW mode is what hides it; otherwise only the age limit does
        val open = copy(sfwMode = false)
        return if (sfwMode && items.any { open.visibility(source(it), rating(it), creatorId(it), stored(it)) != ContentVisibility.HIDE }) HiddenBy.SFW_MODE else HiddenBy.AGE_LIMIT
    }

    public fun emptiedBy(rows: List<ItemRow>): HiddenBy? = emptiedBy(rows, { it.source }, { it.contentRating }, { it.creatorId }, ::isStored)

    /** This gate on a page fetched from its source, such as a channel's or a media link's: the stored rows it shows go as the rest of it does, a list of follows opened from it does not. */
    public fun livePage(): ContentGate = copy(onLivePage = true)

    // why: of the rows, only a PlayItem can be what a source has just listed
    private fun isStored(row: ItemRow): Boolean = row !is PlayItem || row.origin.storedRow
}

/** The gate for [max], [sfwMode] and [style] over the installed [sources], with the keys of the adult and mixed ones; [stored]: one entry per id that stored rows keep. */
public fun contentGateOf(max: ContentRating, sfwMode: Boolean, style: SfwStyle, sources: List<BrowseSource>, stored: List<BrowseSource> = emptyList()): ContentGate = ContentGate(
    max,
    sfwMode,
    style,
    adultSources = sources.filter { it.audience == Audience.ADULT }.mapTo(HashSet()) { it.key },
    // why: nobody rates what is in a torrent
    mixedSources = sources.filter { it.audience == Audience.MIXED }.mapTo(hashSetOf(TORRENT_SOURCE)) { it.key },
    builtInSources = sources.filter { it.sourceId != null && isBuiltInSource(it.extensionId) }.mapTo(HashSet()) { it.key },
    storedAdultSources = stored.filter { it.audience == Audience.ADULT }.mapTo(HashSet()) { it.key },
    storedMixedSources = stored.filter { it.audience == Audience.MIXED }.mapTo(HashSet()) { it.key },
)

/** What empties a list the gate hides every item of: SFW mode (the way out is turning it off) or the age limit (raising it). */
public enum class HiddenBy { SFW_MODE, AGE_LIMIT }

/**
 * What the host keeps of what a source lists (docs/library.md). [maxRating]: items rated above it are dropped. [audience] supplies the default
 * rating for unrated items. [readingLanguages]: an entry of a series in another language is
 * dropped; empty keeps every language. The default keeps everything.
 */
public data class ContentFilter(
    val maxRating: ContentRating = ContentRating.PORNOGRAPHIC,
    val audience: Audience = Audience.GENERAL,
    val readingLanguages: List<String> = emptyList(),
) {
    internal fun ratingOf(item: JsonObject): ContentRating {
        val raw = item.stringRating() ?: return effectiveRating(null, audience)
        return ContentRating.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ContentRating.PORNOGRAPHIC
    }

    internal fun keeps(item: JsonObject): Boolean {
        if (ratingOf(item) > maxRating) return false
        val isEntry = item["entry"].let { it != null && it !is JsonNull } || item["episode"].let { it != null && it !is JsonNull }
        val language = (item["language"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        return !isEntry || reads(language)
    }

    /** The same rules for an item a built-in source made, which never was JSON. */
    internal fun keeps(item: Item): Boolean = effectiveRating(item.contentRating, audience) <= maxRating && (item.entry == null || reads(item.language))

    private fun reads(language: String?): Boolean = language == null || readingLanguages.isEmpty() || readingLanguages.any { languageCovers(it, language) }
}

// why: an item is the only listed object with all of id, type, title and url; sections, comments and streams lack one of them
private fun JsonObject.isItem(): Boolean = "id" in this && "type" in this && "title" in this && "url" in this

private fun JsonObject.stringRating(): String? = (this["contentRating"] as? JsonPrimitive)?.takeIf { it.isString }?.content

/** Gives unrated items in result lists [rating] before filtering and decoding; meant for a `section` result, whose items are all entries of one series. */
internal fun JsonElement.withRatingDefault(rating: ContentRating): JsonElement = when (this) {
    is JsonArray -> JsonArray(
        map { element ->
            val nested = element.withRatingDefault(rating)
            if (nested is JsonObject && nested.isItem() && nested.stringRating() == null) {
                JsonObject(nested + ("contentRating" to JsonPrimitive(rating.name.lowercase())))
            } else {
                nested
            }
        },
    )

    is JsonObject -> JsonObject(mapValues { (_, value) -> value.withRatingDefault(rating) })

    else -> this
}

/** Drops, from every list in the result, the items [filter] does not keep. A single item (a detail, a series) is left alone: it was asked for. */
internal fun JsonElement.filteredBy(filter: ContentFilter): JsonElement = when (this) {
    is JsonArray -> JsonArray(filter { e -> e !is JsonObject || !e.isItem() || filter.keeps(e) }.map { it.filteredBy(filter) })
    is JsonObject -> JsonObject(mapValues { (_, v) -> v.filteredBy(filter) })
    else -> this
}
