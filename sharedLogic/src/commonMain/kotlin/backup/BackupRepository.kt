package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.room.deferredTransaction
import androidx.room.immediateTransaction
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.row
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.compareRepos
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.groupModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.rule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.ImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.finishedEntries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.flattenWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.homeKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.movedTo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Backup, restore and imports (docs/backup.md): a Tyba backup written and read by section, the auto-backup into a folder, subscription files
 * (OPML, Takeout, NewPipe, FreeTube) and a Mihon library merged into the tracked works.
 */
public interface BackupRepository {
    /**
     * The [sections] of the library as a gzip backup (ADR 0008), encrypted with [password] when one is given (ADR 0008). Secrets need a password.
     * Throws [BackupRejected] when it is larger than a restore accepts (512 MB of JSON).
     */
    public suspend fun export(sections: Set<BackupSection> = DEFAULT_BACKUP_SECTIONS, password: String? = null): ByteArray

    /**
     * Writes a backup of the auto-backup sections into [folder] when one is set and the interval has passed, then deletes the copies beyond
     * [AutoBackupKeepPref]. Returns whether it wrote. A failed attempt is logged and waits one interval; it leaves the last-backup time and every old copy alone; a failed prune does not undo the backup.
     */
    public suspend fun autoBackupIfDue(folder: AutoBackupFolder): Boolean

    /**
     * Reads and checks [bytes], decrypting them with [password] when [isEncryptedBackup], and compares its repos with the pinned ones. Writes nothing.
     * Throws [BackupRejected], for a wrong or missing password too.
     */
    public suspend fun previewRestore(bytes: ByteArray, password: String? = null): RestorePreview

    /** [previewRestore] then [restore] with the default picks (tests, scripts). */
    public suspend fun restore(bytes: ByteArray, mode: RestoreMode = RestoreMode.MERGE): RestoreResult

    /**
     * Restores the [sections] the file holds, by [mode] (ADR 0008): a table the file lacks is not touched, but for the sources of works and
     * their placed entries, which a replace empties; a table it has is merged or replaced by its own rule. Repos: only the [trusted] ones are added (a different key replaces the pinned one). Grants: only those an installed
     * extension accepts, or that wait for an extension not installed yet. Extensions are then installed again from their trusted repos, and their
     * stored values follow. Downloads are merged; one without its file is MISSING. A subscription keeps its last refresh, and its local upload gap,
     * description and tags when the backup lacks them (docs/backup.md). Nothing is touched if the backup is invalid, a write fails or the caller is
     * cancelled before all of it is written.
     */
    public suspend fun restore(
        preview: RestorePreview,
        trusted: Set<String> = preview.repos.filter { it.trustedByDefault }.map { it.url }.toSet(),
        sections: Set<BackupSection> = preview.sections,
        mode: RestoreMode = RestoreMode.MERGE,
    ): RestoreResult

    public suspend fun importTakeout(csv: String): ImportResult

    public suspend fun importFreeTube(text: String): ImportResult

    public suspend fun importNewPipe(bytes: ByteArray): ImportResult

    public suspend fun importOpml(xml: String): ImportResult

    /** The subscriptions as OPML, with the groups as folders; only those of [group] when one is given. */
    public suspend fun exportOpml(group: Long? = null): String

    /** The YouTube channels among the subscriptions, or among those of [group], as the `subscriptions.csv` of YouTube Takeout. */
    public suspend fun exportYouTubeCsv(group: Long? = null): SubscriptionsExport

    /** The YouTube channels among the subscriptions, or among those of [group], as NewPipe's subscription file. */
    public suspend fun exportNewPipeJson(group: Long? = null): SubscriptionsExport

    /**
     * Opens a file the user picked, whatever its kind: a Mihon backup by its name (.tachibk, .proto.gz) or content, an encrypted Tyba backup by its header,
     * a Tyba backup by its gzip header, else a subscription export ([importFile]). A file of a known kind that does not read is
     * [ImportOutcome.Rejected]. Writes nothing except for an imported subscription file.
     */
    public suspend fun openFile(name: String, bytes: ByteArray): ImportOutcome

