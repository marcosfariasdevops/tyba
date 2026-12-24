package io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val KEY_BYTES = 32

/** The one item of a platform's store that holds the vault key. */
public interface VaultKeyItem {
    /** The stored key, or null when there is no item; throws [SecretVaultException] when the store cannot tell. */
    public fun read(): ByteArray?

    /** Stores [key], or returns false and keeps the item another caller stored first; throws [SecretVaultException] on any other failure. */
    public fun add(key: ByteArray): Boolean
}

/** An [AesGcmVault] on [store] under the key [item] holds, made on first use and then kept in memory; [io] runs the store's calls. */
public fun storedKeyVault(store: SecretBackend, item: VaultKeyItem, io: CoroutineDispatcher): SecretVault {
    val lock = Mutex()
    var cached: ByteArray? = null
    return AesGcmVault(store) {
        lock.withLock { cached ?: withContext(io) { item.readOrMake() }.also { cached = it } }
    }
}

private fun VaultKeyItem.readOrMake(): ByteArray {
    read()?.let { return it }
    val key = secureRandom().nextBytes(KEY_BYTES)
    if (add(key)) return key
    // why: the key stored meanwhile may already have sealed something, so it wins over ours
    return read() ?: throw SecretVaultException("the vault key is gone")
}
