package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.SEALED_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.SecretStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.secretState
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** This device's identity while the secret store fails (docs/sync.md, ADR 0023). */
class OwnIdentityTest {
    private suspend fun TybaDatabase.identityRow(): String? = settings().get(IdentityPref.key)

    /** The next run of the app on the same database. */
    private fun next(db: TybaDatabase, vault: FakeSecretVault?): TestGraph = testGraph(db = db, secretVault = vault, syncSockets = FakeSyncSockets())

    @Test fun aStoreThatFailsLeavesAnIdentityForThisRunAndNoKeyInTheDatabase() = runTest {
        val db = testDatabase()
        val lib = next(db, FakeSecretVault().apply { available = false })
        val me = lib.deviceSync.identity()
        assertEquals(me.id, lib.deviceSync.identity().id)
        assertEquals(me.id, lib.deviceSync.deviceId())
        assertTrue(lib.deviceSync.temporaryIdentity.value)
        assertNull(db.identityRow())
        assertTrue(db.settings().list().none { me.encode() in it.value || me.encode().substringBefore('.') in it.value })
        assertEquals(SecretStore.UNAVAILABLE, lib.prefs.secretState.first().store)
    }

    @Test fun theIdentityOfThisRunIsSealedOnceTheStoreAnswers() = runTest {
        val db = testDatabase()
        val vault = FakeSecretVault().apply { available = false }
        val lib = next(db, vault)
        val me = lib.deviceSync.identity().id
        vault.available = true
        assertEquals(me, lib.deviceSync.identity().id)
        assertFalse(lib.deviceSync.temporaryIdentity.value)
        assertTrue(assertNotNull(db.identityRow()).startsWith(SEALED_PREFIX))
        assertEquals(me, next(db, vault).deviceSync.identity().id)
    }

    @Test fun aSealedIdentityTheStoreCannotOpenNowIsKeptAndComesBack() = runTest {
        val db = testDatabase()
        val vault = FakeSecretVault()
        val me = next(db, vault).deviceSync.identity().id
        val row = db.identityRow()
        vault.available = false
        val locked = next(db, vault)
        assertNotEquals(me, locked.deviceSync.identity().id)
        assertEquals(row, db.identityRow())
        // why: what this run records still belongs to this device
        assertEquals(me, locked.deviceSync.deviceId())
        vault.available = true
        assertEquals(me, locked.deviceSync.identity().id)
        assertEquals(row, db.identityRow())
        assertFalse(locked.deviceSync.temporaryIdentity.value)
    }

    @Test fun aSealedIdentityIsKeptWhenThisDeviceHasNoStoreAnyMore() = runTest {
        val db = testDatabase()
        val me = next(db, FakeSecretVault()).deviceSync.identity().id
        val row = db.identityRow()
        val without = next(db, null)
        assertEquals(me, without.deviceSync.deviceId())
        assertTrue(without.deviceSync.temporaryIdentity.value)
        assertEquals(row, db.identityRow())
    }

    @Test fun aSealedIdentityWhoseKeyIsLostIsReplaced() = runTest {
        val db = testDatabase()
        val vault = FakeSecretVault()
        val me = next(db, vault).deviceSync.identity().id
        vault.loseKey()
        val lib = next(db, vault)
        val now = lib.deviceSync.identity().id
        assertNotEquals(me, now)
        assertEquals(now, lib.deviceSync.deviceId())
        assertFalse(lib.deviceSync.temporaryIdentity.value)
        assertEquals(now, next(db, vault).deviceSync.identity().id)
    }

    @Test fun everyRunWithoutTheStoreRecordsUnderOneDevice() = runTest {
        val db = testDatabase()
        val vault = FakeSecretVault().apply {
            available = false
            failure = SecretFailure.NOT_ENTITLED
        }
        val first = next(db, vault).deviceSync.deviceId()
        val second = next(db, vault)
        assertEquals(first, second.deviceSync.deviceId())
        assertEquals(first, second.koin.get<ThisDevice>().idAndName().first)
    }

    // why: a peer would pair with a key that is gone at the next start
    @Test fun nothingSyncsOrPairsUnderAnIdentityThatIsNotStored() = runBlocking {
        val sockets = FakeSyncSockets()
        val vault = FakeSecretVault().apply { available = false }
        val lib = testGraph(secretVault = vault, syncSockets = sockets)
        val sync = lib.deviceSync
        try {
            withTimeout(10_000) {
                sync.start()
                assertFalse(sync.isRunning)
                sync.openPairing()
                assertEquals(PairingState.Failed(PairingFailure.SECRET_STORE), sync.pairing.value)
                sync.closePairing()
                sync.pairTo("192.0.2.1:$SYNC_PORT")
                assertEquals(PairingState.Failed(PairingFailure.SECRET_STORE), sync.pairing.value)
                assertEquals(emptyList(), sockets.listened)
            }
        } finally {
            lib.stop()
            lib.db.close()
        }
    }

    @Test fun syncStartsOnceTheIdentityIsStored() = runBlocking {
        val vault = FakeSecretVault().apply { available = false }
        val lib = testGraph(secretVault = vault, syncSockets = FakeSyncSockets())
        val sync = lib.deviceSync
        lib.prefs.set(SyncOnPref, true)
        val job = launch { lib.startup.runDeviceSync() }
        try {
            withTimeout(10_000) {
                sync.temporaryIdentity.first { it }
                assertFalse(sync.isRunning)
                vault.available = true
                sync.identity()
                assertEquals(SYNC_PORT, sync.boundPort.first { it != null })
            }
        } finally {
            job.cancel()
            sync.stop()
            lib.stop()
            lib.db.close()
        }
    }

    // why: pairing starts the server itself while sync is off, and storing the identity then must not stop it under the open dialog
    @Test fun storingTheIdentityLeavesPairingOpenWhileSyncIsOff() = runBlocking {
        val vault = FakeSecretVault().apply { available = false }
        val lib = testGraph(secretVault = vault, syncSockets = FakeSyncSockets())
        val sync = lib.deviceSync
        val job = launch { lib.startup.runDeviceSync() }
        try {
            withTimeout(10_000) {
                sync.identity()
                assertTrue(sync.temporaryIdentity.value)
                // why: the start-up's collector first stops sync because it is off, which must be over before pairing starts it
                delay(500)
                vault.available = true
                sync.openPairing()
                assertEquals(SYNC_PORT, sync.boundPort.first { it != null })
                // why: long enough for the start-up's collector to see the identity
                delay(500)
                assertTrue(sync.isRunning)
            }
        } finally {
            job.cancel()
            sync.stop()
            lib.stop()
            lib.db.close()
        }
    }
}
