package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.KdfParams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RoomBackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tyba
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.exists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewCookiesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyUserPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.IdentityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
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

    private suspend fun TestGraph.raw(key: String): String? = db.settings().get(key)

    private suspend fun TestGraph.assertSealed(key: String, plain: String) {
        val row = assertNotNull(raw(key), key)
        assertTrue(row.startsWith(SEALED_PREFIX), "$key: $row")
        assertFalse(plain in row, key)
    }

    @Test fun withoutAVaultSecretsStayPlainAndTheStateSaysSo() = runTest {
        val lib = testGraph()
        assertNull(lib.prefs.secretStore)
        lib.prefs.set(ProxyPasswordPref, "hunter2")
        assertEquals("hunter2", lib.raw(ProxyPasswordPref.key))
        assertEquals("hunter2", lib.prefs.prefValue(ProxyPasswordPref))
        assertEquals(SecretState(SecretStore.PLAIN), lib.prefs.secretState.first())
    }

    @Test fun withAVaultTheDeviceNamesItsStore() = runTest {
        val lib = testGraph(secretVault = FakeSecretVault(SecretBackend.KEYCHAIN))
        assertEquals(SecretBackend.KEYCHAIN, lib.prefs.secretStore)
        val next = testGraph(secretVault = FakeSecretVault())
        assertEquals(SecretBackend.SYSTEM_KEYRING, next.prefs.secretStore)
    }

    @Test fun withAVaultEverySecretIsSealedAndReadsBack() = runTest {
        val lib = testGraph(secretVault = FakeSecretVault())
        lib.prefs.set(ProxyUserPref, "alice")
        lib.prefs.set(ProxyPasswordPref, "hunter2")
        lib.prefs.set(extensionSecret, "s3cret")
        lib.prefs.set(IdentityPref, "identity-key")
        lib.prefs.set(cookies, session)
        lib.assertSealed(ProxyUserPref.key, "alice")
        lib.assertSealed(ProxyPasswordPref.key, "hunter2")
        lib.assertSealed(extensionSecret.key, "s3cret")
        lib.assertSealed(IdentityPref.key, "identity-key")
        lib.assertSealed(cookies.key, "c00kie")
        assertEquals(session, lib.prefs.prefValue(cookies))
        assertEquals("hunter2", lib.prefs.prefValue(ProxyPasswordPref))
        assertEquals("hunter2", lib.prefs.pref(ProxyPasswordPref).first())
        assertEquals("s3cret", lib.prefs.prefValue(extensionSecret))
        assertEquals(SecretState(SecretStore.SEALED), lib.prefs.secretState.first())
    }

    @Test fun aSettingThatIsNotSecretStaysPlain() = runTest {
        val lib = testGraph(secretVault = FakeSecretVault())
        lib.prefs.set(CommentsBelowPref, !CommentsBelowPref.default)
        assertEquals(CommentsBelowPref.encode(!CommentsBelowPref.default), lib.raw(CommentsBelowPref.key))
    }

    @Test fun theDefaultStillDeletesASealedRow() = runTest {
        val lib = testGraph(secretVault = FakeSecretVault())
        lib.prefs.set(ProxyPasswordPref, "hunter2")
        lib.prefs.set(ProxyPasswordPref, "")
        assertNull(lib.raw(ProxyPasswordPref.key))
    }

    @Test fun prefStateShowsTheOpenedValue() = runBlocking {
        val lib = testGraph(secretVault = FakeSecretVault())
        val state = lib.prefs.prefState(ProxyPasswordPref)
        lib.prefs.set(ProxyPasswordPref, "hunter2")
        assertEquals("hunter2", withTimeout(5_000) { state.first { it.isNotEmpty() } })
    }

    @Test fun aSealedValueOpensOnlyUnderItsOwnKey() = runTest {
        val lib = testGraph(secretVault = FakeSecretVault())
        lib.prefs.set(ProxyPasswordPref, "hunter2")
        lib.db.settings().put(Setting(ProxyUserPref.key, assertNotNull(lib.raw(ProxyPasswordPref.key))))
        assertEquals("", lib.prefs.prefValue(ProxyUserPref))
    }

    @Test fun aLostKeyReadsAsUnsetAndNamesTheKeyThatDidNotOpen() = runTest {
        val vault = FakeSecretVault()
        val lib = testGraph(secretVault = vault)
        lib.prefs.set(ProxyPasswordPref, "hunter2")
        lib.prefs.set(cookies, session)
        vault.loseKey()
        assertEquals(emptyList(), lib.prefs.prefValue(cookies))
        lib.prefs.set(cookies, emptyList())
        assertEquals("", lib.prefs.prefValue(ProxyPasswordPref))
        assertEquals("", lib.prefs.pref(ProxyPasswordPref).first())
        assertEquals(SecretState(SecretStore.SEALED, setOf(ProxyPasswordPref.key)), lib.prefs.secretState.first())
        lib.prefs.set(ProxyPasswordPref, "again")
        assertEquals("again", lib.prefs.prefValue(ProxyPasswordPref))
        assertEquals(SecretState(SecretStore.SEALED), lib.prefs.secretState.first())
    }

    @Test fun withoutTheVaultASealedValueReadsAsUnsetAndIsNeverRewrittenInPlainText() = runTest {
        val db = testDatabase()
        val sealing = testGraph(db = db, secretVault = FakeSecretVault())
        sealing.prefs.set(ProxyPasswordPref, "hunter2")
        val row = sealing.raw(ProxyPasswordPref.key)
        val plain = testGraph(db = db)
        assertEquals("", plain.prefs.prefValue(ProxyPasswordPref))
        assertEquals(SecretState(SecretStore.UNAVAILABLE, withheld = setOf(ProxyPasswordPref.key)), plain.prefs.secretState.first())
        assertFailsWith<SecretVaultException> { plain.prefs.set(ProxyPasswordPref, "other") }
        assertEquals(row, plain.raw(ProxyPasswordPref.key))
    }

    @Test fun aStoreThatFailsNeverLeadsToAPlainWrite() = runTest {
        val vault = FakeSecretVault().apply { available = false }
        val lib = testGraph(secretVault = vault)
        assertFailsWith<SecretVaultException> { lib.prefs.set(ProxyPasswordPref, "hunter2") }
        assertNull(lib.raw(ProxyPasswordPref.key))
        assertEquals(SecretStore.UNAVAILABLE, lib.prefs.secretState.first().store)
        vault.available = true
        lib.prefs.set(ProxyPasswordPref, "hunter2")
        assertEquals(SecretStore.SEALED, lib.prefs.secretState.first().store)
    }

    @Test fun aStoreThatFailsToOpenIsUnavailableAndSaysWhy() = runTest {
        val vault = FakeSecretVault()
        val db = testDatabase()
        testGraph(db = db, secretVault = vault).prefs.set(ProxyPasswordPref, "hunter2")
        vault.available = false
        vault.failure = SecretFailure.LOCKED
        val lib = testGraph(db = db, secretVault = vault)
        assertEquals(SecretState(SecretStore.UNAVAILABLE, failure = SecretFailure.LOCKED, withheld = setOf(ProxyPasswordPref.key)), lib.prefs.secretState.first())
        vault.failure = SecretFailure.NOT_ENTITLED
        assertFailsWith<SecretVaultException> { lib.prefs.set(ProxyUserPref, "alice") }
        assertEquals(SecretFailure.NOT_ENTITLED, lib.prefs.secretState.first().failure)
        vault.available = true
        assertEquals(SecretState(SecretStore.SEALED), lib.prefs.secretState.first())
    }

    @Test fun aVaultSealsThePlainRowsItFinds() = runTest {
        val db = testDatabase()
        val before = testGraph(db = db)
        before.prefs.set(ProxyPasswordPref, "hunter2")
        before.prefs.set(extensionSecret, "s3cret")
        before.prefs.set(cookies, session)
        before.prefs.set(CommentsBelowPref, !CommentsBelowPref.default)
        val lib = testGraph(db = db, secretVault = FakeSecretVault())
        assertEquals(3, lib.prefs.sealPlainSecrets())
        lib.assertSealed(ProxyPasswordPref.key, "hunter2")
        lib.assertSealed(cookies.key, "c00kie")
        assertEquals(session, lib.prefs.prefValue(cookies))
        lib.assertSealed(extensionSecret.key, "s3cret")
        assertEquals("hunter2", lib.prefs.prefValue(ProxyPasswordPref))
        assertEquals("s3cret", lib.prefs.prefValue(extensionSecret))
        assertEquals(CommentsBelowPref.encode(!CommentsBelowPref.default), lib.raw(CommentsBelowPref.key))
        assertEquals(0, lib.prefs.sealPlainSecrets())
    }

    @Test fun withoutAVaultNothingIsSealed() = runTest {
        val lib = testGraph()
        lib.prefs.set(ProxyPasswordPref, "hunter2")
        assertEquals(0, lib.prefs.sealPlainSecrets())
        assertEquals("hunter2", lib.raw(ProxyPasswordPref.key))
    }

    @Test fun sealingLeavesNoPlainCopyInTheDatabaseFiles() = runBlocking {
        val file = tempFile("tyba-secrets", ".db", exists = false)
        val files = listOf(file, file.parent!! / (file.name + "-wal"), file.parent!! / (file.name + "-shm"))
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            val marker = "plain-secret-${Random.nextLong().toULong()}"
            testGraph(db = db).prefs.set(ProxyPasswordPref, marker)
            val lib = testGraph(db = db, secretVault = FakeSecretVault())
            assertEquals(1, lib.prefs.sealPlainSecrets())
            for (f in files.filter { it.exists() }) assertFalse(marker in f.readBytes().decodeToString(), f.name)
            assertEquals(marker, lib.prefs.prefValue(ProxyPasswordPref))
        } finally {
            db.close()
            files.forEach { it.deleteQuietly() }
        }
    }

    @Test fun aScrubThatFailsRunsAgainOnTheNextStart() = runTest {
        val db = testDatabase()
        testGraph(db = db).prefs.set(ProxyPasswordPref, "hunter2")
        val lib = testGraph(db = db, secretVault = FakeSecretVault())
        assertFailsWith<IllegalStateException> { lib.prefs.sealPlainSecrets(scrub = { error("killed before the scrub ended") }) }
        lib.assertSealed(ProxyPasswordPref.key, "hunter2")
        assertTrue(lib.prefs.prefValue(SecretScrubPendingPref))
        val next = testGraph(db = db, secretVault = FakeSecretVault())
        var scrubs = 0
        assertEquals(0, next.prefs.sealPlainSecrets(scrub = { scrubs++ == 0 }))
        assertEquals(1, scrubs)
        assertFalse(next.prefs.prefValue(SecretScrubPendingPref))
        assertEquals(0, next.prefs.sealPlainSecrets(scrub = { scrubs++ == 0 }))
        assertEquals(1, scrubs)
    }

    @Test fun aScrubThatReportsABusyCheckpointStaysPending() = runTest {
        val db = testDatabase()
        testGraph(db = db).prefs.set(ProxyPasswordPref, "hunter2")
        val lib = testGraph(db = db, secretVault = FakeSecretVault())
        assertEquals(1, lib.prefs.sealPlainSecrets(scrub = { false }))
        assertTrue(lib.prefs.prefValue(SecretScrubPendingPref))
    }

    @Test fun aReaderHoldingTheWalKeepsTheScrubPendingUntilItEnds() = runBlocking {
        val file = tempFile("tyba-secrets", ".db", exists = false)
        val files = listOf(file, file.parent!! / (file.name + "-wal"), file.parent!! / (file.name + "-shm"))
        val db = Room.databaseBuilder<TybaDatabase>(file.toString()).tyba()
        try {
            val marker = "plain-secret-${Random.nextLong().toULong()}"
            testGraph(db = db).prefs.set(ProxyPasswordPref, marker)
            val lib = testGraph(db = db, secretVault = FakeSecretVault())
            val reader = BundledSQLiteDriver().open(file.toString())
            try {
                reader.execSQL("BEGIN")
                reader.prepare("SELECT count(*) FROM settings").use { it.step() }
                runCatchingExceptions { lib.prefs.sealPlainSecrets() }
                assertTrue(lib.prefs.prefValue(SecretScrubPendingPref))
                reader.execSQL("COMMIT")
            } finally {
                reader.close()
            }
            assertEquals(0, lib.prefs.sealPlainSecrets())
            assertFalse(lib.prefs.prefValue(SecretScrubPendingPref))
            for (f in files.filter { it.exists() }) assertFalse(marker in f.readBytes().decodeToString(), f.name)
        } finally {
            db.close()
            files.forEach { it.deleteQuietly() }
        }
    }

    @Test fun theStateRecoversOnceTheStoreOpensAgain() = runTest {
        val vault = FakeSecretVault()
        val lib = testGraph(secretVault = vault)
        lib.prefs.set(ProxyUserPref, "alice")
        vault.available = false
        assertFailsWith<SecretVaultException> { lib.prefs.set(ProxyPasswordPref, "hunter2") }
        assertEquals(SecretStore.UNAVAILABLE, lib.prefs.secretState.first().store)
        vault.available = true
        assertEquals("alice", lib.prefs.prefValue(ProxyUserPref))
        assertEquals(SecretStore.SEALED, lib.prefs.secretState.first().store)
    }

    @Test fun aRestoreSkipsOnlyTheSecretsItCannotSealAgain() = runTest {
        val token = extensionSecretPref(SAMPLE_ID, "token")
        val src = testGraph()
        src.prefs.set(extensionSecret, "s3cret")
        src.prefs.set(token, "t0ken")
        val bytes = (src.backup as RoomBackupRepository).export(BackupSection.entries.toSet(), "correct horse", fast)
        val db = testDatabase()
        testGraph(db = db, secretVault = FakeSecretVault()).prefs.set(extensionSecret, "old")
        val plain = testGraph(db = db)
        val result = plain.backup.restore(plain.backup.previewRestore(bytes, "correct horse"))
        assertEquals(listOf(extensionSecret.key), result.skippedSecrets)
        assertEquals("t0ken", plain.prefs.prefValue(token))
        assertTrue(assertNotNull(plain.raw(extensionSecret.key)).startsWith(SEALED_PREFIX))
    }

    @Test fun theSecretsSectionCarriesOpenedValuesAndARestoreSealsThemAgain() = runTest {
        val src = testGraph(secretVault = FakeSecretVault())
        src.prefs.set(extensionSecret, "s3cret")
        val bytes = (src.backup as RoomBackupRepository).export(BackupSection.entries.toSet(), "correct horse", fast)
        val sealing = testGraph(secretVault = FakeSecretVault())
        sealing.backup.restore(sealing.backup.previewRestore(bytes, "correct horse"))
        assertEquals("s3cret", sealing.prefs.prefValue(extensionSecret))
        sealing.assertSealed(extensionSecret.key, "s3cret")
        val plain = testGraph()
        plain.backup.restore(plain.backup.previewRestore(bytes, "correct horse"))
        assertEquals("s3cret", plain.raw(extensionSecret.key))
    }
}
