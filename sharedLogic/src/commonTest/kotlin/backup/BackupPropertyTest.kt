package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BACKUP_PASSWORD_MIN
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BACKUP_VERSION
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Backup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.KdfParams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.WrongBackupPassword
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.decode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.decryptBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.encodeBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.encryptBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.isEncryptedBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.props
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BackupPropertyTest {
    private val fast = KdfParams(iterations = 1, memoryKiB = 8, parallelism = 1)

    @Test fun subscriptionsSurviveAnExportAndARestore() = runTest {
        checkAll(props(25), Arb.list(Arb.string(1..20), 0..5), Arb.long(0..1_000_000_000L)) { names, added ->
            val src = testGraph()
            val subs = names.mapIndexed { i, n -> Subscription(RSS_SOURCE, "https://h$i.example/rss", n, url = n, addedAtMillis = added + i, description = n, tags = n) }
            src.db.subscriptions().insertIgnore(subs)
            val dst = testGraph()
            dst.backup.restore(dst.backup.previewRestore(src.backup.export()))
            assertEquals(subs.sortedBy { it.creatorId }, dst.db.subscriptions().list().sortedBy { it.creatorId })
        }
    }

    @Test fun anEncodedBackupDecodesToTheSameEnvelope() = runTest {
        checkAll(props(), Arb.long(), Arb.int(0..6)) { created, cut ->
            val sections = BackupSection.entries.take(cut).toSet() - BackupSection.SECRETS
            val backup = Backup(BACKUP_VERSION, created, sections)
            val read = decode(encodeBackup(backup)).backup
            assertEquals(backup, read)
        }
    }

    @Test fun anEncryptedPayloadNeedsItsPasswordAndNothingElse() = runTest {
        checkAll(props(20), Arb.byteArray(Arb.int(0..2_000), Arb.byte()), Arb.string(BACKUP_PASSWORD_MIN..40)) { payload, pw ->
            val sealed = encryptBackup(payload, pw, fast)
            assertTrue(isEncryptedBackup(sealed))
            assertEquals(payload.toList(), decryptBackup(sealed, pw).toList())
            assertFailsWith<WrongBackupPassword> { decryptBackup(sealed, pw + "x") }
        }
    }

    @Test fun bytesThatAreNotABackupAreRejectedNotThrown() = runTest {
        checkAll(props(), Arb.byteArray(Arb.int(0..300), Arb.byte())) { bytes ->
            val r = runCatching { decode(bytes, "some password") }
            r.exceptionOrNull()?.let { assertTrue(it is BackupRejected, "${it::class}: ${it.message}") }
        }
    }
}
