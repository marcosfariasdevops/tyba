package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SAVEPOINT_ROWS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.newRowId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.remotePlaylistId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkClaim
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.linkDomain
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.Progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toQueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.ImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.NewWaiting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.addWaiting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.waitingId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ExternalRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.recountImported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.saveImported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Imports of other apps' files (docs/backup.md): [open] says what a picked file is and what it holds, and [apply] merges the kinds the user
 * ticked. Every format goes through it, so a screen knows no format and a format ([ImportFormat]) no table.
 */
public interface ForeignImports {
    /**
     * Reads [bytes], a file of any kind called [name], and writes nothing. Its content says what it is; only content that no format knows
     * goes by the name's ending. Never throws for a bad file.
     */
    public suspend fun open(name: String, bytes: ByteArray): OpenedImport

    /**
     * Merges the [kinds] of [preview] into the library: what is there stays, so the same file twice changes nothing the second time. What the
     * installed extensions could not place is in [ForeignReport.skipped]; the same call brings it in once one that knows it is installed.
     */
    public suspend fun apply(preview: ForeignPreview, kinds: Set<ForeignKind> = preview.counts.keys): ForeignReport
}

/** An app or export service whose files are read; [label] is its own name, the same in every language. */
public enum class ForeignApp(public val label: String) {
    OPML("OPML"),
    TAKEOUT("YouTube Takeout"),
    NEWPIPE("NewPipe"),
    FREETUBE("FreeTube"),
    LIBRETUBE("LibreTube"),
    ANTENNAPOD("AntennaPod"),
    MIHON("Mihon"),
    ANIYOMI("Aniyomi"),
    KOTATSU("Kotatsu"),
}

/** What the user can tick in a preview. The groups of a file come with its subscriptions. */
public enum class ForeignKind(internal val targets: Set<UrlKind>) {
    SUBSCRIPTIONS(setOf(UrlKind.CREATOR, UrlKind.SERIES)),
    PLAYLISTS(setOf(UrlKind.ITEM)),
    HISTORY(setOf(UrlKind.ITEM)),
    PROGRESS(setOf(UrlKind.ITEM)),
    QUEUE(setOf(UrlKind.ITEM)),

    /** The series and films of the user's lists. */
    SERIES(emptySet()),

    /** The comics and books of the user's lists. */
    COMICS(emptySet()),
}

/** What a picked file turned out to be, from [ForeignImports.open]. */
public sealed interface OpenedImport {
    /** Another app's file, read and waiting for the user's picks. */
    public data class Ready(val preview: ForeignPreview) : OpenedImport

    /** A backup of Mihon, Aniyomi or Kotatsu, whose works have a mapping step of their own ([BackupRepository.importMihon]). */
    public data class Mihon(val preview: MihonPreview) : OpenedImport

    /** A backup of this app: [BackupRepository.openFile] restores it. */
    public data object OwnBackup : OpenedImport

    /** A file of a known kind that could not be read; [reason] is shown to the user. */
    public data class Rejected(val reason: String) : OpenedImport

    /** Not a file of an app this one reads. */
    public data object Unknown : OpenedImport
}

/** A site that no installed extension serves, and how many [entries] of a file wait for one that does. */
public data class NeededSource(val host: String, val entries: Int)

/** A read file of [app], waiting for the user's picks; nothing is written. */
public class ForeignPreview internal constructor(public val app: ForeignApp, internal val library: ForeignLibrary, unserved: Set<String> = emptySet()) {
    /** How many entries of each kind the file has: channels, playlist items and bookmarked playlists, or items watched or queued. A kind it has nothing of is left out. */
    public val counts: Map<ForeignKind, Int> = ForeignKind.entries.associateWith { library.entries(it).size }.filterValues { it > 0 }

    /** How many groups come with the subscriptions. */
    public val groups: Int = library.groups.size

