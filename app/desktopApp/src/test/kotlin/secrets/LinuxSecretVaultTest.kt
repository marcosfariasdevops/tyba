package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.util.Base64
import java.util.concurrent.CountDownLatch
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** A keyring holding at most the one vault key item; [locked] keeps it from being read, as a locked collection whose prompt was dismissed. */
private class InMemoryKeyring(var item: String? = null) : Keyring {
    var locked = false
    var failing = false
    var lookups = 0
    var stores = 0

    /** Runs once, after the first question whether the item exists is answered and before its caller hears of it. */
    var afterFirstExists: () -> Unit = {}

    override fun lookup(): String? {
        lookups++
        if (failing) throw SecretVaultException("no reply")
        return item.takeUnless { locked }
    }

    override fun exists(): Boolean = (item != null).also {
        val then = afterFirstExists
        afterFirstExists = {}
        then()
    }

    override fun store(text: String) {
        if (failing) throw SecretVaultException("no reply")
        stores++
        item = text
    }
}

private val AAD = "device.net.proxy.password".encodeToByteArray()

/** The Linux vault: one AES-256 key kept as one keyring item, read once per run, never overwritten. */
class LinuxSecretVaultTest {
    private val dir = Files.createTempDirectory("tyba-keyring").toFile().also { it.deleteOnExit() }
    private val lockFile = File(dir, "run/key.lock")

    @Test fun theFirstSealMakesTheKeyAndStoresItOnce() = runTest {
        val keyring = InMemoryKeyring()
        val vault = keyringVault(keyring, lockFile, UnconfinedTestDispatcher(testScheduler))
        val sealed = vault.seal("hunter2".encodeToByteArray(), AAD)
        vault.seal("other".encodeToByteArray(), AAD)
        assertEquals(1, keyring.stores)
        assertEquals(1, keyring.lookups, "the key is read once, so a locked collection prompts once")
        assertEquals(32, Base64.getDecoder().decode(assertNotNull(keyring.item)).size)
        assertContentEquals("hunter2".encodeToByteArray(), vault.open(sealed, AAD))
    }

    @Test fun anotherRunOpensWithTheStoredKey() = runTest {
        val keyring = InMemoryKeyring()
        val sealed = keyringVault(keyring, lockFile, UnconfinedTestDispatcher(testScheduler)).seal("hunter2".encodeToByteArray(), AAD)
        val next = keyringVault(keyring, lockFile, UnconfinedTestDispatcher(testScheduler))
        assertContentEquals("hunter2".encodeToByteArray(), next.open(sealed, AAD))
        assertEquals(1, keyring.stores, "the stored key is reused, not replaced")
    }

    @Test fun aLockedKeyIsNeverOverwrittenAndPromptsOnce() = runTest {
        val first = InMemoryKeyring()
        val sealed = keyringVault(first, lockFile, UnconfinedTestDispatcher(testScheduler)).seal("hunter2".encodeToByteArray(), AAD)
        val keyring = InMemoryKeyring(first.item).apply { locked = true }
        val vault = keyringVault(keyring, lockFile, UnconfinedTestDispatcher(testScheduler))
        assertFailsWith<SecretVaultException> { vault.open(sealed, AAD) }
        assertFailsWith<SecretVaultException> { vault.seal("x".encodeToByteArray(), AAD) }
        assertEquals(0, keyring.stores)
        assertEquals(first.item, keyring.item)
        assertEquals(1, keyring.lookups, "a dismissed prompt is not shown again this run")
    }

    @Test fun aStoreThatFailsIsNotAskedAgainThisRun() = runTest {
        val keyring = InMemoryKeyring().apply { failing = true }
        val vault = keyringVault(keyring, lockFile, UnconfinedTestDispatcher(testScheduler))
        assertFailsWith<SecretVaultException> { vault.seal("x".encodeToByteArray(), AAD) }
        keyring.failing = false
        assertFailsWith<SecretVaultException> { vault.seal("x".encodeToByteArray(), AAD) }
        assertEquals(1, keyring.lookups, "a failed store (a dismissed prompt, a service that does not start) is not asked again this run")
        val next = keyringVault(keyring, lockFile, UnconfinedTestDispatcher(testScheduler))
        val sealed = next.seal("x".encodeToByteArray(), AAD)
        assertContentEquals("x".encodeToByteArray(), next.open(sealed, AAD))
    }

