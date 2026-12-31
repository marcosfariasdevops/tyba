package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.ImportResult
import kotlin.coroutines.cancellation.CancellationException

/** What a file the user picked turned out to be, from [BackupRepository.openFile]; the UI shows each one and decides nothing. */
public sealed interface ImportOutcome {
    /** Subscriptions were imported (OPML, Takeout, NewPipe, FreeTube). */
    public data class Imported(val result: ImportResult) : ImportOutcome

    /** A backup of Mihon, Aniyomi or Kotatsu, read and waiting for its mapping step (docs/backup.md). */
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

public fun parseTakeout(csv: String): ParsedImport = takeoutSubscriptions(csvRows(csv.removePrefix(BOM)))