    /** How many playlists hold the entries of [ForeignKind.PLAYLISTS]. */
    public val playlists: Int = library.playlists.size + library.bookmarks.size

    /** Rows of the file with nothing to go by; no extension changes that. */
    public val unreadable: Int = library.unreadable

    private val waiting: Map<ForeignKind, List<String>> = (counts.keys - WORK_KINDS).associateWith { kind ->
        library.entries(kind).filter { it.link.claim == null }.mapNotNull { linkDomain(it.link.url) }.filter { it in unserved }
    }

    /** The sites of [kinds] that no extension installed when the file was opened serves, the one with most entries first. */
    public fun needs(kinds: Set<ForeignKind> = counts.keys): List<NeededSource> = neededSources(kinds.flatMap { waiting[it].orEmpty() })
}

/**
 * How the entries of one kind ended: [imported] are new here, [merged] were here already, [skipped] are in [ForeignReport.skipped] and [toLink]
 * are new in Library › To link.
 */
public data class KindCount(val imported: Int = 0, val merged: Int = 0, val skipped: Int = 0, val toLink: Int = 0)

/** Why an entry was not imported. */
public enum class SkipReason {
    /** No installed extension serves its site ([ForeignReport.needs]). */
    NO_SOURCE,

    /** An installed extension serves its site but does not know the link. */
    NOT_RECOGNISED,

    /** The extension failed on the link; another try may work. */
    FAILED,

    /** The user has the item in the opposite of Liked and Disliked, which stays. */
    KEPT_HERE,
}

/** An entry that was not imported, by its [title] and [url] in the other app. */
public data class SkippedImport(val kind: ForeignKind, val title: String, val url: String, val reason: SkipReason)

/**
 * What an import did. [counts]: for each imported kind, adding up to its count in the preview. [playlists] and [groups]: how many were made or
 * added to. [unreadable]: as in the preview.
 */
public data class ForeignReport(
    val counts: Map<ForeignKind, KindCount>,
    val playlists: Int,
    val groups: Int,
    val skipped: List<SkippedImport>,
    val unreadable: Int,
) {
    /** The sites that need an extension before [skipped] can come in, the one with most entries first. */
    val needs: List<NeededSource> get() = neededSources(skipped.filter { it.reason == SkipReason.NO_SOURCE }.mapNotNull { linkDomain(it.url) })

    /** How many works wait for a source now. */
    val toLink: Int get() = counts.values.sumOf { it.toLink }
}

private fun neededSources(hosts: List<String>): List<NeededSource> = hosts.groupingBy { it }.eachCount().map { (host, n) -> NeededSource(host, n) }.sortedByDescending { it.entries }

