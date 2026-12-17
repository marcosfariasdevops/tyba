package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

/** A keyring holding at most the one vault key item; [locked] keeps it from being read, as a locked collection whose prompt was dismissed. */
private class InMemoryKeyring(var item: String? = null) : Keyring {
    var locked = false
    var failing = false
    var lookups = 0
    var stores = 0

    override fun lookup(): String? {
        lookups++
        if (failing) throw SecretVaultException("no reply")
        return item.takeUnless { locked }
    }

    override fun exists(): Boolean = item != null

    override fun store(text: String) {
        if (failing) throw SecretVaultException("no reply")
        stores++
        item = text
    }
}

private val AAD = "device.net.proxy.password".encodeToByteArray()

/** The Linux vault: one AES-256 key kept as one keyring item, read once per run, never overwritten. */
class LinuxSecretVaultTest {
    @Test fun theFirstSealMakesTheKeyAndStoresItOnce() = runTest {
        val keyring = InMemoryKeyring()
        val vault = keyringVault(keyring, UnconfinedTestDispatcher(testScheduler))
        val sealed = vault.seal("hunter2".encodeToByteArray(), AAD)
        vault.seal("other".encodeToByteArray(), AAD)
        assertEquals(1, keyring.stores)
        assertEquals(1, keyring.lookups, "the key is read once, so a locked collection prompts once")
        assertEquals(32, Base64.getDecoder().decode(assertNotNull(keyring.item)).size)
        assertContentEquals("hunter2".encodeToByteArray(), vault.open(sealed, AAD))
    }

    @Test fun anotherRunOpensWithTheStoredKey() = runTest {
        val keyring = InMemoryKeyring()
        val sealed = keyringVault(keyring, UnconfinedTestDispatcher(testScheduler)).seal("hunter2".encodeToByteArray(), AAD)
        val next = keyringVault(keyring, UnconfinedTestDispatcher(testScheduler))
        assertContentEquals("hunter2".encodeToByteArray(), next.open(sealed, AAD))
        assertEquals(1, keyring.stores, "the stored key is reused, not replaced")
    }

    @Test fun aLockedKeyIsNeverOverwrittenAndPromptsOnce() = runTest {
        val first = InMemoryKeyring()
        val sealed = keyringVault(first, UnconfinedTestDispatcher(testScheduler)).seal("hunter2".encodeToByteArray(), AAD)
        val keyring = InMemoryKeyring(first.item).apply { locked = true }
        val vault = keyringVault(keyring, UnconfinedTestDispatcher(testScheduler))
        assertFailsWith<SecretVaultException> { vault.open(sealed, AAD) }
        assertFailsWith<SecretVaultException> { vault.seal("x".encodeToByteArray(), AAD) }
        assertEquals(0, keyring.stores)
        assertEquals(first.item, keyring.item)
        assertEquals(1, keyring.lookups, "a dismissed prompt is not shown again this run")
    }

    @Test fun aStoreThatFailsIsNotAskedAgainThisRun() = runTest {
        val keyring = InMemoryKeyring().apply { failing = true }
        val vault = keyringVault(keyring, UnconfinedTestDispatcher(testScheduler))
        assertFailsWith<SecretVaultException> { vault.seal("x".encodeToByteArray(), AAD) }
        keyring.failing = false
        assertFailsWith<SecretVaultException> { vault.seal("x".encodeToByteArray(), AAD) }
        assertEquals(1, keyring.lookups, "a failed store (a dismissed prompt, a service that does not start) is not asked again this run")
        val next = keyringVault(keyring, UnconfinedTestDispatcher(testScheduler))
        val sealed = next.seal("x".encodeToByteArray(), AAD)
        assertContentEquals("x".encodeToByteArray(), next.open(sealed, AAD))
    }

    @Test fun anItemThatIsNotAKeyFails() = runTest {
        val vault = keyringVault(InMemoryKeyring("not a key"), UnconfinedTestDispatcher(testScheduler))
        assertFailsWith<SecretVaultException> { vault.seal("x".encodeToByteArray(), AAD) }
        val short = keyringVault(InMemoryKeyring(Base64.getEncoder().encodeToString(ByteArray(16))), UnconfinedTestDispatcher(testScheduler))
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
        assertEquals(SecretBackend.SYSTEM_KEYRING, keyringVault(InMemoryKeyring()).store)
    }

    @Test fun eachDesktopOsGetsItsOwnStore() {
        val linux = keyringVault(InMemoryKeyring())
        val mac = keyringVault(InMemoryKeyring())
        val windows = keyringVault(InMemoryKeyring())
        val notMac = { error("not macOS") }
        val notWindows = { error("not Windows") }
        assertSame(linux, desktopSecretVault("Linux", mac = notMac, windows = notWindows) { linux })
        assertSame(mac, desktopSecretVault("Mac OS X", mac = { mac }, windows = notWindows) { error("not Linux") })
        assertSame(windows, desktopSecretVault("Windows 11", mac = notMac, windows = { windows }) { error("not Linux") })
        assertNull(desktopSecretVault("FreeBSD", mac = notMac, windows = notWindows) { error("not Linux") })
    }
}
