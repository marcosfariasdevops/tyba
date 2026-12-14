package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.room.deferredTransaction
import androidx.room.immediateTransaction
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.compareRepos
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.groupModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoBackupFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoBackupFolderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoBackupIntervalPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoBackupKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoBackupLastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoBackupSectionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoBackupTriedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BACKUP_PASSWORD_MIN
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BACKUP_VERSION
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Backup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupTables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CategoryTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DEFAULT_BACKUP_SECTIONS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DEFAULT_KDF
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExportRun
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExtensionDomains
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ImportOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.KdfParams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MihonImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MihonMapping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MihonPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NotImported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NotImportedReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ResolvedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RestorePreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RestoreResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RestoreRun
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceHosts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourcePick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.absoluteLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.backupFileName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.backupsToPrune
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.chapterPath
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.decode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.decodeMihonBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.displayTitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.encodeBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.encryptBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.exported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.isEncryptedBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.isMihonBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.matchByHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.matchByName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.normalizeFeedUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.opmlKeyOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseFreeTube
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseNewPipeJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseNewPipeZip
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseOpml
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseTakeout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.read
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.row
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.rule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.trackerDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.trackerScheme
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.trackerScore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.trackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.trackerStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.withTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.writeOpml
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.ImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone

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
     * Restores the [sections] the file holds, by [mode] (ADR 0008): a table the file lacks is not touched; a table it has is merged or
     * replaced by its own rule. Repos: only the [trusted] ones are added (a different key replaces the pinned one). Grants: only those an installed
     * extension accepts, or that wait for an extension not installed yet. Extensions are then installed again from their trusted repos, and their
     * stored values follow. Downloads are merged; one without its file is MISSING. A subscription keeps its last refresh, and its local upload gap,
     * description and tags when the backup lacks them (docs/backup.md). Nothing is touched if the backup is invalid.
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

    public suspend fun exportOpml(): String

    /**
     * Opens a file the user picked, whatever its kind: a Mihon backup by its name (.tachibk, .proto.gz), an encrypted Tyba backup by its header,
     * a Tyba backup by its gzip header, else a subscription export by its name ([importFile]). A file of a known kind that does not read is
     * [ImportOutcome.Rejected]. Writes nothing except for an imported subscription file.
     */
    public suspend fun openFile(name: String, bytes: ByteArray): ImportOutcome

    /**
     * Imports a subscription file, choosing the parser from [name]'s extension; [ImportOutcome.Imported] or [ImportOutcome.Unknown].
     * why: a .json is NewPipe when it carries "app_version", otherwise FreeTube.
     */
    public suspend fun importFile(name: String, bytes: ByteArray): ImportOutcome

    /** Reads [bytes] as a Mihon backup and writes nothing; throws [BackupRejected] when it is not one. */
    public suspend fun previewMihon(bytes: ByteArray): MihonPreview

    /** Each source's match: by the host of its base URL in [hosts], else by name, else null. */
    public suspend fun matchMihonSources(preview: MihonPreview, hosts: SourceHosts?): Map<Long, SourcePick?>

    /** Merges the library of [preview] into the tracked works as [mapping] says, without loading any chapter list (docs/backup.md). */
    public suspend fun importMihon(preview: MihonPreview, mapping: MihonMapping): MihonImportResult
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
    // why: lazy, and the one Library left here: BackupTables exports and restores every domain's rows through the library's members, and the
    // library hands out this repository, until each table reaches its rows through its own repository (#951)
    tables: Lazy<Library>,
) : BackupRepository {
    private val tables: Library by tables

    override suspend fun export(sections: Set<BackupSection>, password: String?): ByteArray = export(sections, password, DEFAULT_KDF)

    /** [export] with the key derivation [kdf] in place of [DEFAULT_KDF], so a test can use a cheap one. */
    internal suspend fun export(sections: Set<BackupSection>, password: String?, kdf: KdfParams): ByteArray {
        require(password == null || password.length >= BACKUP_PASSWORD_MIN) { "a backup password has at least $BACKUP_PASSWORD_MIN characters" }
        require(BackupSection.SECRETS !in sections || password != null) { "secrets go only in an encrypted backup" }
        val gzip = encodeBackup(read(sections))
        return if (password == null) gzip else withContext(defaultDispatcher) { encryptBackup(gzip, password, kdf) }
    }

    // why: one read transaction, so a sync batch between the table reads cannot break the cross-references or mix states
    private suspend fun read(sections: Set<BackupSection>): Backup = db.useReaderConnection { tx ->
        tx.deferredTransaction {
            val run = ExportRun()
            Backup(BACKUP_VERSION, clock(), sections, BackupTables.all.filter { it.section in sections }.associate { it.name to it.exported(tables, run) })
        }
    }

    override suspend fun autoBackupIfDue(folder: AutoBackupFolder): Boolean {
        if (prefs.prefValue(AutoBackupFolderPref) == null) return false
        val interval = prefs.prefValue(AutoBackupIntervalPref).millis
        val recent = listOf(AutoBackupLastPref, AutoBackupTriedPref).mapNotNull { prefs.prefValue(it)?.toLongOrNull() }.maxOrNull()
        if (recent != null && clock() - recent < interval) return false
        try {
            folder.write(backupFileName(clock()), export(prefs.prefValue(AutoBackupSectionsPref) - BackupSection.SECRETS))
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
            prefs.set(AutoBackupTriedPref, clock().toString())
            CrashReports.error("autobackup", e)
            throw e
        }
        prefs.set(AutoBackupLastPref, clock().toString())
        // why: pruning comes after the write so a failed write never costs an old copy
        try {
            backupsToPrune(folder.list(), prefs.prefValue(AutoBackupKeepPref)).forEach { name ->
                try {
                    folder.delete(name)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {}
        return true
    }

    override suspend fun previewRestore(bytes: ByteArray, password: String?): RestorePreview = withContext(defaultDispatcher) { decode(bytes, password) }.let { RestorePreview(it, db.compareRepos(it.repos)) }

    override suspend fun restore(bytes: ByteArray, mode: RestoreMode): RestoreResult = restore(previewRestore(bytes), mode = mode)

    override suspend fun restore(preview: RestorePreview, trusted: Set<String>, sections: Set<BackupSection>, mode: RestoreMode): RestoreResult {
        val b = preview.backup
        val pick = sections intersect b.sections
        val replace = mode == RestoreMode.REPLACE
        val run = RestoreRun(b.createdAtMillis, trusted)
        val todo = b.tables.filter { it.table.section in pick }
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                for (p in todo) p.restore(tables, replace, run)
            }
        }
        playlists.ensureBuiltins()
        for (p in todo) p.afterCommit(tables, replace, run)
        return RestoreResult(run.droppedGrants, run.extensions, run.skippedSecrets)
    }

    override suspend fun importTakeout(csv: String): ImportResult = parseTakeout(csv).let { subscriptions.importAll(it.subs, it.groups, it.skipped) }

    override suspend fun importFreeTube(text: String): ImportResult = parseFreeTube(text).let { subscriptions.importAll(it.subs, it.groups, it.skipped) }

    override suspend fun importNewPipe(bytes: ByteArray): ImportResult {
        val zip = bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() && bytes[2] == 3.toByte() && bytes[3] == 4.toByte()
        return (if (zip) parseNewPipeZip(bytes) else parseNewPipeJson(bytes.decodeToString())).let { subscriptions.importAll(it.subs, it.groups, it.skipped) }
    }

    override suspend fun importOpml(xml: String): ImportResult {
        val opml = parseOpml(xml)
        val urls = opml.feeds.map { it.xmlUrl }.toSet().mapNotNull { u -> runCatching { normalizeFeedUrl(u) }.getOrNull()?.let { u to it } }.toMap()
        val valid = opml.feeds.filter { it.xmlUrl in urls }
        val subs = valid.map { f ->
            val k = opmlKeyOf(urls.getValue(f.xmlUrl))
            Subscription(k.source, k.creatorId, name = f.title, url = f.htmlUrl)
        }
        val groups = opml.folders.map { (name, xs) -> name to xs.mapNotNull { urls[it] }.map(::opmlKeyOf) }
        return subscriptions.importAll(subs, groups, skipped = opml.feeds.size - valid.size)
    }

    override suspend fun exportOpml(): String = db.groupModel().let { m -> writeOpml(m.subscriptions, m.groups, m::membersOf) }

    override suspend fun openFile(name: String, bytes: ByteArray): ImportOutcome = try {
        when {
            isMihonBackup(name) -> ImportOutcome.Mihon(previewMihon(bytes))

            isEncryptedBackup(bytes) -> ImportOutcome.Locked(this, bytes)

            // why: a Tyba backup is told by its content, since users rename it; Mihon's own gzip files were caught by name above.
            bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte() -> ImportOutcome.Restore(previewRestore(bytes))

            else -> importFile(name, bytes)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        // why: the failure is reported, never fatal here; CancellationException is rethrown above
        ImportOutcome.Rejected(e.errorText())
    }

    override suspend fun importFile(name: String, bytes: ByteArray): ImportOutcome {
        val n = name.lowercase()
        val result = when {
            n.endsWith(".opml") || n.endsWith(".xml") -> importOpml(bytes.decodeToString())
            n.endsWith(".csv") -> importTakeout(bytes.decodeToString())
            n.endsWith(".zip") -> importNewPipe(bytes)
            n.endsWith(".json") -> if (bytes.decodeToString().contains("\"app_version\"")) importNewPipe(bytes) else importFreeTube(bytes.decodeToString())
            n.endsWith(".db") -> importFreeTube(bytes.decodeToString())
            else -> return ImportOutcome.Unknown
        }
        return ImportOutcome.Imported(result)
    }

    override suspend fun previewMihon(bytes: ByteArray): MihonPreview = withContext(defaultDispatcher) { MihonPreview(decodeMihonBackup(bytes)) }

    override suspend fun matchMihonSources(preview: MihonPreview, hosts: SourceHosts?): Map<Long, SourcePick?> {
        val exts = db.extensions().list().mapNotNull { e ->
            val m = runCatching { e.parsedManifest() }.getOrNull() ?: return@mapNotNull null
            ExtensionDomains(e.id, m.name, m.domains, m.sources.map { it.name })
        }
        return preview.sources.associate { s ->
            val byHost = hosts?.baseUrls?.get(s.id)?.let { matchByHost(it, exts) }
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
        val zone = TimeZone.currentSystemDefault()
        val notImported = mutableListOf<NotImported>()
        val resolved = mutableListOf<ResolvedWork>()
        for (m in preview.favorites) {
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
                try {
                    sourceCalls.callSourceOrNull(ext.id) { it.resolveUrl(link) }?.takeIf { it.kind == UrlKind.SERIES && it.id.isNotBlank() }?.id
                } catch (e: CancellationException) {
                    throw e
                } catch (ignored: Exception) {
                    null
                }
            }
            if (id == null || link == null) {
                notImported += NotImported(m.displayTitle(), name, NotImportedReason.NOT_RECOGNISED)
                continue
            }
            resolved += ResolvedWork(ext.id, id, link, m)
        }

        val now = clock()
        var added = 0
        var merged = 0
        var pendingChapters = 0
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val written = mutableListOf<TrackedWork>()
                for (w in resolved) {
                    val m = w.manga
                    val inCategories = preview.categories.filter { it.order in m.categories }
                    val status = inCategories.firstNotNullOfOrNull { (mapping.categories[it.order] as? CategoryTarget.Status)?.status }
                        ?: m.tracking.firstNotNullOfOrNull { trackerStatus(it.syncId, it.status) }
                        ?: if (m.chapters.any { it.read }) TrackStatus.CURRENT else TrackStatus.PLANNED
                    val tags = inCategories.mapNotNull { (mapping.categories[it.order] as? CategoryTarget.Tag)?.name?.trim()?.takeIf(String::isNotEmpty) }
                    val score = m.tracking.firstNotNullOfOrNull { trackerScore(it.syncId, it.score) }
                    val started = m.tracking.firstNotNullOfOrNull { trackerDate(it.startedReadingDate, zone) }
                    val finished = m.tracking.firstNotNullOfOrNull { trackerDate(it.finishedReadingDate, zone) }
                    val old = db.tracked().get(w.source, w.seriesId)
                    val row = if (old == null) {
                        added++
                        TrackedWork(
                            w.source, w.seriesId, ContentType.COMIC, m.displayTitle(), w.link, m.thumbnailUrl, status, score,
                            startedOn = started, finishedOn = finished, addedAtMillis = if (m.dateAdded > 0) m.dateAdded else now, updatedAtMillis = now,
                        ).withTags(tags.distinct().sortedBy { it.lowercase() })
                    } else {
                        merged++
                        val next = old.withTags((old.tagList + tags).distinct().sortedBy { it.lowercase() })
                            .copy(score = old.score ?: score, startedOn = old.startedOn ?: started, finishedOn = old.finishedOn ?: finished)
                        if (next != old) next.copy(updatedAtMillis = now) else old
                    }
                    db.tracked().upsert(row)
                    written += row

                    val pending = m.chapters.filter { (it.read || it.lastPageRead > 0) && it.url.isNotBlank() }.map { c ->
                        PendingProgress(
                            w.source,
                            w.seriesId,
                            chapterPath(c.url),
                            c.chapterNumber.takeIf { it >= 0 }?.toDouble(),
                            c.name,
                            finished = c.read,
                            page = if (c.read) 0 else c.lastPageRead.toInt(),
                            addedAtMillis = now,
                        )
                    }
                    pendingChapters += db.pendingProgress().insertIgnore(pending).count { it != -1L }

                    val key = LocalKeys.tracked(w.source, w.seriesId)
                    for (t in m.tracking) {
                        val scheme = trackerScheme(t.syncId)
                        val remote = t.remoteId
                        if (scheme != null && remote != null && db.externalIds().get(key, scheme) == null) {
                            db.externalIds().put(ExternalId(key, scheme, remote, ExternalIdOrigin.USER, confirmed = true, updatedAtMillis = now))
                        }
                    }
                    db.trackerRecords().upsertAll(
                        m.tracking.map { t ->
                            TrackerRecord(
                                w.source, w.seriesId, trackerService(t.syncId), t.remoteId.orEmpty(), t.libraryId.takeIf { it > 0 }, t.title, t.trackingUrl,
                                t.status, t.score.takeIf { it.isFinite() }?.toDouble() ?: 0.0, t.lastChapterRead.toDouble(), t.totalChapters,
                                trackerDate(t.startedReadingDate, zone), trackerDate(t.finishedReadingDate, zone), now,
                            )
                        },
                    )
                }
                // why: one grouped count per source instead of a history scan per work
                for (source in written.map { it.source }.distinct()) {
                    val counts = db.tracked().finishedEntriesBySeries(source).associate { it.seriesId to it.n }
                    for (row in written.filter { it.source == source }) {
                        val progress = counts[row.seriesId] ?: 0
                        if (progress != row.progress) db.tracked().upsert(row.copy(progress = progress))
                    }
                }
            }
        }

        // why: only the rows are written; the next refresh round loads each followed series, so the import never waits on a source
        val followed = if (mapping.follow && resolved.isNotEmpty()) {
            subscriptions.importAll(
                resolved.map { w ->
                    Subscription(w.source, w.seriesId, w.manga.displayTitle(), url = w.link, avatar = w.manga.thumbnailUrl, kind = SubscriptionKind.SERIES)
                },
            ).added
        } else {
            0
        }
        return MihonImportResult(added, merged, followed, pendingChapters, notImported)
    }
}
