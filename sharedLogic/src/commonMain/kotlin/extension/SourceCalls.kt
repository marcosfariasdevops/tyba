package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheWindow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Cached
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReuseHeadersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SourceStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFatal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.isFresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.sourceStatsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguageTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ResolvedMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.titles.TitlesReload
import kotlinx.coroutines.flow.Flow
import okio.ByteString
import okio.IOException

/**
 * Calls to a source's runtime (docs/extensions.md), the page cache in front of them (docs/network.md) and the source's refresh stats.
 * The source's id picks who answers: [builtIns] for one of the app's own ([isBuiltInSource]), else an installed extension. Koin holds one.
 */
public class SourceCalls internal constructor(
    private val extensions: ExtensionRepository,
    private val builtIns: BuiltInSourceRegistry,
    @PublishedApi internal val relay: SourceRelay,
    private val cache: ChannelCacheDao,
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val titles: TitlesReload,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) {
    private val variants: TextVariantDao get() = db.textVariants()

    /** The runtime of [source], one of its sources with [sourceId]; null when there is no such extension or built-in source. */
    @PublishedApi
    internal suspend fun open(source: String, sourceId: String?): ExtensionRuntime? = if (isBuiltInSource(source)) builtIns.open(source, sourceId) else extensions.openRuntime(source, sourceId)

    /** Why [open] found no [source]: what the app's own source lacks, else [notInstalled]. */
    @PublishedApi
    internal suspend fun absence(source: String): Throwable = lacks(source, null) ?: notInstalled(source)

    /** See [BuiltInSources.lacks]; nothing for an extension. */
    internal val lacks: Flow<(source: String, creatorId: String?) -> IOException?> get() = builtIns.lacks

    internal suspend fun lacks(source: String, creatorId: String?): IOException? = if (isBuiltInSource(source)) builtIns.lacks(source, creatorId) else null

    /** See [BuiltInSources.keepsPages]; an extension's always do. */
    internal fun keepsPages(source: String): Boolean = builtIns.keepsPages(source)

    /** See [BuiltInSources.picture]; null for an extension. */
    internal suspend fun picture(source: String, url: String): ByteString? = if (isBuiltInSource(source)) builtIns.picture(source, url) else null

    /** See [BuiltInSourceRegistry.mediaCreators]. */
    internal val mediaCreators: Flow<Map<String, List<CreatorRef>>> get() = builtIns.mediaCreators

    /** See [BuiltInSources.media]; null for an extension. */
    internal fun media(source: String): MediaSource? = if (isBuiltInSource(source)) builtIns.media(source) else null

    /** See [BuiltInSources.works]; null for an extension. */
    internal fun works(source: String): WorkSource? = if (isBuiltInSource(source)) builtIns.works(source) else null

    /** See [BuiltInSources.ads]; null for an extension. */
    internal fun ads(source: String): AdSource? = if (isBuiltInSource(source)) builtIns.ads(source) else null

    /**
     * [rt], opened for [source] (under [sourceId]), with the host's text picking (ADR 0026): raw results are seeded into the variant cache and
     * then passed through [chooseText] before any caller sees or stores them. A built-in source gets the user's [ContentFilter] here too, which
     * an extension's runtime has since it was loaded.
     */
    @PublishedApi
    internal suspend fun prepare(rt: ExtensionRuntime, source: String, sourceId: String?): ExtensionRuntime {
        val appTag = deviceLanguageTag()
        val kept = keptLanguagesFor(prefs.prefValue(KeptLanguagesPref), appTag)
        val key = normalizedSourceKey(source, sourceId)
        val onItems: suspend (List<Item>) -> List<Item> = { items -> pickItems(key, kept, items) }
        val onDetail: suspend (Detail) -> Detail = { detail -> pickDetail(key, kept, detail) }
        val onSeries: suspend (Series) -> Series = { series -> pickSeries(key, kept, series) }
        if (rt is QuickJsRuntime) {
            rt.onItems = onItems
            rt.onDetail = onDetail
            rt.onSeries = onSeries
            return rt
        }
        val filter = ContentFilter(
            maxRating = prefs.prefValue(MaxContentRatingPref),
            // why: a call that names no source may answer with any of them, so it goes by the most adult one, and a source taken away since it was opened does too
            audience = builtIns.of(source).let { if (sourceId == null) it.byIdAlone() else it }.pick(sourceId)?.audience ?: Audience.ADULT,
            readingLanguages = readingLanguagesFor(prefs.prefValue(ReadingLanguagesPref), appTag),
        )
        return HostedBuiltIn(rt, filter, onItems, onDetail, onSeries)
    }

    /** What [source] says it offers, [sourceId] when it names one of its sources; empty when it is not there or its stored manifest no longer decodes. */
    internal suspend fun capabilitiesOf(source: String, sourceId: String? = null): Set<Capability> = if (isBuiltInSource(source)) {
        builtIns.of(source).filter { sourceId == null || it.sourceId == sourceId }.flatMapTo(HashSet()) { it.capabilities }
    } else {
        db.extensions().installed(source)?.manifestOrNull()?.capabilitiesOf(sourceId).orEmpty()
    }

    /**
     * Runs [block] on [source]'s runtime, opened for this call and closed after (also on failure or cancellation). Not there: throws its [absence].
     * A failure that looks like a block runs [block] once more through a paired device ([SourceRelay.reroute]).
     */
    public suspend inline fun <T> callSource(source: String, sourceId: String? = null, block: (ExtensionRuntime) -> T): T {
        val watch = relay.watch(source)
        while (true) {
            runCatchingExceptions {
                (open(source, sourceId) ?: throw absence(source)).use { rt -> block(prepare(rt, source, sourceId)) }.also { relay.succeeded(watch) }
            }.fold(
                onSuccess = { return it },
                // why: the failure is reported, never fatal here; a cancellation is not caught
                onFailure = { e -> if (!relay.reroute(watch, e)) throw e },
            )
        }
    }

    /** Like [callSource]; null when [source] is not there or no longer loads ([ExtensionUnloadable]). Any other failure to open, or one inside [block], still throws. */
    public suspend inline fun <T> callSourceOrNull(source: String, sourceId: String? = null, block: (ExtensionRuntime) -> T): T? {
        val watch = relay.watch(source)
        while (true) {
            runCatchingExceptions {
                open(source, sourceId)?.use { rt -> block(prepare(rt, source, sourceId)) }.also { relay.succeeded(watch) }
            }.fold(
                onSuccess = { return it },
                onFailure = { e ->
                    if (e is ExtensionUnloadable) {
                        // why: an OrNull caller asks whether the source can answer at all; the rejection itself shows where callSource reports source errors
                        CrashReports.error("extension", e)
                        return null
                    }
                    // why: the failure is reported, never fatal here; a cancellation is not caught
                    if (!relay.reroute(watch, e)) throw e
                },
            )
        }
    }

    /**
     * Opens [source] once and runs [each] for every item in order; one item's failure does not stop the rest.
     * Not installed: every item is [CallOutcome.NotInstalled], or [CallOutcome.Failed] when a built-in source says what this device lacks. Opening throws: every item is [CallOutcome.Failed] with that text and cause.
     * [onOutcome] runs after each item. CancellationException always propagates, and so does a fatal Error ([isFatal]), after its item's outcome; the runtime is closed at the end.
     */
    public suspend fun <K> forEachOfSource(
        source: String,
        items: List<K>,
        onOutcome: suspend (K, CallOutcome) -> Unit,
        each: suspend (ExtensionRuntime, K) -> Unit,
    ) {
        // why: a batch runs from the scheduled feed refresh, so what one item's script throws, an Error from the engine included (a stack overflow, a class that does not link), is that item's failure: an Error that left would end every refresh
        val opened = runCatchingContained { open(source, null) }.getOrElse { e ->
            // why: the failure is reported, never fatal here; a cancellation is not caught
            CrashReports.error("extension", e)
            val failed = CallOutcome.Failed(e.errorText(), e)
            for (k in items) onOutcome(k, failed)
            if (e.isFatal()) throw e
            return
        }
        if (opened == null) {
            val outcome = lacks(source, null)?.let { CallOutcome.Failed(it.errorText(), it) } ?: CallOutcome.NotInstalled
            for (k in items) onOutcome(k, outcome)
            return
        }
        opened.use {
            val rt = prepare(opened, source, null)
            for (k in items) {
                var fatal: Throwable? = null
                val outcome = runCatchingContained<CallOutcome> {
                    each(rt, k)
                    CallOutcome.Ok
                }.getOrElse { e ->
                    // why: the item's failure is reported and the rest go on, unless the VM itself failed (isFatal): then the batch ends after this outcome
                    CrashReports.error("extension", e)
                    if (e.isFatal()) fatal = e
                    CallOutcome.Failed(e.errorText(), e)
                }
                onOutcome(k, outcome)
                fatal?.let { throw it }
            }
        }
    }

    /** [entry]'s value with its freshness, in one read; null when there is no row or it no longer decodes (an older JSON shape counts as absent). */
    internal suspend fun <T> read(entry: CacheEntry<T>): Cached<T>? {
        val row = cache.get(entry.source, entry.owner, entry.key) ?: return null
        val value = try {
            lenientJson.decodeFromString(entry.serializer, row.json)
        } catch (e: IllegalArgumentException) {
            // why: our own code wrote this row, so only a stale shape fails here (SerializationException is an IllegalArgumentException); a background pass must not fail its caller, and the error log keeps the cause for the user to export
            CrashReports.error("source-cache", e)
            return null
        }
        // why: a row fetched before its source's titles language changed holds the old language, so it is fetched again (docs/library.md)
        return Cached(value, isFresh(row.fetchedAtMillis, clock(), windowMillis(entry.window)) && !titles.stale(entry.source, row.fetchedAtMillis))
    }

    /** Stores [value] for [entry], stamped with [clock], unless its source keeps none ([BuiltInSources.keepsPages]). */
    internal suspend fun <T> write(entry: CacheEntry<T>, value: T) {
        if (!keepsPages(entry.source)) return
        cache.put(ChannelCacheEntry(entry.source, entry.owner, entry.key, lenientJson.encodeToString(entry.serializer, value), clock()))
    }

    /** The cached value while it is fresh, else [fetch]'s answer, stored. A failed fetch stores nothing. One read. */
    internal suspend fun <T> cachedOrFetch(entry: CacheEntry<T>, fetch: suspend () -> T): T {
        read(entry)?.takeIf { it.fresh }?.let { return it.value }
        return fetch().also { write(entry, it) }
    }

    /** Every cached text variant of [itemId] on [source] for [kind], from one query; empty on a cache read failure. */
    public suspend fun cachedVariants(source: String, itemId: String, kind: TextVariantKind = TextVariantKind.ITEM): List<TextVariant> {
        val key = normalizedSourceKey(source, null)
        return runCatchingExceptions { variants.forItem(key, kind, itemId) }.getOrElse { e ->
            // why: a cache read must not fail the caller; the error log keeps the cause for the user to export
            CrashReports.error("source-cache", e)
            emptyList()
        }
    }

    /**
     * The item's text in [language] (ADR 0026): the variant cache first, else the source's `localizedText`, stored when non-null. A null
     * answer or a failure is never cached.
     */
    public suspend fun localizedText(source: String, itemId: String, language: String): LocalizedText? {
        val key = normalizedSourceKey(source, null)
        val cached = runCatchingExceptions { variants.get(key, TextVariantKind.ITEM, itemId, language) }.getOrElse { e ->
            // why: a cache read must not fail the source call; the error log keeps the cause for the user to export
            CrashReports.error("source-cache", e)
            null
        }
        cached?.let { return LocalizedText(it.title, it.description) }
        val (extensionId, sourceId) = parseSourceKey(source)
        val text = runCatchingExceptions { callSourceOrNull(extensionId, sourceId) { it.localizedText(itemId, language) } }.getOrElse { e ->
            // why: a failed translation is a missing variant, not a crash, and is never cached
            CrashReports.error("extension", e)
            null
        } ?: return null
        seedPage(key, listOf(Seed(TextVariantKind.ITEM, itemId, language, text.title, text.description)))
        return text
    }

    /**
     * The series' text in [language] (ADR 0026): the variant cache first, else the source's `localizedSeriesText`, stored when non-null. A
     * null answer or a failure is never cached.
     */
    public suspend fun localizedSeriesText(source: String, seriesId: String, language: String): LocalizedText? {
        val key = normalizedSourceKey(source, null)
        val cached = runCatchingExceptions { variants.get(key, TextVariantKind.SERIES, seriesId, language) }.getOrElse { e ->
            // why: a cache read must not fail the source call; the error log keeps the cause for the user to export
            CrashReports.error("source-cache", e)
            null
        }
        cached?.let { return LocalizedText(it.title, it.description) }
        val (extensionId, sourceId) = parseSourceKey(source)
        val text = runCatchingExceptions { callSourceOrNull(extensionId, sourceId) { it.localizedSeriesText(seriesId, language) } }.getOrElse { e ->
            // why: a failed translation is a missing variant, not a crash, and is never cached
            CrashReports.error("extension", e)
            null
        } ?: return null
        seedPage(key, listOf(Seed(TextVariantKind.SERIES, seriesId, language, text.title, text.description)))
        return text
    }

    /** What this device knows about refreshing [source] ([SourceStats]), live. */
    public fun sourceStats(source: String): Flow<SourceStats> = prefs.pref(sourceStatsPref(source))

    /** [headers] plus the missing allowlisted WebView session headers for [source]'s requests to [urls]; explicit values win. */
    internal suspend fun webViewHeaders(source: String?, headers: Map<String, String>, urls: Collection<String>): Map<String, String> = extensions.mergeWebViewSessionHeaders(source, headers, urls)

    /** See [BuiltInSources.play]; null for an extension's item. */
    internal suspend fun play(source: String, itemId: String): ResolvedMedia? = if (isBuiltInSource(source)) builtIns.play(source, itemId) else null

    /** See [BuiltInSources.file]; null for an extension's item. */
    internal suspend fun file(source: String, itemId: String, height: Int? = null, audioOnly: Boolean = false): SourceFile? = if (isBuiltInSource(source)) builtIns.file(source, itemId, height, audioOnly) else null

    /** [streams] with the missing allowlisted WebView session player headers for [source]'s stream and subtitle URLs. */
    internal suspend fun streamsWithWebViewHeaders(source: String?, streams: Streams): Streams = extensions.streamsWithWebViewSessionHeaders(source, streams)

    private fun normalizedSourceKey(source: String, sourceId: String?): String {
        val (extensionId, keySourceId) = parseSourceKey(source)
        return sourceKey(extensionId, sourceId ?: keySourceId)
    }

    private data class Seed(val kind: TextVariantKind, val itemId: String, val language: String, val title: String?, val description: String?)

    private suspend fun pickItems(source: String, kept: List<String>, items: List<Item>): List<Item> {
        seedPage(source, items.flatMap(::itemSeeds))
        return items.map { chooseText(it, kept) }
    }

    private suspend fun pickDetail(source: String, kept: List<String>, detail: Detail): Detail {
        seedPage(source, detailSeeds(detail))
        val chosen = chooseText(detail, kept)
        if (detail.related.isEmpty()) return chosen
        return chosen.copy(related = detail.related.map { chooseText(it, kept) })
    }

    private suspend fun pickSeries(source: String, kept: List<String>, series: Series): Series {
        seedPage(source, seriesSeeds(series))
        return chooseText(series, kept)
    }

    private fun seriesSeeds(series: Series): List<Seed> = buildList {
        series.textLanguage?.takeIf { it.isNotBlank() }?.let { add(Seed(TextVariantKind.SERIES, series.id, it, series.title, series.description)) }
        val original = series.originalLanguage?.takeIf { it.isNotBlank() }
        if (original != null && (series.originalTitle != null || series.originalDescription != null)) {
            add(Seed(TextVariantKind.SERIES, series.id, original, series.originalTitle, series.originalDescription))
        }
    }

    private fun itemSeeds(item: Item): List<Seed> = buildList {
        item.textLanguage?.takeIf { it.isNotBlank() }?.let { add(Seed(TextVariantKind.ITEM, item.id, it, item.title, null)) }
        val original = item.originalLanguage?.takeIf { it.isNotBlank() }
        val originalTitle = item.originalTitle
        if (original != null && originalTitle != null) add(Seed(TextVariantKind.ITEM, item.id, original, originalTitle, null))
    }

    private fun detailSeeds(detail: Detail): List<Seed> = buildList {
        val item = detail.item
        item.textLanguage?.takeIf { it.isNotBlank() }?.let { add(Seed(TextVariantKind.ITEM, item.id, it, item.title, detail.description)) }
        val original = item.originalLanguage?.takeIf { it.isNotBlank() }
        if (original != null && (item.originalTitle != null || detail.originalDescription != null)) {
            add(Seed(TextVariantKind.ITEM, item.id, original, item.originalTitle, detail.originalDescription))
        }
        for (related in detail.related) addAll(itemSeeds(related))
    }

    // why: seeding from a list item has no description, so an existing cached description is kept rather than nulled (ADR 0026)
    private suspend fun seedPage(source: String, seeds: List<Seed>) {
        if (seeds.isEmpty()) return
        runCatchingExceptions {
            db.useWriterConnection { tx ->
                tx.immediateTransaction {
                    val now = clock()
                    val pending = LinkedHashMap<Triple<TextVariantKind, String, String>, TextVariant>()
                    for (seed in seeds) {
                        val key = Triple(seed.kind, seed.itemId, seed.language)
                        val existing = pending[key] ?: variants.get(source, seed.kind, seed.itemId, seed.language)
                        val keptTitle = seed.title ?: existing?.title
                        if (keptTitle != null) {
                            val keptDescription = seed.description ?: existing?.description
                            pending[key] = TextVariant(source, seed.itemId, seed.language, keptTitle, keptDescription, now, seed.kind)
                        }
                    }
                    if (pending.isNotEmpty()) variants.upsertAll(pending.values.toList())
                }
            }
        }.onFailure { e ->
            // why: a cache seed must not fail or reroute the source call; the error log keeps the cause for the user to export
            CrashReports.error("source-cache", e)
        }
    }

    private suspend fun windowMillis(window: CacheWindow): Long = when (window) {
        CacheWindow.HEADERS -> prefs.prefValue(ReuseHeadersPref).minutes
        CacheWindow.PAGES -> prefs.prefValue(ReusePagesPref).minutes
    } * 60_000
}