    @Test fun aKeyThatAnotherStartMakesMeanwhileIsUsedAndNotReplaced() = runTest {
        val keyring = InMemoryKeyring()
        var sealedByTheOther = ByteArray(0)
        keyring.afterFirstExists = {
            sealedByTheOther = runBlocking { keyringVault(keyring, lockFile, UnconfinedTestDispatcher(testScheduler)).seal("hunter2".encodeToByteArray(), AAD) }
        }
        val vault = keyringVault(keyring, lockFile, UnconfinedTestDispatcher(testScheduler))
        vault.seal("x".encodeToByteArray(), AAD)
        assertContentEquals("hunter2".encodeToByteArray(), vault.open(sealedByTheOther, AAD))
        assertEquals(1, keyring.stores)
    }

    @Test fun noKeyIsMadeWhileAnotherStartHoldsTheLock() = runTest {
        val keyring = InMemoryKeyring()
        lockFile.parentFile.mkdirs()
        FileChannel.open(lockFile.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { held ->
            held.lock()
            val vault = keyringVault(keyring, lockFile, UnconfinedTestDispatcher(testScheduler), lockWaitMillis = 100)
            assertEquals(SecretFailure.STORE_FAILED, assertFailsWith<SecretVaultException> { vault.seal("x".encodeToByteArray(), AAD) }.reason)
        }
        assertEquals(100L, currentTime, "it waits for as long as its limit and no longer")
        assertEquals(0, keyring.stores)
        assertNotNull(keyringVault(keyring, lockFile, UnconfinedTestDispatcher(testScheduler)).seal("x".encodeToByteArray(), AAD))
    }

    /** How often this process has the lock file open; always 0 where the system does not say. */
    private fun lockFileHandles(): Int = File("/proc/self/fd").listFiles().orEmpty().count { runCatching { Files.readSymbolicLink(it.toPath()).toString() }.getOrNull() == lockFile.canonicalPath }

    // why: the time here is virtual, so a wait that kept its thread would run into its limit before the test could cancel it
    @Test fun aCancelledWaitForTheLockEndsAtOnceAndLeavesNothingBehind() = runTest {
        val keyring = InMemoryKeyring()
        val vault = keyringVault(keyring, lockFile, UnconfinedTestDispatcher(testScheduler), lockWaitMillis = 100)
        lockFile.parentFile.mkdirs()
        FileChannel.open(lockFile.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { held ->
            held.lock()
            val handles = lockFileHandles()
            val waiting = launch(start = CoroutineStart.UNDISPATCHED) { vault.seal("x".encodeToByteArray(), AAD) }
            assertTrue(waiting.isActive, "the wait gives its thread back")
            waiting.cancelAndJoin()
            assertEquals(0L, currentTime)
            assertEquals(handles, lockFileHandles())
        }
        assertEquals(0, keyring.stores)
        vault.seal("x".encodeToByteArray(), AAD)
        assertEquals(1, keyring.stores, "neither the file nor the vault is still locked, and giving up is no failure of the store")
    }

    @Test fun aStartThatWaitsForTheLockUsesTheKeyTheOtherOneMade() = runTest {
        val keyring = InMemoryKeyring()
        val vault = keyringVault(keyring, lockFile, UnconfinedTestDispatcher(testScheduler), lockWaitMillis = 1_000)
        lockFile.parentFile.mkdirs()
        val waiting = FileChannel.open(lockFile.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { held ->
            held.lock()
            val seal = async(start = CoroutineStart.UNDISPATCHED) { vault.seal("x".encodeToByteArray(), AAD) }
            advanceTimeBy(900)
            assertTrue(seal.isActive)
            keyring.item = Base64.getEncoder().encodeToString(ByteArray(32))
            seal
        }
        waiting.await()
        assertEquals(0, keyring.stores, "the key the other start made is not replaced")
    }

    @Test fun aLockFileThatCannotBeMadeIsNoStoreAndMakesNoKey() = runTest {
        val keyring = InMemoryKeyring()
        val file = File(dir, "file").apply { writeText("") }
        assertFailsWith<SecretVaultException> { keyringVault(keyring, File(file, "key.lock"), UnconfinedTestDispatcher(testScheduler)).seal("x".encodeToByteArray(), AAD) }
        assertEquals(0, keyring.stores)
    }

    // why: outside the Flatpak every data dir of the user shares one keyring item, so the lock is the user's too
    @Test fun theLockIsSharedByEveryStartThatSharesTheKeyringItem() {
        val data = File("/home/u/.local/share/tyba")
        assertEquals(File(dir, "tyba-vault.lock"), keyringLockFile(inFlatpak = false, runtimeDir = dir.path, dataDir = data))
        assertEquals(File(data, "tyba-vault.lock"), keyringLockFile(inFlatpak = false, runtimeDir = null, dataDir = data))
        assertEquals(File(data, "tyba-vault.lock"), keyringLockFile(inFlatpak = false, runtimeDir = "", dataDir = data))
        assertEquals(File(data, "tyba-vault.lock"), keyringLockFile(inFlatpak = true, runtimeDir = dir.path, dataDir = data))
    }

    @Test fun aRuntimeDirThatCannotBeUsedLeavesTheLockInTheDataDir() {
        val data = File("/home/u/.local/share/tyba")
        val file = File(dir, "file").apply { writeText("") }
        for (unusable in listOf(File(dir, "missing").path, file.path, ".")) {
            assertEquals(File(data, "tyba-vault.lock"), keyringLockFile(inFlatpak = false, runtimeDir = unusable, dataDir = data), unusable)
        }
    }

    // why: taking a slow bus for no store would write new secrets in plain text
    @Test fun aBusThatDoesNotAnswerInTimeKeepsTheVault() {
        val answer = CountDownLatch(1)
        try {
            val vault = linuxSecretVault(
                inFlatpak = false,
                storeOnBus = {
                    answer.await()
                    false
                },
                busWaitMillis = 50,
                keyring = { InMemoryKeyring() },
            )
            assertNotNull(vault)
        } finally {
            answer.countDown()
        }
    }

    @Test fun anItemThatIsNotAKeyFails() = runTest {
        val vault = keyringVault(InMemoryKeyring("not a key"), lockFile, UnconfinedTestDispatcher(testScheduler))
        assertFailsWith<SecretVaultException> { vault.seal("x".encodeToByteArray(), AAD) }
        val short = keyringVault(InMemoryKeyring(Base64.getEncoder().encodeToString(ByteArray(16))), lockFile, UnconfinedTestDispatcher(testScheduler))
        assertFailsWith<SecretVaultException> { short.seal("x".encodeToByteArray(), AAD) }
    }

    @Test fun noStoreOnTheBusMeansNoVault() {
        assertNull(linuxSecretVault(inFlatpak = false, storeOnBus = { false }, keyring = { InMemoryKeyring() }))
        assertNull(linuxSecretVault(inFlatpak = true, storeOnBus = { false }, keyring = { InMemoryKeyring() }))
    }

    @Test fun noLibsecretMeansNoVault() {
        assertNull(linuxSecretVault(inFlatpak = false, storeOnBus = { true }, keyring = { null }))
    }

    @Test fun theFlatpakAsksThePortalAndTheHostAsksTheSecretService() {
        val asked = mutableListOf<Boolean>()
        assertNotNull(linuxSecretVault(inFlatpak = true, storeOnBus = { asked.add(it) }, keyring = { InMemoryKeyring() }))
        assertNotNull(linuxSecretVault(inFlatpak = false, storeOnBus = { asked.add(it) }, keyring = { InMemoryKeyring() }))
        assertEquals(listOf(true, false), asked)
    }

    @Test fun reportsTheSystemKeyring() {
        assertEquals(SecretBackend.SYSTEM_KEYRING, keyringVault(InMemoryKeyring(), lockFile).store)
    }

    @Test fun eachDesktopOsGetsItsOwnStore() {
        val linux = keyringVault(InMemoryKeyring(), lockFile)
        val mac = keyringVault(InMemoryKeyring(), lockFile)
        val windows = keyringVault(InMemoryKeyring(), lockFile)
        val notMac = { error("not macOS") }
        val notWindows = { error("not Windows") }
        assertSame(linux, desktopSecretVault(DesktopOs.LINUX, mac = notMac, windows = notWindows) { linux })
        assertSame(mac, desktopSecretVault(DesktopOs.MACOS, mac = { mac }, windows = notWindows) { error("not Linux") })
        assertSame(windows, desktopSecretVault(DesktopOs.WINDOWS, mac = notMac, windows = { windows }) { error("not Linux") })
        assertNull(desktopSecretVault(DesktopOs.OTHER, mac = notMac, windows = notWindows) { error("not Linux") })
    }
}
