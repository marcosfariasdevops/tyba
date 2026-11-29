package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.Attempt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.SecretKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.checkLockSecret
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.setLockSecret
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EncryptedBackupTest {
    private val fast = KdfParams(iterations = 1, memoryKiB = 8, parallelism = 1)
    private val all = BackupSection.entries.toSet()
    private val pw = "correct horse"
    private val sub = Subscription(RSS_SOURCE, "http://a", "A", url = "http://a")

    private fun gzip(text: String): ByteArray = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.encodeToByteArray()) } }.toByteArray()

    private suspend fun Library.withSecrets() {
        db.settings().put(Setting("device.net.proxy", "SOCKS:127.0.0.1:9050"))
        db.settings().put(Setting("device.net.proxy.user", "u"))
        db.settings().put(Setting("device.net.proxy.password", "p"))
        db.settings().put(Setting("device.lock.enabled", "true"))
        setLockSecret(SecretKind.PIN, "1234", iterations = 1)
    }

    @Test fun anEncryptedBackupRestoresWithItsPasswordOnly() = runTest {
        val src = testLibrary()
        src.db.subscriptions().insertIgnore(listOf(sub))
        val bytes = src.exportBackup(DEFAULT_BACKUP_SECTIONS, pw, fast)
        assertTrue(isEncryptedBackup(bytes))
        assertFalse(isEncryptedBackup(src.exportBackup()))
        val dst = testLibrary()
        assertFailsWith<BackupRejected> { dst.previewRestore(bytes) }
        assertFailsWith<WrongBackupPassword> { dst.previewRestore(bytes, "wrong password") }
        assertEquals(emptyList(), dst.db.subscriptions().list())
        dst.restoreBackup(dst.previewRestore(bytes, pw))
        assertEquals(listOf("A"), dst.db.subscriptions().list().map { it.name })
    }

    @Test fun aChangedByteIsRejected() = runTest {
        val bytes = testLibrary().exportBackup(DEFAULT_BACKUP_SECTIONS, pw, fast)
        for (i in listOf(12, bytes.size - 1)) {
            val bad = bytes.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertFailsWith<BackupRejected> { testLibrary().previewRestore(bad, pw) }
        }
    }

    @Test fun aHeaderAskingForTooMuchMemoryIsRejectedBeforeDerivingAKey() = runTest {
        val bytes = testLibrary().exportBackup(DEFAULT_BACKUP_SECTIONS, pw, fast)
        val greedy = bytes.copyOf().also { java.nio.ByteBuffer.wrap(it).putInt(14, Int.MAX_VALUE) }
        assertEquals("Key derivation settings out of bounds", assertFailsWith<BackupRejected> { testLibrary().previewRestore(greedy, pw) }.message)
    }

    @Test fun secretsNeedAPasswordAndAreNotInABackupByDefault() = runTest {
        val src = testLibrary()
        src.withSecrets()
        assertFailsWith<IllegalArgumentException> { src.exportBackup(all) }
        assertFailsWith<IllegalArgumentException> { src.exportBackup(DEFAULT_BACKUP_SECTIONS, "short") }
        val preview = testLibrary().previewRestore(src.exportBackup(DEFAULT_BACKUP_SECTIONS, pw, fast), pw)
        assertFalse(BackupSection.SECRETS in preview.sections)
        assertTrue(preview.backup.tables.none { it.table.name == "secrets" })
    }

    @Test fun secretsTravelInAnEncryptedBackup() = runTest {
        val src = testLibrary()
        src.withSecrets()
        val bytes = src.exportBackup(all, pw, fast)
        val dst = testLibrary()
        val preview = dst.previewRestore(bytes, pw)
        assertTrue(BackupSection.SECRETS in preview.sections)
        dst.restoreBackup(preview)
        assertEquals("u", dst.db.settings().get("device.net.proxy.user"))
        assertEquals("p", dst.db.settings().get("device.net.proxy.password"))
        assertEquals("true", dst.db.settings().get("device.lock.enabled"))
        assertEquals(Attempt.Ok, dst.checkLockSecret("1234"))
    }

    @Test fun theProxyLoginGoesOnlyOntoTheProxyItWasMadeFor() = runTest {
        val src = testLibrary()
        src.withSecrets()
        val bytes = src.exportBackup(all, pw, fast)
        val dst = testLibrary()
        dst.db.settings().put(Setting("device.net.proxy", "HTTP:proxy.other:8080"))
        dst.restoreBackup(dst.previewRestore(bytes, pw), sections = setOf(BackupSection.SECRETS))
        assertNull(dst.db.settings().get("device.net.proxy.user"))
        assertEquals(Attempt.Ok, dst.checkLockSecret("1234"))
    }

    @Test fun anExtensionSecretTravelsOnlyInAnEncryptedBackup() = runTest {
        val src = testLibrary()
        src.db.settings().put(Setting(extensionSecretKey("e", "password"), "pw"))
        val plain = testLibrary()
        plain.restoreBackup(plain.previewRestore(src.exportBackup(DEFAULT_BACKUP_SECTIONS)))
        assertNull(plain.db.settings().get(extensionSecretKey("e", "password")))
        val dst = testLibrary()
        dst.restoreBackup(dst.previewRestore(src.exportBackup(all, pw, fast), pw), sections = all)
        assertEquals("pw", dst.db.settings().get(extensionSecretKey("e", "password")))
        assertNull(dst.db.settings().get(extensionSettingKey("e", "password")))
    }

    @Test fun anUntickedSecretsSectionIsNotRestored() = runTest {
        val src = testLibrary()
        src.withSecrets()
        val dst = testLibrary()
        dst.restoreBackup(dst.previewRestore(src.exportBackup(all, pw, fast), pw), sections = DEFAULT_BACKUP_SECTIONS)
        assertNull(dst.db.settings().get("device.lock.secret"))
        assertNull(dst.db.settings().get("device.net.proxy.user"))
    }

    @Test fun aFileThatIsNotEncryptedCannotCarrySecrets() = runTest {
        val lib = testLibrary()
        val preview = lib.previewRestore(
            gzip(
                """{"version":5,"createdAtMillis":1,"sections":["SECRETS"],"tables":{"secrets":{"lock":{"device.lock.secret":"x","device.lock.enabled":"true"}}}}""",
            ),
        )
        assertEquals(emptySet(), preview.sections)
        lib.restoreBackup(preview, sections = all)
        assertNull(lib.db.settings().get("device.lock.secret"))
    }
}
