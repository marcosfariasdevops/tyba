package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.ImportResult
import okio.FileSystem
import okio.IOException
import okio.Path.Companion.toPath
import okio.buffer
import okio.openZip
import okio.use
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random

private const val NEWPIPE_DB_MAX_BYTES = 256L * 1024 * 1024

public fun parseNewPipeZip(bytes: ByteArray): ParsedImport = parseNewPipeZip(bytes, NEWPIPE_DB_MAX_BYTES)

// why: a zip is untrusted input; a truncated archive or a file that is not a NewPipe database must read as a refused import, not as an I/O or SQLite crash
internal fun parseNewPipeZip(bytes: ByteArray, maxDbBytes: Long): ParsedImport = try {
    readNewPipeZip(bytes, maxDbBytes)
} catch (e: IOException) {
    throw IllegalArgumentException("not a NewPipe export", e)
} catch (e: androidx.sqlite.SQLiteException) {
    throw IllegalArgumentException("not a NewPipe export", e)
}

private fun readNewPipeZip(bytes: ByteArray, maxDbBytes: Long): ParsedImport {
    val fs = systemFileSystem()
    val stem = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "newpipe-${Random.nextLong().toULong()}"
    val zipFile = "$stem.zip".toPath()
    val file = "$stem.db".toPath()
    try {
        fs.write(zipFile) { write(bytes) }
        fs.openZip(zipFile).use { zip ->
            val entry = "/newpipe.db".toPath()
            if (zip.metadataOrNull(entry)?.isRegularFile != true) throw IllegalArgumentException("newpipe.db not found in zip")
            // why: a zip is untrusted input; one entry could expand to fill the disk
            zip.source(entry).buffer().use { input ->
                fs.sink(file).buffer().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > maxDbBytes) throw BackupRejected("newpipe.db is larger than 256 MB")
                        out.write(buf, 0, n)
                    }
                }
            }
        }
        val uidToKey = HashMap<Long, SubKey>()
        val subs = mutableListOf<Subscription>()
        var skipped = 0
        val groupRows = mutableListOf<Pair<Long, String>>()
        val members = mutableListOf<Pair<Long, Long>>()
        val c = BundledSQLiteDriver().open(file.toString(), SQLITE_OPEN_READONLY)
        try {
            c.prepare("SELECT uid, service_id, url, name, avatar_url FROM subscriptions").use { st ->
                while (st.step()) {
                    val id = if (st.getLong(1) == 0L && !st.isNull(2)) channelUrl.find(st.getText(2))?.groupValues?.get(1) else null
                    if (id == null) {
                        skipped++
                        continue
                    }
                    uidToKey[st.getLong(0)] = SubKey(YOUTUBE_SOURCE, id)
                    subs.add(yt(id, if (st.isNull(3)) null else st.getText(3), if (st.isNull(4)) null else st.getText(4)))
                }
            }
            var groupTables = 0
            c.prepare("SELECT name FROM sqlite_master WHERE type = 'table' AND name IN ('feed_group', 'feed_group_subscription_join')").use { st ->
                while (st.step()) groupTables++
            }
            // why: older NewPipe exports have no groups
            if (groupTables == 2) {
                c.prepare("SELECT uid, name FROM feed_group ORDER BY sort_order").use { st ->
                    while (st.step()) groupRows.add(st.getLong(0) to st.getText(1))
                }
                c.prepare("SELECT group_id, subscription_id FROM feed_group_subscription_join").use { st ->
                    while (st.step()) members.add(st.getLong(0) to st.getLong(1))
                }
            }
        } finally {
            c.close()
        }
        val groups = groupRows.map { (gid, name) -> name to members.filter { it.first == gid }.mapNotNull { uidToKey[it.second] } }
        return ParsedImport(subs, groups, skipped)
    } finally {
        val _ = runCatching { fs.delete(zipFile, mustExist = false) }
        val _ = runCatching { fs.delete(file, mustExist = false) }
    }
}

/** What a file the user picked turned out to be, from [BackupRepository.openFile]; the UI shows each one and decides nothing. */
public sealed interface ImportOutcome {
    /** Subscriptions were imported (OPML, Takeout, NewPipe, FreeTube). */
    public data class Imported(val result: ImportResult) : ImportOutcome

    /** A Mihon backup, read and waiting for its mapping step (docs/backup.md). */
    public data class Mihon(val preview: MihonPreview) : ImportOutcome

    /** A Tyba backup, read and checked, waiting for the user's picks. */
    public data class Restore(val preview: RestorePreview) : ImportOutcome

    /** An encrypted Tyba backup (ADR 0008): [unlock] it with its password. */
    public class Locked internal constructor(private val backup: BackupRepository, private val bytes: ByteArray) : ImportOutcome {
        /** Reads the backup with [password]; a wrong password is [UnlockOutcome.WrongPassword], never an exception. */
        public suspend fun unlock(password: String): UnlockOutcome = try {
            UnlockOutcome.Opened(backup.previewRestore(bytes, password))
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: WrongBackupPassword) {
            UnlockOutcome.WrongPassword
        } catch (e: BackupRejected) {
            UnlockOutcome.Rejected(e.errorText())
        }
    }

    /** A file of a known kind that could not be read; [reason] is shown to the user. */
    public data class Rejected(val reason: String) : ImportOutcome

    /** Not a kind of file Tyba reads. */
    public data object Unknown : ImportOutcome
}

/** How unlocking a [ImportOutcome.Locked] backup went. */
public sealed interface UnlockOutcome {
    public data class Opened(val preview: RestorePreview) : UnlockOutcome
    public data object WrongPassword : UnlockOutcome
    public data class Rejected(val reason: String) : UnlockOutcome
}
