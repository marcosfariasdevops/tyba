package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.gzipOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.Attempt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockTimeout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockTimeoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.SecretKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramSessionPref
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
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
    private val telegramKey = checkNotNull(TelegramKey.of("12345", "0123456789abcdef".repeat(2)))
    private val sub = Subscription(RSS_SOURCE, "http://a", "A", url = "http://a")

    private fun gzip(text: String): ByteArray = gzipOf(text)

    private suspend fun TestGraph.withSecrets() {
        db.settings().put(Setting("device.net.proxy", "SOCKS:127.0.0.1:9050"))
        db.settings().put(Setting("device.net.proxy.user", "u"))
        db.settings().put(Setting("device.net.proxy.password", "p"))
        db.settings().put(Setting("device.lock.enabled", "true"))
        LockSecrets(this).setSecret(SecretKind.PIN, "1234", iterations = 1)
    }

    @Test fun anEncryptedBackupRestoresWithItsPasswordOnly() = runTest {
        val src = testGraph()
        src.db.subscriptions().insertIgnore(listOf(sub))
        val bytes = (src.backup as RoomBackupRepository).export(DEFAULT_BACKUP_SECTIONS, pw, fast)
        assertTrue(isEncryptedBackup(bytes))
        assertFalse(isEncryptedBackup(src.backup.export()))
        val dst = testGraph()
        assertFailsWith<BackupRejected> { dst.backup.previewRestore(bytes) }
        assertFailsWith<WrongBackupPassword> { dst.backup.previewRestore(bytes, "wrong password") }
        assertEquals(emptyList(), dst.db.subscriptions().list())
        dst.backup.restore(dst.backup.previewRestore(bytes, pw))
        assertEquals(listOf("A"), dst.db.subscriptions().list().map { it.name })
    }

    @Test fun aChangedByteIsRejected() = runTest {
        val bytes = (testGraph().backup as RoomBackupRepository).export(DEFAULT_BACKUP_SECTIONS, pw, fast)
        for (i in listOf(12, bytes.size - 1)) {
            val bad = bytes.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertFailsWith<BackupRejected> { testGraph().backup.previewRestore(bad, pw) }
        }
    }

    @Test fun aHeaderAskingForTooMuchMemoryIsRejectedBeforeDerivingAKey() = runTest {
        val bytes = (testGraph().backup as RoomBackupRepository).export(DEFAULT_BACKUP_SECTIONS, pw, fast)
        val greedy = bytes.copyOf().also { b -> for (i in 0..3) b[14 + i] = (Int.MAX_VALUE ushr (24 - 8 * i)).toByte() }
        assertEquals("Key derivation settings out of bounds", assertFailsWith<BackupRejected> { testGraph().backup.previewRestore(greedy, pw) }.message)
    }

    @Test fun secretsNeedAPasswordAndAreNotInABackupByDefault() = runTest {
        val src = testGraph()
        src.withSecrets()
        assertFailsWith<IllegalArgumentException> { src.backup.export(all) }
        assertFailsWith<IllegalArgumentException> { src.backup.export(DEFAULT_BACKUP_SECTIONS, "short") }
        val preview = testGraph().backup.previewRestore((src.backup as RoomBackupRepository).export(DEFAULT_BACKUP_SECTIONS, pw, fast), pw)
        assertFalse(BackupSection.SECRETS in preview.sections)
        assertTrue(preview.backup.tables.none { it.table.name == "secrets" })
    }

    @Test fun secretsTravelInAnEncryptedBackup() = runTest {
        val src = testGraph()
        src.withSecrets()
        val bytes = (src.backup as RoomBackupRepository).export(all, pw, fast)
        val dst = testGraph()
        val preview = dst.backup.previewRestore(bytes, pw)
        assertTrue(BackupSection.SECRETS in preview.sections)
        dst.backup.restore(preview)
        assertEquals("u", dst.db.settings().get("device.net.proxy.user"))
        assertEquals("p", dst.db.settings().get("device.net.proxy.password"))
        assertEquals("true", dst.db.settings().get("device.lock.enabled"))
        assertEquals(Attempt.Ok, LockSecrets(dst).check("1234"))
    }

    /** The Secrets section of a backup of [this], for the lock settings it carries. */
    private suspend fun TestGraph.lockInBackup(): Map<String, String> {
        val preview = testGraph().backup.previewRestore((backup as RoomBackupRepository).export(all, pw, fast), pw)
        return (preview.backup.tables.single { it.table.name == "secrets" }.value as BSecrets).lock
    }

    // why: a PIN set on an iPhone by a version that asked for one is still stored there, and is not the person's lock any more
    @Test fun aDeviceWhereTheSystemChecksTheOwnerExportsNoPin() = runTest {
        val phone = testGraph(lockCheck = LockCheck.SYSTEM)
        phone.prefs.set(LockTimeoutPref, LockTimeout.FIFTEEN_MINUTES)
        phone.prefs.set(AppLockPref, true)
        LockSecrets(phone).setSecret(SecretKind.PASSWORD, "correct horse", iterations = 1)
        assertEquals(setOf("device.lock.enabled", "device.lock.timeout"), phone.lockInBackup().keys)
        val desktop = testGraph()
        desktop.prefs.set(AppLockPref, true)
        LockSecrets(desktop).setSecret(SecretKind.PASSWORD, "correct horse", iterations = 1)
        assertEquals(setOf("device.lock.enabled", "device.lock.secret", "device.lock.kind", "device.lock.recovery"), desktop.lockInBackup().keys)
    }

    @Test fun aLockWithoutAPinTurnsOnOnlyWhereItCanOpen() = runTest {
        val phone = testGraph(lockCheck = LockCheck.SYSTEM)
        phone.prefs.set(AppLockPref, true)
        phone.prefs.set(LockTimeoutPref, LockTimeout.FIFTEEN_MINUTES)
        val bytes = (phone.backup as RoomBackupRepository).export(all, pw, fast)
        for (mode in RestoreMode.entries) {
            val noPin = testGraph()
            noPin.backup.restore(noPin.backup.previewRestore(bytes, pw), mode = mode)
            assertFalse(noPin.prefs.prefValue(AppLockPref), "a desktop with no PIN, $mode")
            assertEquals(LockTimeout.FIFTEEN_MINUTES, noPin.prefs.prefValue(LockTimeoutPref))
            val ownPin = testGraph()
            val code = LockSecrets(ownPin).setSecret(SecretKind.PIN, "5678", iterations = 1)
            ownPin.backup.restore(ownPin.backup.previewRestore(bytes, pw), mode = mode)
            assertTrue(ownPin.prefs.prefValue(AppLockPref), "a desktop with a PIN of its own, $mode")
            assertEquals(Attempt.Ok, LockSecrets(ownPin).check("5678"))
            assertEquals(Attempt.Ok, LockSecrets(ownPin).checkRecoveryCode(code))
            val other = testGraph(lockCheck = LockCheck.SYSTEM)
            other.backup.restore(other.backup.previewRestore(bytes, pw), mode = mode)
            assertTrue(other.prefs.prefValue(AppLockPref), "another phone, $mode")
        }
    }

    @Test fun aPhoneTakesTheLockOfADesktopWithoutItsPin() = runTest {
        val desktop = testGraph()
        desktop.withSecrets()
        val phone = testGraph(lockCheck = LockCheck.SYSTEM)
        phone.backup.restore(phone.backup.previewRestore((desktop.backup as RoomBackupRepository).export(all, pw, fast), pw))
        assertTrue(phone.prefs.prefValue(AppLockPref))
        assertNull(LockSecrets(phone).kind())
        assertNull(phone.db.settings().get("device.lock.recovery"))
    }

    @Test fun theProxyLoginGoesOnlyOntoTheProxyItWasMadeFor() = runTest {
        val src = testGraph()
        src.withSecrets()
        val bytes = (src.backup as RoomBackupRepository).export(all, pw, fast)
        val dst = testGraph()
        dst.db.settings().put(Setting("device.net.proxy", "HTTP:proxy.other:8080"))
        dst.backup.restore(dst.backup.previewRestore(bytes, pw), sections = setOf(BackupSection.SECRETS))
        assertNull(dst.db.settings().get("device.net.proxy.user"))
        assertEquals(Attempt.Ok, LockSecrets(dst).check("1234"))
    }

    @Test fun anExtensionSecretTravelsOnlyInAnEncryptedBackup() = runTest {
        val src = testGraph()
        src.db.settings().put(Setting(extensionSecretKey("e", "password"), "pw"))
        val plain = testGraph()
        plain.backup.restore(plain.backup.previewRestore(src.backup.export(DEFAULT_BACKUP_SECTIONS)))
        assertNull(plain.db.settings().get(extensionSecretKey("e", "password")))
        val dst = testGraph()
        dst.backup.restore(dst.backup.previewRestore((src.backup as RoomBackupRepository).export(all, pw, fast), pw), sections = all)
        assertEquals("pw", dst.db.settings().get(extensionSecretKey("e", "password")))
        assertNull(dst.db.settings().get(extensionSettingKey("e", "password")))
    }

    @Test fun theTelegramKeyTravelsOnlyInAnEncryptedBackupAndTheSessionInNone() = runTest {
        val src = testGraph()
        val session = TelegramSession(7, "Ana", "c3RvcmFnZQ==")
        src.prefs.set(TelegramKeyPref, telegramKey)
        src.prefs.set(TelegramSessionPref, session)
        val plain = testGraph()
        plain.backup.restore(plain.backup.previewRestore(src.backup.export(DEFAULT_BACKUP_SECTIONS)))
        assertNull(plain.prefs.prefValue(TelegramKeyPref))
        val dst = testGraph()
        dst.backup.restore(dst.backup.previewRestore((src.backup as RoomBackupRepository).export(all, pw, fast), pw), sections = all)
        assertEquals(telegramKey, dst.prefs.prefValue(TelegramKeyPref))
        assertNull(dst.prefs.prefValue(TelegramSessionPref))
    }

    @Test fun aConnectedTelegramAccountKeepsTheKeyItWasMadeWith() = runTest {
        val src = testGraph()
        src.prefs.set(TelegramKeyPref, telegramKey)
        val bytes = (src.backup as RoomBackupRepository).export(all, pw, fast)
        val dst = testGraph()
        val own = checkNotNull(TelegramKey.of("99", "f".repeat(32)))
        dst.prefs.set(TelegramKeyPref, own)
        dst.prefs.set(TelegramSessionPref, TelegramSession(7, "Ana", "c3RvcmFnZQ=="))
        dst.backup.restore(dst.backup.previewRestore(bytes, pw), sections = all)
        assertEquals(own, dst.prefs.prefValue(TelegramKeyPref))
    }

    @Test fun anUntickedSecretsSectionIsNotRestored() = runTest {
        val src = testGraph()
        src.withSecrets()
        val dst = testGraph()
        dst.backup.restore(dst.backup.previewRestore((src.backup as RoomBackupRepository).export(all, pw, fast), pw), sections = DEFAULT_BACKUP_SECTIONS)
        assertNull(dst.db.settings().get("device.lock.secret"))
        assertNull(dst.db.settings().get("device.net.proxy.user"))
    }

    @Test fun aFileThatIsNotEncryptedCannotCarrySecrets() = runTest {
        val lib = testGraph()
        val preview = lib.backup.previewRestore(
            gzip(
                """{"version":5,"createdAtMillis":1,"sections":["SECRETS"],"tables":{"secrets":{"lock":{"device.lock.secret":"x","device.lock.enabled":"true"}}}}""",
            ),
        )
        assertEquals(emptySet(), preview.sections)
        lib.backup.restore(preview, sections = all)
        assertNull(lib.db.settings().get("device.lock.secret"))
    }
}