/** [ForeignImports] over the tables, with the subscriptions and built-in playlists from their own repositories. Koin builds it in `repositoryModule`. */
internal class RoomForeignImports(
    private val db: TybaDatabase,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    sourceCalls: SourceCalls,
    private val playlists: PlaylistRepository,
    private val subscriptions: SubscriptionRepository,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher]. */
    private val defaultDispatcher: CoroutineDispatcher,
) : ForeignImports {
    private val mapper = LinkMapper(db.extensions(), sourceCalls)

    // why: user-triggered; a file is untrusted, so whatever reading it throws is a refusal the user is told
    override suspend fun open(name: String, bytes: ByteArray): OpenedImport = runCatchingExceptions {
        withContext(defaultDispatcher) {
            if (isEncryptedBackup(bytes) || looksLikeTybaBackup(bytes)) return@withContext OpenedImport.OwnBackup
            readWorksBackup(name, bytes)?.let { return@withContext OpenedImport.Mihon(MihonPreview(it)) }
            readForeignFile(name, bytes)?.let { (app, library) -> OpenedImport.Ready(ForeignPreview(app, library, mapper.unservedHosts(library.links(ForeignKind.entries.toSet())))) } ?: OpenedImport.Unknown
        }
    }.getOrElse { e -> OpenedImport.Rejected(e.errorText()) }

    override suspend fun apply(preview: ForeignPreview, kinds: Set<ForeignKind>): ForeignReport = withContext(defaultDispatcher) {
        val library = preview.library
        val picked = preview.counts.keys intersect kinds
        val links = mapper.map(library.links(picked))
        val skipped = (picked - WORK_KINDS).flatMapTo(mutableListOf<SkippedImport>()) { kind ->
            library.entries(kind).filter { links.claim(it.link, it.targets) == null }.map { SkippedImport(kind, it.title, it.link.url, links.reason(it.link)) }
        }
        val caller = currentCoroutineContext()
        val merge = ForeignMerge(db, links, clock())
        if (ForeignKind.PLAYLISTS in picked) playlists.ensureBuiltins()
        // why: one transaction, so a cancelled or failed import leaves no half of a playlist or a history behind
        if (picked.any { it != ForeignKind.SUBSCRIPTIONS }) {
            db.useWriterConnection { tx ->
                tx.immediateTransaction {
                    if (ForeignKind.PLAYLISTS in picked) {
                        skipped += merge.playlists(library.playlists, preview.app.label)
                        merge.bookmarks(library.bookmarks)
                    }
                    if (ForeignKind.QUEUE in picked) merge.queue(library.queue)
                    for (kind in picked intersect WORK_KINDS) merge.works(kind, library.works(kind), preview.app.label)
                    merge.history(library, watches = ForeignKind.HISTORY in picked, progress = ForeignKind.PROGRESS in picked)
                    // why: Room would commit what a cancelled caller no longer waits for
                    caller.ensureActive()
                }
            }
        }
        // why: after it, since the follows start a refresh of the feed
        val followed = if (ForeignKind.SUBSCRIPTIONS in picked) subscribe(library, links, merge) else null
        val left = skipped.groupingBy { it.kind }.eachCount()
        ForeignReport(
            counts = picked.associateWith { kind -> (merge.counts[kind] ?: KindCount()).copy(skipped = left[kind] ?: 0) },
            playlists = merge.playlistsTouched,
            groups = followed?.groups ?: 0,
            skipped = skipped,
            unreadable = preview.unreadable,
        )
    }

    private suspend fun subscribe(library: ForeignLibrary, links: MappedLinks, merge: ForeignMerge): ImportResult {
        fun claimOf(link: ForeignLink) = links.claim(link, ForeignKind.SUBSCRIPTIONS.targets)
        val subs = library.subscriptions.mapNotNull { c ->
            claimOf(c.link)?.let { claim ->
                val id = claim.target.id
                val kind = if (claim.target.kind == UrlKind.SERIES) SubscriptionKind.SERIES else SubscriptionKind.CHANNEL
                Subscription(claim.source, id, c.name.ifBlank { id }, url = c.page, avatar = c.avatar, kind = kind)
            }
        }
        val groups = library.groups.map { g -> g.name to g.members.mapNotNull { m -> claimOf(m)?.let { SubKey(it.source, it.target.id) } } }
        return subscriptions.importAll(subs, groups).also { merge.counts[ForeignKind.SUBSCRIPTIONS] = KindCount(it.added, subs.size - it.added) }
    }
}

/** The writes of one import, inside the caller's transaction, and their [counts]. */
private class ForeignMerge(private val db: TybaDatabase, private val links: MappedLinks, private val now: Long) {
    val counts: MutableMap<ForeignKind, KindCount> = mutableMapOf()
    var playlistsTouched: Int = 0
        private set

    private fun itemOf(item: ForeignItem): PlayItem? = links.claim(item.link, setOf(UrlKind.ITEM))?.let { claim ->
        PlayItem(
            claim.source, claim.target.id, item.type, item.title.ifBlank { item.link.url }, item.link.url,
            creatorId = item.creator?.let { creatorOf(it, claim) }, creatorName = item.creator?.name, thumbnail = item.thumbnail, durationSeconds = item.durationSeconds,
        )
    }