    /**
     * Imports the subscriptions and groups of another app's file at once, told by its content and then by [name]'s extension;
     * [ImportOutcome.Imported] or [ImportOutcome.Unknown]. [ForeignImports] asks first, and imports the other kinds too.
     */
    public suspend fun importFile(name: String, bytes: ByteArray): ImportOutcome

    /** Reads [bytes] as a Mihon backup and writes nothing; throws [BackupRejected] when it is not one. */
    public suspend fun previewMihon(bytes: ByteArray): MihonPreview

    /** Each source's match: by the host of its base URL in [hosts], else by name, else null. */
    public suspend fun matchMihonSources(preview: MihonPreview, hosts: SourceHosts?): Map<Long, SourcePick?>

    /** Merges the library of [preview] into the tracked works as [mapping] says, without loading any chapter list (docs/backup.md). */
    public suspend fun importMihon(preview: MihonPreview, mapping: MihonMapping): MihonImportResult

    /**
     * The saved comics as a Mihon backup (docs/backup.md), those of each status in the category that [listNames] names. The content gate leaves
     * none out of the file; one that did not fit it is told of as the gate shows it now.
     */
    public suspend fun exportMihon(listNames: Map<TrackStatus, String>): MihonExport

    /**
     * The saved manga when [comics], else the anime, as a MyAnimeList XML list (docs/backup.md). The content gate leaves none out of the
     * file; one that did not fit it is told of as the gate shows it now.
     */
    public suspend fun exportMal(comics: Boolean): MalExport
}

/**
 * Backup and restore over the tables, with what is not a backup row from its own owner: the prefs, the clock, the extensions a Mihon import calls,
 * the playlists a restore recreates and the subscriptions an import adds. Koin builds it in `repositoryModule`.
 */
