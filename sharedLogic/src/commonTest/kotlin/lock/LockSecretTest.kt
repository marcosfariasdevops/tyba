package io.gitlab.marcosfariasdev.tyba.sharedlogic.lock

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.exportBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.restoreBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LockSecretTest {
    @Test fun hashVerifiesOnlyTheSameSecret() {
        val h = hashSecret("2468", iterations = 1_000)
        assertTrue(verifySecret("2468", h))
        assertFalse(verifySecret("2469", h))
        assertFalse(h.contains("2468"))
    }

    @Test fun saltMakesEachHashDifferent() {
        assertNotEquals(hashSecret("2468", 1_000), hashSecret("2468", 1_000))
    }

    @Test fun theStoredCountIsUsed() {
        val h = hashSecret("secret", iterations = 7)
        assertEquals("7", h.split('$')[1])
        assertTrue(verifySecret("secret", h))
    }

    @Test fun defaultCountIsTheOwaspOne() {
        assertEquals(PBKDF2_ITERATIONS.toString(), hashSecret("2468").split('$')[1])
    }

    @Test fun damagedHashesNeverOpen() {
        for (bad in listOf(null, "", "2468", "md5\$1\$a\$b", "pbkdf2-sha256$0\$AA==\$AA==", "pbkdf2-sha256$5\$%%%\$AA==")) {
            assertFalse(verifySecret("2468", bad), "$bad")
        }
    }

    @Test fun pinAndPasswordRules() {
        assertTrue(SecretKind.PIN.accepts("1234"))
        assertTrue(SecretKind.PIN.accepts("123456789012"))
        assertFalse(SecretKind.PIN.accepts("123"))
        assertFalse(SecretKind.PIN.accepts("1234567890123"))
        assertFalse(SecretKind.PIN.accepts("12a4"))
        assertTrue(SecretKind.PASSWORD.accepts("hunter"))
        assertFalse(SecretKind.PASSWORD.accepts("hunt"))
    }

    @Test fun waitStartsAtTheFifthFailureAndDoubles() {
        assertEquals(listOf(0L, 0L, 0L, 0L, 30_000L, 60_000L, 120_000L), (1..7).map(::waitAfter))
        assertEquals(3_600_000L, waitAfter(12))
        assertEquals(3_600_000L, waitAfter(500))
    }

    @Test fun recoveryCodeShape() {
        val code = newRecoveryCode()
        assertEquals(RECOVERY_LENGTH, code.length)
        assertTrue(code.none { it in "01ILOU" })
        assertEquals(code.chunked(4).joinToString("-"), formatRecoveryCode(code))
        assertEquals(code, normalizeRecoveryCode(" " + formatRecoveryCode(code).lowercase() + " "))
    }

    @Test fun setAndCheck() = runTest {
        val lib = testLibrary()
        assertNull(LockSecrets(lib).kind())
        LockSecrets(lib).setSecret(SecretKind.PASSWORD, "correct horse", iterations = 1)
        assertEquals(SecretKind.PASSWORD, LockSecrets(lib).kind())
        assertEquals(Attempt.Ok, LockSecrets(lib).check("correct horse"))
        assertIs<Attempt.Wrong>(LockSecrets(lib).check("wrong horse"))
    }

    @Test fun invalidSecretIsRefused() = runTest {
        val lib = testLibrary()
        runCatching { LockSecrets(lib).setSecret(SecretKind.PIN, "12", iterations = 1) }
        assertNull(LockSecrets(lib).kind())
    }

    @Test fun rateLimitBlocksEvenTheRightPinAndSurvivesRestarts() = runTest {
        var now = 1_000_000L
        val db = io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase()
        val lib = testLibrary(db = db, clock = { now })
        LockSecrets(lib).setSecret(SecretKind.PIN, "1234", iterations = 1)
        repeat(4) { assertEquals(Attempt.Wrong(0), LockSecrets(lib).check("0000")) }
        assertEquals(Attempt.Wrong(now + 30_000), LockSecrets(lib).check("0000"))
        val restarted = testLibrary(db = db, clock = { now })
        assertEquals(Attempt.Wait(now + 30_000), LockSecrets(restarted).check("1234"))
        assertEquals(Attempt.Wait(now + 30_000), LockSecrets(restarted).checkRecoveryCode("AAAA-AAAA-AAAA"))
        now += 30_000
        assertEquals(Attempt.Wrong(now + 60_000), LockSecrets(restarted).check("0000"))
        now += 60_000
        assertEquals(Attempt.Ok, LockSecrets(restarted).check("1234"))
        assertEquals(Attempt.Wrong(0), LockSecrets(restarted).check("0000"))
    }

    @Test fun recoveryCodeIsOneTime() = runTest {
        val lib = testLibrary()
        val code = LockSecrets(lib).setSecret(SecretKind.PIN, "1234", iterations = 1)
        assertIs<Attempt.Wrong>(LockSecrets(lib).checkRecoveryCode("2222-3333-4444"))
        assertEquals(Attempt.Ok, LockSecrets(lib).checkRecoveryCode(code.lowercase().replace("-", " ")))
        val next = LockSecrets(lib).setSecret(SecretKind.PIN, "5678", iterations = 1)
        assertNotEquals(code, next)
        assertIs<Attempt.Wrong>(LockSecrets(lib).checkRecoveryCode(code))
        assertIs<Attempt.Wrong>(LockSecrets(lib).check("1234"))
        assertEquals(Attempt.Ok, LockSecrets(lib).check("5678"))
    }

    @Test fun disableForgetsEverything() = runTest {
        val lib = testLibrary()
        LockSecrets(lib).setSecret(SecretKind.PIN, "1234", iterations = 1)
        lib.set(AppLockPref, true)
        LockSecrets(lib).check("0000")
        LockSecrets(lib).disableLock()
        assertFalse(lib.prefValue(AppLockPref))
        assertNull(LockSecrets(lib).kind())
        assertNull(lib.prefValue(LockRecoveryPref))
        assertEquals(0, lib.prefValue(LockFailuresPref))
    }

    @Test fun backupNeitherCarriesNorClearsALock() = runTest {
        val keys = listOf(AppLockPref, LockTimeoutPref, LockSecretPref, LockSecretKindPref, LockRecoveryPref, LockFailuresPref, LockRetryAtPref).map { it.key }
        assertTrue(keys.all { it.startsWith("device.lock.") })
        val locked = testLibrary()
        locked.set(AppLockPref, true)
        locked.set(LockTimeoutPref, LockTimeout.FIFTEEN_MINUTES)
        LockSecrets(locked).setSecret(SecretKind.PIN, "1234", iterations = 1)
        val other = testLibrary()
        other.restoreBackup(locked.exportBackup())
        assertFalse(other.prefValue(AppLockPref))
        assertEquals(LockTimeout.ONE_MINUTE, other.prefValue(LockTimeoutPref))
        assertNull(LockSecrets(other).kind())
        val open = testLibrary()
        locked.restoreBackup(open.exportBackup())
        assertTrue(locked.prefValue(AppLockPref))
        assertEquals(Attempt.Ok, LockSecrets(locked).check("1234"))
    }

    @Test fun unreadableCountersReadAsZero() = runTest {
        val lib = testLibrary()
        LockSecrets(lib).setSecret(SecretKind.PIN, "1234", iterations = 1)
        lib.db.settings().put(Setting(LockRetryAtPref.key, "bogus"))
        lib.db.settings().put(Setting(LockFailuresPref.key, "-3"))
        assertEquals(Attempt.Wrong(0), LockSecrets(lib).check("0000"))
        assertEquals(1, lib.prefValue(LockFailuresPref))
    }
}
