package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.AesGcmVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBus
import org.freedesktop.dbus.interfaces.Properties
import java.io.File
import java.security.SecureRandom
import java.util.Base64

/** The keyring item that holds the vault key, as Base64 text; each call may block on D-Bus or a prompt. */
internal interface Keyring {
    /** The item's text; null when there is none, or it stays locked (a dismissed prompt). Throws [SecretVaultException] when the store fails. */
    fun lookup(): String?

    /** Whether the item exists, locked or not, without unlocking it. */
    fun exists(): Boolean

    /** Writes the item. Throws [SecretVaultException] when the store fails. */
    fun store(text: String)
}

private const val KEY_BYTES = 32
private const val PORTAL = "org.freedesktop.portal.Desktop"
private const val PORTAL_PATH = "/org/freedesktop/portal/desktop"
private const val SECRET_PORTAL = "org.freedesktop.portal.Secret"
private const val SECRET_SERVICE = "org.freedesktop.secrets"

/** An [AesGcmVault] whose key is the [keyring]'s item: read once per run, made and stored on first use, never overwritten. */
internal fun keyringVault(keyring: Keyring, io: CoroutineDispatcher = Dispatchers.IO): SecretVault = AesGcmVault(SecretBackend.SYSTEM_KEYRING, KeyringKey(keyring, io)::get)

private class KeyringKey(private val keyring: Keyring, private val io: CoroutineDispatcher) {
    private val lock = Mutex()
    private var key: ByteArray? = null
    private var failure: SecretVaultException? = null

    suspend fun get(): ByteArray = lock.withLock {
        key ?: run {
            // why: a store that failed once (a dismissed prompt, a locked item, a Secret Service that does not start) stays failed for this
            // run, so the prompt shows once and no D-Bus timeout is waited out again on every secret setting; the next run asks again
            failure?.let { throw SecretVaultException("the keyring failed earlier this run", it) }
            try {
                withContext(io) { load() }.also { key = it }
            } catch (e: SecretVaultException) {
                failure = e
                throw e
            }
        }
    }

    private fun load(): ByteArray {
        keyring.lookup()?.let { text ->
            val bytes = runCatching { Base64.getDecoder().decode(text) }.getOrNull()
            if (bytes == null || bytes.size != KEY_BYTES) throw SecretVaultException("the keyring item is not a vault key")
            return bytes
        }
        // why: lookup also reads null for an item that stays locked; making a new key then would replace it and lose every sealed value
        if (keyring.exists()) throw SecretVaultException("the keyring is locked")
        return ByteArray(KEY_BYTES).also(SecureRandom()::nextBytes).also { keyring.store(Base64.getEncoder().encodeToString(it)) }
    }
}

/**
 * The Linux vault: the vault key is one libsecret item. In the Flatpak libsecret keeps it in the app's own keyring file, encrypted
 * under the master secret the Secret portal hands the app; outside it, the Secret Service (GNOME Keyring, KWallet) holds it.
 * Null, so secret settings stay plain text, when [storeOnBus] finds no such store or libsecret does not load.
 */
internal fun linuxSecretVault(
    inFlatpak: Boolean = File("/.flatpak-info").exists(),
    storeOnBus: (inFlatpak: Boolean) -> Boolean = ::secretStoreOnBus,
    keyring: () -> Keyring? = Libsecret::load,
): SecretVault? {
    if (!storeOnBus(inFlatpak)) return null
    return keyring()?.let(::keyringVault)
}

/** Whether the session bus has a secret store: the Secret portal (with a backend) in the Flatpak, the Secret Service, running or activatable, outside. */
internal fun secretStoreOnBus(inFlatpak: Boolean): Boolean = runCatching {
    DBusConnectionBuilder.forSessionBus().withShared(false).build().use { bus ->
        if (inFlatpak) {
            // why: the portal exports the Secret interface only when a backend implements it, so reading its version fails without one
            bus.getRemoteObject(PORTAL, PORTAL_PATH, Properties::class.java).Get<Any?>(SECRET_PORTAL, "version") != null
        } else {
            val dbus = bus.getRemoteObject("org.freedesktop.DBus", "/org/freedesktop/DBus", DBus::class.java)
            dbus.NameHasOwner(SECRET_SERVICE) || SECRET_SERVICE in dbus.ListActivatableNames()
        }
    }
}.getOrDefault(false)
