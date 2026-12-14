package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewCookiesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyUserPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.IdentityPref
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SecretSettingsTest {
    private val extensionSecret = extensionSecretPref(SAMPLE_ID, "password")
    private val cookies = webViewCookiesPref(SAMPLE_ID)
    private val session = listOf(WebViewCookie("sid", "c00kie", "example.org"))
    private val fast = KdfParams(iterations = 1, memoryKiB = 8, parallelism = 1)

    private suspend fun Library.raw(key: String): String? = db.settings().get(key)

    private suspend fun Library.assertSealed(key: String, plain: String) {
        val row = assertNotNull(raw(key), key)
        assertTrue(row.startsWith(SEALED_PREFIX), "$key: $row")
        assertFalse(plain in row, key)
    }

    @Test fun withoutAVaultSecretsStayPlainAndTheStateSaysSo() = runTest {
        val lib = testLibrary()
        lib.set(ProxyPasswordPref, "hunter2")
        assertEquals("hunter2", lib.raw(ProxyPasswordPref.key))
        assertEquals("hunter2", lib.prefValue(ProxyPasswordPref))
        assertEquals(SecretState(SecretStore.PLAIN), lib.secretState.first())
    }

    @Test fun withAVaultEverySecretIsSealedAndReadsBack() = runTest {
        val lib = testLibrary(secretVault = FakeSecretVault())
        lib.set(ProxyUserPref, "alice")
        lib.set(ProxyPasswordPref, "hunter2")
        lib.set(extensionSecret, "s3cret")
        lib.set(IdentityPref, "identity-key")
        lib.set(cookies, session)
        lib.assertSealed(ProxyUserPref.key, "alice")
        lib.assertSealed(ProxyPasswordPref.key, "hunter2")
        lib.assertSealed(extensionSecret.key, "s3cret")
        lib.assertSealed(IdentityPref.key, "identity-key")
        lib.assertSealed(cookies.key, "c00kie")
        assertEquals(session, lib.prefValue(cookies))
        assertEquals("hunter2", lib.prefValue(ProxyPasswordPref))
        assertEquals("hunter2", lib.pref(ProxyPasswordPref).first())
        assertEquals("s3cret", lib.prefValue(extensionSecret))
        assertEquals(SecretState(SecretStore.SEALED), lib.secretState.first())
    }

    @Test fun aSettingThatIsNotSecretStaysPlain() = runTest {
        val lib = testLibrary(secretVault = FakeSecretVault())
        lib.set(CommentsBelowPref, !CommentsBelowPref.default)
        assertEquals(CommentsBelowPref.encode(!CommentsBelowPref.default), lib.raw(CommentsBelowPref.key))
    }

    @Test fun theDefaultStillDeletesASealedRow() = runTest {
        val lib = testLibrary(secretVault = FakeSecretVault())
        lib.set(ProxyPasswordPref, "hunter2")
        lib.set(ProxyPasswordPref, "")
        assertNull(lib.raw(ProxyPasswordPref.key))
    }

    @Test fun prefStateShowsTheOpenedValue() = runBlocking {
        val lib = testLibrary(secretVault = FakeSecretVault())
        val state = lib.prefState(ProxyPasswordPref)
        lib.set(ProxyPasswordPref, "hunter2")
        assertEquals("hunter2", withTimeout(5_000) { state.first { it.isNotEmpty() } })
    }

    @Test fun aSealedValueOpensOnlyUnderItsOwnKey() = runTest {
        val lib = testLibrary(secretVault = FakeSecretVault())
        lib.set(ProxyPasswordPref, "hunter2")
        lib.db.settings().put(Setting(ProxyUserPref.key, assertNotNull(lib.raw(ProxyPasswordPref.key))))
        assertEquals("", lib.prefValue(ProxyUserPref))
    }

    @Test fun aLostKeyReadsAsUnsetAndNamesTheKeyThatDidNotOpen() = runTest {
        val vault = FakeSecretVault()
        val lib = testLibrary(secretVault = vault)
        lib.set(ProxyPasswordPref, "hunter2")
        lib.set(cookies, session)
        vault.loseKey()
        assertEquals(emptyList(), lib.prefValue(cookies))
        lib.set(cookies, emptyList())
        assertEquals("", lib.prefValue(ProxyPasswordPref))
        assertEquals("", lib.pref(ProxyPasswordPref).first())
        assertEquals(SecretState(SecretStore.SEALED, setOf(ProxyPasswordPref.key)), lib.secretState.first())
        lib.set(ProxyPasswordPref, "again")
        assertEquals("again", lib.prefValue(ProxyPasswordPref))
        assertEquals(SecretState(SecretStore.SEALED), lib.secretState.first())
    }

    @Test fun withoutTheVaultASealedValueReadsAsUnsetAndIsNeverRewrittenInPlainText() = runTest {
        val db = testDatabase()
        val sealing = testLibrary(db = db, secretVault = FakeSecretVault())
        sealing.set(ProxyPasswordPref, "hunter2")
        val row = sealing.raw(ProxyPasswordPref.key)
        val plain = testLibrary(db = db)
        assertEquals("", plain.prefValue(ProxyPasswordPref))
        assertEquals(SecretState(SecretStore.UNAVAILABLE, setOf(ProxyPasswordPref.key)), plain.secretState.first())
        assertFailsWith<SecretVaultException> { plain.set(ProxyPasswordPref, "other") }
        assertEquals(row, plain.raw(ProxyPasswordPref.key))
    }

    @Test fun aStoreThatFailsNeverLeadsToAPlainWrite() = runTest {
        val vault = FakeSecretVault().apply { available = false }
        val lib = testLibrary(secretVault = vault)
        assertFailsWith<SecretVaultException> { lib.set(ProxyPasswordPref, "hunter2") }
        assertNull(lib.raw(ProxyPasswordPref.key))
        assertEquals(SecretStore.UNAVAILABLE, lib.secretState.first().store)
        vault.available = true
        lib.set(ProxyPasswordPref, "hunter2")
        assertEquals(SecretStore.SEALED, lib.secretState.first().store)
    }

    @Test fun aVaultSealsThePlainRowsItFinds() = runTest {
        val db = testDatabase()
        val before = testLibrary(db = db)
        before.set(ProxyPasswordPref, "hunter2")
        before.set(extensionSecret, "s3cret")
        before.set(cookies, session)
        before.set(CommentsBelowPref, !CommentsBelowPref.default)
        val lib = testLibrary(db = db, secretVault = FakeSecretVault())
        assertEquals(3, lib.sealPlainSecrets())
        lib.assertSealed(ProxyPasswordPref.key, "hunter2")
        lib.assertSealed(cookies.key, "c00kie")
        assertEquals(session, lib.prefValue(cookies))
        lib.assertSealed(extensionSecret.key, "s3cret")
        assertEquals("hunter2", lib.prefValue(ProxyPasswordPref))
        assertEquals("s3cret", lib.prefValue(extensionSecret))
        assertEquals(CommentsBelowPref.encode(!CommentsBelowPref.default), lib.raw(CommentsBelowPref.key))
        assertEquals(0, lib.sealPlainSecrets())
    }

    @Test fun withoutAVaultNothingIsSealed() = runTest {
        val lib = testLibrary()
        lib.set(ProxyPasswordPref, "hunter2")
        assertEquals(0, lib.sealPlainSecrets())
        assertEquals("hunter2", lib.raw(ProxyPasswordPref.key))
    }

    @Test fun sealingLeavesNoPlainCopyInTheDatabaseFiles() = runBlocking {
        val file = File.createTempFile("tyba-secrets", ".db").also { it.delete() }
        val files = listOf(file, File("${file.path}-wal"), File("${file.path}-shm"))
        val db = Room.databaseBuilder<TybaDatabase>(file.path).tyba()
        try {
            val marker = "plain-secret-${Random.nextLong().toULong()}"
            testLibrary(db = db).set(ProxyPasswordPref, marker)
            val lib = testLibrary(db = db, secretVault = FakeSecretVault())
            assertEquals(1, lib.sealPlainSecrets())
            for (f in files.filter { it.exists() }) assertFalse(marker in String(f.readBytes(), Charsets.ISO_8859_1), f.name)
            assertEquals(marker, lib.prefValue(ProxyPasswordPref))
        } finally {
            db.close()
            files.forEach { it.delete() }
        }
    }

    @Test fun aScrubThatFailsRunsAgainOnTheNextStart() = runTest {
        val db = testDatabase()
        testLibrary(db = db).set(ProxyPasswordPref, "hunter2")
        val lib = testLibrary(db = db, secretVault = FakeSecretVault())
        assertFailsWith<IllegalStateException> { lib.sealPlainSecrets(scrub = { error("killed before the scrub ended") }) }
        lib.assertSealed(ProxyPasswordPref.key, "hunter2")
        assertTrue(lib.prefValue(SecretScrubPendingPref))
        val next = testLibrary(db = db, secretVault = FakeSecretVault())
        var scrubs = 0
        assertEquals(0, next.sealPlainSecrets(scrub = { scrubs++ == 0 }))
        assertEquals(1, scrubs)
        assertFalse(next.prefValue(SecretScrubPendingPref))
        assertEquals(0, next.sealPlainSecrets(scrub = { scrubs++ == 0 }))
        assertEquals(1, scrubs)
    }

    @Test fun aScrubThatReportsABusyCheckpointStaysPending() = runTest {
        val db = testDatabase()
        testLibrary(db = db).set(ProxyPasswordPref, "hunter2")
        val lib = testLibrary(db = db, secretVault = FakeSecretVault())
        assertEquals(1, lib.sealPlainSecrets(scrub = { false }))
        assertTrue(lib.prefValue(SecretScrubPendingPref))
    }

    @Test fun aReaderHoldingTheWalKeepsTheScrubPendingUntilItEnds() = runBlocking {
        val file = File.createTempFile("tyba-secrets", ".db").also { it.delete() }
        val files = listOf(file, File("${file.path}-wal"), File("${file.path}-shm"))
        val db = Room.databaseBuilder<TybaDatabase>(file.path).tyba()
        try {
            val marker = "plain-secret-${Random.nextLong().toULong()}"
            testLibrary(db = db).set(ProxyPasswordPref, marker)
            val lib = testLibrary(db = db, secretVault = FakeSecretVault())
            val reader = BundledSQLiteDriver().open(file.path)
            try {
                reader.execSQL("BEGIN")
                reader.prepare("SELECT count(*) FROM settings").use { it.step() }
                runCatching { lib.sealPlainSecrets() }
                assertTrue(lib.prefValue(SecretScrubPendingPref))
                reader.execSQL("COMMIT")
            } finally {
                reader.close()
            }
            assertEquals(0, lib.sealPlainSecrets())
            assertFalse(lib.prefValue(SecretScrubPendingPref))
            for (f in files.filter { it.exists() }) assertFalse(marker in String(f.readBytes(), Charsets.ISO_8859_1), f.name)
        } finally {
            db.close()
            files.forEach { it.delete() }
        }
    }

    @Test fun theStateRecoversOnceTheStoreOpensAgain() = runTest {
        val vault = FakeSecretVault()
        val lib = testLibrary(secretVault = vault)
        lib.set(ProxyUserPref, "alice")
        vault.available = false
        assertFailsWith<SecretVaultException> { lib.set(ProxyPasswordPref, "hunter2") }
        assertEquals(SecretStore.UNAVAILABLE, lib.secretState.first().store)
        vault.available = true
        assertEquals("alice", lib.prefValue(ProxyUserPref))
        assertEquals(SecretStore.SEALED, lib.secretState.first().store)
    }

    @Test fun aRestoreSkipsOnlyTheSecretsItCannotSealAgain() = runTest {
        val token = extensionSecretPref(SAMPLE_ID, "token")
        val src = testLibrary()
        src.set(extensionSecret, "s3cret")
        src.set(token, "t0ken")
        val bytes = RoomBackupRepository(src).export(BackupSection.entries.toSet(), "correct horse", fast)
        val db = testDatabase()
        testLibrary(db = db, secretVault = FakeSecretVault()).set(extensionSecret, "old")
        val plain = testLibrary(db = db)
        val result = plain.backup.restore(plain.backup.previewRestore(bytes, "correct horse"))
        assertEquals(listOf(extensionSecret.key), result.skippedSecrets)
        assertEquals("t0ken", plain.prefValue(token))
        assertTrue(assertNotNull(plain.raw(extensionSecret.key)).startsWith(SEALED_PREFIX))
    }

    @Test fun theSecretsSectionCarriesOpenedValuesAndARestoreSealsThemAgain() = runTest {
        val src = testLibrary(secretVault = FakeSecretVault())
        src.set(extensionSecret, "s3cret")
        val bytes = RoomBackupRepository(src).export(BackupSection.entries.toSet(), "correct horse", fast)
        val sealing = testLibrary(secretVault = FakeSecretVault())
        sealing.backup.restore(sealing.backup.previewRestore(bytes, "correct horse"))
        assertEquals("s3cret", sealing.prefValue(extensionSecret))
        sealing.assertSealed(extensionSecret.key, "s3cret")
        val plain = testLibrary()
        plain.backup.restore(plain.backup.previewRestore(bytes, "correct horse"))
        assertEquals("s3cret", plain.raw(extensionSecret.key))
    }
}
