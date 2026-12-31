package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import io.gitlab.marcosfariasdev.tyba.desktop.awaitLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopDataDir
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
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread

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
private const val LOCK_FILE = "tyba-vault.lock"

// why: the start that holds the lock may be showing the user a prompt to unlock or create the keyring
private const val LOCK_WAIT_MILLIS = 120_000L
private const val BUS_WAIT_MILLIS = 3_000L

/**
 * An [AesGcmVault] whose key is the [keyring]'s item: read once per run, made and stored on first use, never overwritten. [lockFile] lets one
 * start at a time make it ([keyringLockFile]).
 */
internal fun keyringVault(keyring: Keyring, lockFile: File, io: CoroutineDispatcher = Dispatchers.IO, lockWaitMillis: Long = LOCK_WAIT_MILLIS): SecretVault = AesGcmVault(SecretBackend.SYSTEM_KEYRING, KeyringKey(keyring, lockFile, io, lockWaitMillis)::get)

/**
 * The file locked while the key is made: in the user's own [runtimeDir] outside the Flatpak, where every data dir shares one keyring item, and in
 * [dataDir] in the Flatpak, whose runtime dir is private to each run while its keyring file is not, or when [runtimeDir] cannot be written.
 */
internal fun keyringLockFile(inFlatpak: Boolean, runtimeDir: String? = System.getenv("XDG_RUNTIME_DIR"), dataDir: File = desktopDataDir()): File {
    // why: a login without its session (su, some containers) keeps the variable with no such directory, which must not cost the user the store
    val runtime = runtimeDir?.let(::File)?.takeIf { !inFlatpak && it.isAbsolute && it.isDirectory && it.canWrite() }
    return File(runtime ?: dataDir, LOCK_FILE)
}

private class KeyringKey(private val keyring: Keyring, private val lockFile: File, private val io: CoroutineDispatcher, private val lockWaitMillis: Long) {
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

    // why: two first starts would each store a key, and the second would replace the one the first already seals with, so a missing item is looked
    // for again once this start alone may make it. Asking whether it exists shows no prompt, so a locked item still prompts once
    private suspend fun load(): ByteArray = (if (keyring.exists()) stored() else null) ?: alone { stored() ?: make() }

    /** The stored key, or null when there is none. */
    private fun stored(): ByteArray? {
        val text = keyring.lookup()
        if (text == null) {
            // why: lookup also reads null for an item that stays locked; making a new key then would replace it and lose every sealed value
            if (keyring.exists()) throw SecretVaultException("the keyring is locked")
            return null
        }
        val bytes = runCatching { Base64.getDecoder().decode(text) }.getOrNull()
        if (bytes == null || bytes.size != KEY_BYTES) throw SecretVaultException("the keyring item is not a vault key")
        return bytes
    }

    private fun make(): ByteArray = ByteArray(KEY_BYTES).also(SecureRandom()::nextBytes).also { keyring.store(Base64.getEncoder().encodeToString(it)) }

    // why: the file stays, since deleting it would let two starts lock two files of one name
    private suspend fun alone(block: () -> ByteArray): ByteArray = try {
        lockFile.parentFile.mkdirs()
        FileChannel.open(lockFile.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
            channel.awaitLock(lockWaitMillis) ?: throw SecretVaultException("another start is still making the vault key")
            block()
        }
    } catch (e: IOException) {
        throw SecretVaultException("cannot lock $lockFile to make the vault key", e)
    }
}

/**
 * The Linux vault: the vault key is one libsecret item. In the Flatpak libsecret keeps it in the app's own keyring file, encrypted
 * under the master secret the Secret portal hands the app; outside it, the Secret Service (GNOME Keyring, KWallet) holds it.
 * Null, so secret settings stay plain text, when [storeOnBus] finds no such store or libsecret does not load. The app's start waits
 * [busWaitMillis] at most for that answer.
 */
internal fun linuxSecretVault(
    inFlatpak: Boolean = File("/.flatpak-info").exists(),
    storeOnBus: (inFlatpak: Boolean) -> Boolean = ::secretStoreOnBus,
    busWaitMillis: Long = BUS_WAIT_MILLIS,
    keyring: () -> Keyring? = Libsecret::load,
): SecretVault? {
    val found = CompletableFuture<Boolean>()
    // why: a thread of its own, a daemon, so that a bus that never answers holds up neither the start nor the exit
    thread(isDaemon = true, name = "tyba-secret-store-check") { found.complete(storeOnBus(inFlatpak)) }
    // why: no answer is not "no store": taking it for one would write new secrets in plain text, while a vault that then fails refuses them
    val onBus = try {
        found.get(busWaitMillis, TimeUnit.MILLISECONDS)
    } catch (_: TimeoutException) {
        true
    }
    if (!onBus) return null
    return keyring()?.let { keyringVault(it, keyringLockFile(inFlatpak)) }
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