    // why: a channel of another source than the item's could not be opened from it
    private fun creatorOf(channel: ForeignChannel, item: LinkClaim): String? = links.claim(channel.link, setOf(UrlKind.CREATOR))?.takeIf { it.source == item.source }?.target?.id

    /** Adds to each list the items it lacks, at its end; a list the app does not have is made, unless nothing of it could be placed. Returns what stayed out. */
    suspend fun playlists(lists: List<ForeignPlaylist>, unnamed: String): List<SkippedImport> {
        val own = db.playlists().list()
        val builtins = own.filter { it.builtin != null }.associate { it.builtin to it.id }
        // why: a synced playlist is read-only and a smart one fills from its rules; of two with one name the older gets the items
        val named = own.filter { it.builtin == null && !it.synced && !it.smart }.asReversed().associateTo(mutableMapOf()) { listKey(it.name) to it.id }
        val kept = mutableListOf<SkippedImport>()
        var imported = 0
        var merged = 0
        lists.forEachIndexed { i, list ->
            val placed = list.items.mapNotNull { listed -> itemOf(listed.item)?.let { it to listed.addedAtMillis } }
            if (placed.isEmpty()) return@forEachIndexed
            val opposite = list.builtin?.opposite?.let { builtins[it] }?.let { among(it, placed.map { (item, _) -> item }) }.orEmpty()
            val (blocked, wanted) = placed.partition { (item, _) -> item.key in opposite }
            blocked.mapTo(kept) { (item, _) -> SkippedImport(ForeignKind.PLAYLISTS, item.title, item.url, SkipReason.KEPT_HERE) }
            if (wanted.isEmpty()) return@forEachIndexed
            val name = list.name.trim().ifEmpty { unnamed }
            // why: one millisecond apart, so the lists stay in the order of the file
            val id = list.builtin?.let { builtins[it] } ?: named.getOrPut(listKey(name)) { db.playlists().insert(Playlist(name = name, createdAtMillis = now + i)) }
            val here = among(id, wanted.map { (item, _) -> item })
            val fresh = wanted.filter { (item, _) -> item.key !in here }.distinctBy { (item, _) -> item.key }
            val start = (db.playlists().maxPosition(id) ?: -1) + 1
            fresh.mapIndexed { at, (item, addedAt) -> item.toPlaylistEntry(id, start + at, addedAt ?: now) }.chunked(SAVEPOINT_ROWS).forEach { db.playlists().insertEntries(it) }
            imported += fresh.size
            merged += wanted.size - fresh.size
            if (fresh.isNotEmpty()) playlistsTouched++
        }
        counts[ForeignKind.PLAYLISTS] = KindCount(imported, merged)
        return kept
    }

    /** Saves each playlist the user does not have as one that follows its source; the next round of [PlaylistRepository.runPlaylistSync] loads its items. */
    suspend fun bookmarks(bookmarks: List<ForeignBookmark>) {
        val placed = bookmarks.mapNotNull { b -> links.claim(b.link, BOOKMARK_TARGETS)?.let { b.name to it } }
        var imported = 0
        for ((name, claim) in placed) {
            val id = claim.target.id
            if (db.playlists().byRemote(claim.source, id) != null) continue
            db.playlists().insert(Playlist(id = remotePlaylistId(claim.source, id), name = name, createdAtMillis = now, remoteSource = claim.source, remoteId = id))
            imported++
        }
        playlistsTouched += imported
        val items = counts[ForeignKind.PLAYLISTS] ?: KindCount()
        counts[ForeignKind.PLAYLISTS] = KindCount(items.imported + imported, items.merged + placed.size - imported)
    }