internal class RoomBackupRepository(
    private val db: TybaDatabase,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    private val prefs: PrefStore,
    private val sourceCalls: SourceCalls,
    private val playlists: PlaylistRepository,
    private val subscriptions: SubscriptionRepository,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher]. */
    private val defaultDispatcher: CoroutineDispatcher,
    /** The extensions a restore installs again. */
    extensions: ExtensionRepository,
    lockCheck: LockCheck,
    private val copies: Copies,
    /** What a subscription file goes through. */
    private val imports: ForeignImports,
    /** The age ratings known of the saved works, and what the gate does with them. */
    private val tracking: TrackingRepository,
    private val gatekeeper: ContentGatekeeper,
) : BackupRepository {
    private val tables = BackupStores(db, prefs, extensions, lockCheck)

    override suspend fun export(sections: Set<BackupSection>, password: String?): ByteArray = export(sections, password, DEFAULT_KDF)

    /** [export] with the key derivation [kdf] in place of [DEFAULT_KDF], so a test can use a cheap one. */
    internal suspend fun export(sections: Set<BackupSection>, password: String?, kdf: KdfParams): ByteArray {
        require(password == null || password.length >= BACKUP_PASSWORD_MIN) { "a backup password has at least $BACKUP_PASSWORD_MIN characters" }
        require(BackupSection.SECRETS !in sections || password != null) { "secrets go only in an encrypted backup" }
        return withContext(defaultDispatcher) {
            val gzip = write(sections)
            if (password == null) gzip else encryptBackup(gzip, password, kdf)
        }
    }

    // why: one read transaction, so a sync batch between the table reads cannot break the cross-references or mix states
    private suspend fun write(sections: Set<BackupSection>): ByteArray {
        val caller = currentCoroutineContext()
        val picked = BackupTables.all.filter { it.section in sections }
        return db.useReaderConnection { tx ->
            tx.deferredTransaction {
                val run = ExportRun()
                writeBackup(clock(), sections, picked, caller = caller) { table, out -> table.export(tables, run, out) }
            }
        }
    }

    override suspend fun autoBackupIfDue(folder: AutoBackupFolder): Boolean {
        if (prefs.prefValue(AutoBackupFolderPref) == null) return false
        val interval = prefs.prefValue(AutoBackupIntervalPref).millis
        val recent = listOf(AutoBackupLastPref, AutoBackupTriedPref).mapNotNull { prefs.prefValue(it)?.toLongOrNull() }.maxOrNull()
        if (recent != null && clock() - recent < interval) return false
        runCatchingContained {
            folder.write(backupFileName(clock()), export(prefs.prefValue(AutoBackupSectionsPref) - BackupSection.SECRETS))
        }.onFailure { e ->
            // why: scheduled, so a failed try is recorded for an Error too (an out of memory while it exports): left out, a backup that always fails would end every launch. The failure then leaves for the worker to report
            prefs.set(AutoBackupTriedPref, clock().toString())
            CrashReports.error("autobackup", e)
            throw e
        }
        prefs.set(AutoBackupLastPref, clock().toString())
        // why: pruning comes after the write so a failed write never costs an old copy
        // why: scheduled, one pass per launch; the folder is the user's (a removed drive, a revoked grant), so whatever its provider throws leaves the old copies where they are; an Error leaves for the worker, as the write's does
        runCatchingExceptions {
            backupsToPrune(folder.list(), prefs.prefValue(AutoBackupKeepPref)).forEach { name -> runCatchingExceptions { folder.delete(name) } }
        }
        return true
    }

    override suspend fun previewRestore(bytes: ByteArray, password: String?): RestorePreview = withContext(defaultDispatcher) { openBackup(bytes, password) }.let { RestorePreview(it, compareRepos(db, it.repos)) }

    override suspend fun restore(bytes: ByteArray, mode: RestoreMode): RestoreResult = restore(previewRestore(bytes), mode = mode)

    override suspend fun restore(preview: RestorePreview, trusted: Set<String>, sections: Set<BackupSection>, mode: RestoreMode): RestoreResult {
        val b = preview.backup
        val pick = sections intersect b.sections
        val replace = mode == RestoreMode.REPLACE
        val run = RestoreRun(b.createdAtMillis, trusted)
        val todo = b.tables.filter { it.section in pick }
        // why: the file is decoded again inside the transaction, as its rows are written; the preview has already read all of it, so only this device can fail now, and then nothing stays
        withContext(defaultDispatcher) {
            val caller = currentCoroutineContext()
            db.useWriterConnection { tx ->
                tx.immediateTransaction {
                    val titles = BackupSection.TITLES in pick
                    // why: a paired device keeps the later home of a source, so with the times of the file the homes replaced here would come back from it
                    val homesAt = if (replace && titles) maxOf(clock(), (db.workSources().lastHomeAt() ?: 0) + 1) else null
                    if (replace) BackupTables.all.filter { it.section in pick && it !in b.tables }.forEach { it.replaceAbsent?.invoke(tables) }
                    b.read(todo.flatMap { it.readings }, caller) { reading, input -> reading.restore(tables, input, replace, run) }
                    // why: a source joined to one work here and to another in the backup would point at a home that is one no more
                    if (titles) flattenWorks(db)
                    homesAt?.let { db.workSources().setHomesAt(it) }
                    // why: Room would commit what a cancelled caller no longer waits for
                    caller.ensureActive()
                }
            }
        }
        // why: the works and the places of the backup say which entries of the feed are one
        if (BackupSection.TITLES in pick) copies.rematchRestored()
        playlists.ensureBuiltins()
        for (step in run.afterCommit) step()
        withContext(defaultDispatcher) {
            b.read(todo.flatMap { it.lastReadings }, currentCoroutineContext()) { reading, input -> reading.restore(tables, input, replace, run) }
        }
        return RestoreResult(run.droppedGrants, run.extensions, run.skippedSecrets)
    }

    override suspend fun importTakeout(csv: String): ImportResult = parseTakeout(csv).let { subscriptions.importAll(it.subs, it.groups, it.skipped) }

    override suspend fun importFreeTube(text: String): ImportResult = parseFreeTube(text).let { subscriptions.importAll(it.subs, it.groups, it.skipped) }

    override suspend fun importNewPipe(bytes: ByteArray): ImportResult {
        val zip = bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() && bytes[2] == 3.toByte() && bytes[3] == 4.toByte()
        return (if (zip) parseNewPipeZip(bytes) else parseNewPipeJson(bytes.decodeToString())).let { subscriptions.importAll(it.subs, it.groups, it.skipped) }
    }

    override suspend fun importOpml(xml: String): ImportResult = parseOpmlImport(xml).let { subscriptions.importAll(it.subs, it.groups, it.skipped) }

    override suspend fun exportOpml(group: Long?): String = groupModel(db).let { m -> writeOpml(m.of(group), m.groups.filter { group == null || it.id == group }, m::membersOf) }

    override suspend fun exportYouTubeCsv(group: Long?): SubscriptionsExport = youtubeCsv(groupModel(db).of(group))

    override suspend fun exportNewPipeJson(group: Long?): SubscriptionsExport = newPipeJson(groupModel(db).of(group))

    private fun GroupedSubscriptions.of(group: Long?): List<Subscription> = if (group == null) subscriptions else membersOf(group)

    override suspend fun exportMihon(listNames: Map<TrackStatus, String>): MihonExport {
        val known = prefs.prefValue(MihonSourcesPref)
        val visibility = workVisibility()
        return inOneRead { mihonExport(db, known, listNames, systemTimeZone(), visibility) }
    }

    override suspend fun exportMal(comics: Boolean): MalExport {
        val visibility = workVisibility()
        return inOneRead { malExport(db, comics, visibility) }
    }

    /** What the content gate does with a saved work now. */
    private suspend fun workVisibility(): (TrackedWork) -> ContentVisibility {
        val gate = gatekeeper.contentGateNow()
        val ratings = tracking.savedWorks().first().ratings
        return { work ->
            // why: as the collection does, a work nobody has a rating of is what its channel is
            val rating = ratings[SubKey(work.source, work.seriesId)] ?: gate.creatorRating(work.source, work.seriesId)
            gate.visibility(work.source, rating, work.seriesId, stored = true)
        }
    }

    // why: one read transaction, so a sync batch between the table reads cannot mix states
    private suspend fun <T> inOneRead(block: suspend () -> T): T = withContext(defaultDispatcher) { db.useReaderConnection { tx -> tx.deferredTransaction { block() } } }

    override suspend fun openFile(name: String, bytes: ByteArray): ImportOutcome = runCatchingExceptions {
        val works = withContext(defaultDispatcher) { readWorksBackup(name, bytes) }
        when {
            works != null -> ImportOutcome.Mihon(MihonPreview(works))

            isEncryptedBackup(bytes) -> ImportOutcome.Locked(this, bytes)

            // why: a Tyba backup is told by its content, since users rename it; Mihon's own gzip files were caught above.
            bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte() -> ImportOutcome.Restore(previewRestore(bytes))

            else -> importFile(name, bytes)
        }
    }.getOrElse { e ->
        ImportOutcome.Rejected(e.errorText())
    }

    override suspend fun importFile(name: String, bytes: ByteArray): ImportOutcome {
        val (app, library) = withContext(defaultDispatcher) { readForeignFile(name, bytes) } ?: return ImportOutcome.Unknown
        val report = imports.apply(ForeignPreview(app, library), setOf(ForeignKind.SUBSCRIPTIONS))
        val subs = report.counts[ForeignKind.SUBSCRIPTIONS] ?: KindCount()
        return ImportOutcome.Imported(ImportResult(subs.imported, subs.merged, report.groups, subs.skipped + report.unreadable))
    }

    override suspend fun previewMihon(bytes: ByteArray): MihonPreview = withContext(defaultDispatcher) { MihonPreview(decodeMihonBackup(bytes).toWorks()) }

    override suspend fun matchMihonSources(preview: MihonPreview, hosts: SourceHosts?): Map<Long, SourcePick?> {
        val exts = db.extensions().list().mapNotNull { e ->
            val m = runCatching { e.parsedManifest() }.getOrNull() ?: return@mapNotNull null
            ExtensionDomains(e.id, m.name, m.domains, m.sources.map { it.name })
        }
        return preview.sources.associate { s ->
            val byHost = (hosts?.baseUrls?.get(s.id) ?: preview.links[s.id])?.let { matchByHost(it, exts) }
            val pick = if (byHost != null) {
                SourcePick(byHost, SourceMatch.DOMAIN)
            } else {
                matchByName(s.name, exts)?.let { SourcePick(it, SourceMatch.NAME) }
            }
            s.id to pick
        }
    }

    override suspend fun importMihon(preview: MihonPreview, mapping: MihonMapping): MihonImportResult {
        val installed = db.extensions().list().associateBy { it.id }
        val sourceNames = preview.sources.associate { it.id to it.name }
        val zone = systemTimeZone()
        val notImported = mutableListOf<NotImported>()
        val resolved = mutableListOf<ResolvedWork>()
        for (work in preview.backup.works) {
            val m = work.entry
            val name = sourceNames[m.source] ?: "Source ${m.source}"
            val ext = mapping.sources[m.source]?.let { installed[it] }
            if (ext == null) {
                notImported += NotImported(m.displayTitle(), name, NotImportedReason.NO_SOURCE)
                continue
            }
            val domain = runCatching { ext.parsedManifest().domains.firstOrNull() }.getOrNull()
            val base = mapping.baseUrls[m.source] ?: domain?.let { "https://$it" }
            val link = if (base == null && !(m.url.startsWith("http://") || m.url.startsWith("https://"))) null else absoluteLink(base.orEmpty(), m.url)
            val id = if (link == null || "resolveUrl" !in ext.code) {
                null
            } else {
                // why: user-triggered (an import); a source that cannot resolve the link leaves the entry unmatched, whatever it throws
                runCatchingExceptions {
                    sourceCalls.callSourceOrNull(ext.id) { it.resolveUrl(link) }?.takeIf { it.kind == UrlKind.SERIES && it.id.isNotBlank() }?.id
                }.getOrNull()
            }
            if (id == null || link == null) {
                notImported += NotImported(m.displayTitle(), name, NotImportedReason.NOT_RECOGNISED)
                continue
            }
            resolved += ResolvedWork(ext.id, id, link, work)
        }

        val now = clock()
        var added = 0
        var merged = 0
        var pendingChapters = 0
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val written = mutableListOf<TrackedWork>()
                for (w in resolved) {
                    val m = w.work.entry
                    val chapters = w.work.chapters
                    val inCategories = preview.categories.filter { it.order in w.work.categories }
                    val status = inCategories.firstNotNullOfOrNull { (mapping.categories[it.order] as? CategoryTarget.Status)?.status }
                        ?: m.tracking.firstNotNullOfOrNull { trackerStatus(it.syncId, it.status) }
                        ?: if (chapters.any { it.read }) TrackStatus.CURRENT else TrackStatus.PLANNED
                    val tags = inCategories.mapNotNull { (mapping.categories[it.order] as? CategoryTarget.Tag)?.name?.trim()?.takeIf(String::isNotEmpty) }
                    val score = m.tracking.firstNotNullOfOrNull { trackerScore(it.syncId, it.score) }
                    val started = m.tracking.firstNotNullOfOrNull { trackerDate(it.startedReadingDate, zone) }
                    val finished = m.tracking.firstNotNullOfOrNull { trackerDate(it.finishedReadingDate, zone) }
                    val home = db.workSources().homeKey(w.source, w.seriesId)
                    val old = db.tracked().get(home.source, home.seriesId)
                    val row = if (old == null) {
                        added++
                        TrackedWork(
                            w.source, w.seriesId, w.work.type, m.displayTitle(), w.link, m.thumbnailUrl, status, score,
                            startedOn = started, finishedOn = finished, addedAtMillis = if (m.dateAdded > 0) m.dateAdded else now, updatedAtMillis = now,
                        ).let { new -> db.workSources().get(home.source, home.seriesId)?.let(new::movedTo) ?: new }.withTags(tags.distinct().sortedBy { it.lowercase() })
                    } else {
                        merged++
                        val next = old.withTags((old.tagList + tags).distinct().sortedBy { it.lowercase() })
                            .copy(score = old.score ?: score, startedOn = old.startedOn ?: started, finishedOn = old.finishedOn ?: finished)
                        if (next != old) next.copy(updatedAtMillis = now) else old
                    }
                    db.tracked().upsert(row)
                    written += row

                    val pending = chapters.filter { (it.read || it.lastPageRead > 0) && it.url.isNotBlank() }.map { c ->
                        PendingProgress(
                            w.source,
                            w.seriesId,
                            chapterPath(c.url),
                            c.chapterNumber.takeIf { it >= 0 }?.toDouble(),
                            c.name,
                            finished = c.read,
                            page = if (c.read) 0 else c.lastPageRead.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(),
                            addedAtMillis = now,
                        )
                    }
                    pendingChapters += db.pendingProgress().insertIgnore(pending).count { it != -1L }

                    val key = LocalKeys.tracked(home.source, home.seriesId)
                    for (t in m.tracking) {
                        val scheme = trackerScheme(t.syncId)
                        val remote = t.remoteId
                        if (scheme != null && remote != null && db.externalIds().get(key, scheme) == null) {
                            db.externalIds().put(ExternalId(key, scheme, remote, ExternalIdOrigin.USER, confirmed = true, updatedAtMillis = now))
                        }
                    }
                    // why: a record of another title than the one the work is linked to would be sent to that one
                    val atHome = home == WorkKey(w.source, w.seriesId)
                    val linked = db.externalIds().of(key).associate { it.scheme to it.id }
                    val records = m.tracking.filter { t -> atHome || linked[trackerService(t.syncId)].let { it == null || it == t.remoteId } }
                    db.trackerRecords().upsertAll(
                        records.map { t ->
                            TrackerRecord(
                                home.source, home.seriesId, trackerService(t.syncId), t.remoteId.orEmpty(), t.libraryId.takeIf { it > 0 }, t.title, t.trackingUrl,
                                t.status, t.score.takeIf { it.isFinite() }?.toDouble() ?: 0.0, t.lastChapterRead.toDouble(), t.totalChapters,
                                trackerDate(t.startedReadingDate, zone), trackerDate(t.finishedReadingDate, zone), now,
                            )
                        },
                    )
                }
                // why: one grouped count per source instead of a history scan per work
                val joined = db.workSources().links().map { WorkKey(it.homeSource, it.homeSeriesId) }.toSet()
                for (source in written.map { it.source }.distinct()) {
                    val counts = db.tracked().finishedEntriesBySeries(source).associate { it.seriesId to it.n }
                    for (row in written.filter { it.source == source }) {
                        val work = WorkKey(source, row.seriesId)
                        val progress = if (work in joined) finishedEntries(db, work) else counts[row.seriesId] ?: 0
                        if (progress != row.progress) db.tracked().upsert(row.copy(progress = progress))
                    }
                }
            }
        }

        // why: the ids of Kotatsu's sources are made here, so they name nothing in Mihon
        val learned = if (preview.app == ForeignApp.KOTATSU) emptyList() else mihonSourcesOf(resolved, sourceNames)
        if (learned.isNotEmpty()) prefs.set(MihonSourcesPref, prefs.prefValue(MihonSourcesPref).learned(learned))

        // why: only the rows are written; the next refresh round loads each followed series, so the import never waits on a source
        val followed = if (mapping.follow && resolved.isNotEmpty()) {
            subscriptions.importAll(
                resolved.map { w ->
                    Subscription(w.source, w.seriesId, w.work.entry.displayTitle(), url = w.link, avatar = w.work.entry.thumbnailUrl, kind = SubscriptionKind.SERIES)
                },
            ).added
        } else {
            0
        }
        return MihonImportResult(added, merged, followed, pendingChapters, notImported)
    }
}