    /** Puts the [items] the queue lacks at its end; what plays now stays. */
    suspend fun queue(items: List<ForeignItem>) {
        val placed = items.mapNotNull { itemOf(it) }
        val here = db.queue().keys().toSet()
        val fresh = placed.filter { it.key !in here }.distinctBy { it.key }
        val start = (db.queue().maxPosition() ?: -1) + 1
        fresh.forEachIndexed { i, item -> db.queue().insert(item.toQueueEntry(start + i).copy(id = newRowId())) }
        counts[ForeignKind.QUEUE] = KindCount(fresh.size, placed.size - fresh.size)
    }

    /** Fills in the saved works that have an id of one of [works], and puts the others on the list of works without a source. */
    suspend fun works(kind: ForeignKind, works: List<ForeignWork>, app: String) {
        val here = db.externalIds().listTracked().groupBy { it.localKey }
        // why: MyAnimeList numbers anime and manga apart, so one id can be of both
        val saved = db.tracked().works().filter { it.type.readable == (kind == ForeignKind.COMICS) }
            .flatMap { row -> here[LocalKeys.tracked(row.source, row.seriesId)].orEmpty().map { ExternalRef(it.scheme, it.id) to WorkKey(row.source, row.seriesId) } }.toMap()
        val (known, unknown) = works.map { w -> w to w.work.ids.firstNotNullOfOrNull { (scheme, id) -> saved[ExternalRef(scheme, id)] } }.partition { (_, home) -> home != null }
        recountImported(db, known.mapNotNull { (w, home) -> home?.let { saveImported(db, it, w.work, now).row } })
        val added = addWaiting(db, unknown.map { (w, _) -> NewWaiting(waitingId(app, kind.name, w.ref), app, w.link) { w.work } }, now)
        counts[kind] = KindCount(merged = works.size - added, toLink = added)
    }

    private suspend fun among(playlistId: Long, items: List<PlayItem>): Set<ItemKey> = items.groupBy({ it.source }, { it.itemId }).flatMap { (source, ids) ->
        ids.distinct().chunked(SAVEPOINT_ROWS).flatMap { db.playlists().among(playlistId, source, it) }
    }.toSet()

    /** Joins the [watches] and the [progress] of [library] into the history, one row an item, as [withProgress] and [withWatch] say. */
    suspend fun history(library: ForeignLibrary, watches: Boolean, progress: Boolean) {
        val places = if (progress) library.progress.mapNotNull { p -> itemOf(p.item)?.let { it to p } } else emptyList()
        val opened = if (watches) library.history.mapNotNull { w -> itemOf(w.item)?.let { it to w.atMillis } } else emptyList()
        val keys = places.map { (item, _) -> item.key } + opened.map { (item, _) -> item.key }
        val before = keys.groupBy({ it.source }, { it.itemId }).flatMap { (source, ids) ->
            ids.distinct().chunked(SAVEPOINT_ROWS).flatMap { db.history().among(source, it) }
        }.associateBy { ItemKey(it.source, it.itemId) }
        val rows = LinkedHashMap(before)
        val lastOpened = library.history.associate { it.item.link.identity to it.atMillis }
        // why: the places first, since a place counts by its time against the row that was here, which a watch would move
        for ((item, p) in places) rows[item.key] = withProgress(rows[item.key], item, p, p.atMillis ?: lastOpened[p.item.link.identity], now)
        for ((item, at) in opened) if (at != null) rows[item.key] = withWatch(rows[item.key], item, at)
        // why: without a time there is only the order of the file, so what is new here takes it and what was here keeps its time
        opened.filter { (item, at) -> at == null && item.key !in before }.distinctBy { (item, _) -> item.key }
            .forEachIndexed { i, (item, _) -> rows[item.key] = (rows[item.key] ?: item.openedAt(now)).copy(lastWatchedAtMillis = now - i) }
        // why: a place with neither a time nor an order says nothing about when, so it must not come before what does, here or in the file
        val placed = opened.mapTo(HashSet()) { (item, _) -> item.key }
        val undated = places.filter { (item, p) -> p.atMillis == null && lastOpened[p.item.link.identity] == null && item.key !in before && item.key !in placed }.map { (item, _) -> item.key }.distinct()
        if (undated.isNotEmpty()) {
            val oldest = minOf(db.history().oldest() ?: now, (rows - undated.toSet()).values.minOfOrNull { it.lastWatchedAtMillis } ?: now)
            undated.forEachIndexed { i, key -> rows[key] = rows.getValue(key).copy(lastWatchedAtMillis = (oldest - 1 - i).coerceAtLeast(0)) }
        }
        rows.filter { (key, row) -> row != before[key] }.values.chunked(SAVEPOINT_ROWS).forEach { db.history().insertAll(it) }
        if (progress) counts[ForeignKind.PROGRESS] = tally(places.map { (item, _) -> item.key }) { before[it]?.hasPlace == true }
        if (watches) counts[ForeignKind.HISTORY] = tally(opened.map { (item, _) -> item.key }) { it in before }
    }

    private fun tally(keys: List<ItemKey>, here: (ItemKey) -> Boolean): KindCount = keys.distinct().count { !here(it) }.let { KindCount(it, keys.size - it) }
}

private val PlayItem.key: ItemKey get() = ItemKey(source, itemId)

private fun listKey(name: String): String = name.trim().lowercase()

private val BuiltinPlaylist.opposite: BuiltinPlaylist?
    get() = when (this) {
        BuiltinPlaylist.LIKED -> BuiltinPlaylist.DISLIKED
        BuiltinPlaylist.DISLIKED -> BuiltinPlaylist.LIKED
        BuiltinPlaylist.WATCH_LATER -> null
    }

/** Whether the row says more than that the item was opened. */
private val HistoryEntry.hasPlace: Boolean get() = finished || positionMillis > 0 || partId != null

// why: no device, so an import does not read as what this one played last (docs/sync.md)
private fun PlayItem.openedAt(atMillis: Long): HistoryEntry = HistoryEntry(
    source, itemId, type, title, url, creatorId, creatorName, thumbnail,
    durationMillis = durationSeconds?.let { it * 1000 }, lastWatchedAtMillis = atMillis,
)

/**
 * [local], the row of [item] here if any, with the place [place] has for it: a place from a later time than the row's wins, and one from an
 * earlier or unknown time ([atMillis] null) only fills a row that has none. A place at the start says nothing, so it never replaces one. An
 * item watched in parts keeps its row.
 */
internal fun withProgress(local: HistoryEntry?, item: PlayItem, place: ForeignProgress, atMillis: Long?, now: Long): HistoryEntry {
    val row = local ?: item.openedAt(atMillis ?: now)
    val later = atMillis != null && atMillis > row.lastWatchedAtMillis
    val duration = place.durationMillis ?: row.durationMillis
    val finished = place.finished ?: Progress.reached(row.type, place.positionMillis, duration)
    if (row.partId != null || (row.hasPlace && (!later || (place.positionMillis <= 0 && !finished)))) return row
    return row.copy(
        positionMillis = place.positionMillis,
        durationMillis = duration,
        finished = finished,
        lastWatchedAtMillis = maxOf(row.lastWatchedAtMillis, atMillis ?: row.lastWatchedAtMillis),
        deviceId = row.deviceId.takeUnless { later },
        deviceName = row.deviceName.takeUnless { later },
    )
}

/** [local], the row of [item] here if any, last opened at [atMillis] when that is later; the place in it stays. */
internal fun withWatch(local: HistoryEntry?, item: PlayItem, atMillis: Long): HistoryEntry = when {
    local == null -> item.openedAt(atMillis)
    atMillis > local.lastWatchedAtMillis -> local.copy(lastWatchedAtMillis = atMillis, deviceId = null, deviceName = null)
    else -> local
}
