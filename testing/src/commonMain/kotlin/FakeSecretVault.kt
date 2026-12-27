package io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile

/**
 * A [SecretVault] that keeps what it seals in memory and does no cryptography: the sealed bytes are only a handle.
 * [loseKey] stands for a reset keyring or data restored on another device, [available] for a store that cannot be reached.
 */
public class FakeSecretVault(override val store: SecretBackend = SecretBackend.SYSTEM_KEYRING) : SecretVault {
    private val lock = Mutex()
    private val values = mutableMapOf<Int, Pair<ByteArray, ByteArray>>()
    private var generation = 0

    /** When false, [seal] and [open] throw [SecretVaultException] as a locked or missing store does. */
    @Volatile public var available: Boolean = true

    /** Why the store says it failed while it is not [available]. */
    @Volatile public var failure: SecretFailure = SecretFailure.STORE_FAILED

    /** How many values were sealed. */
    @Volatile public var sealed: Int = 0
        private set

    /** Everything sealed so far no longer opens. */
    public suspend fun loseKey(): Unit = lock.withLock {
        generation++
        values.clear()
    }

    override suspend fun seal(plain: ByteArray, aad: ByteArray): ByteArray = lock.withLock {
        if (!available) throw SecretVaultException("store unavailable", reason = failure)
        val id = ++sealed
        values[id] = aad.copyOf() to plain.copyOf()
        "fake:$generation:$id".encodeToByteArray()
    }

    override suspend fun open(sealed: ByteArray, aad: ByteArray): ByteArray = lock.withLock {
        if (!available) throw SecretVaultException("store unavailable", reason = failure)
        val parts = sealed.decodeToString().split(':')
        val id = parts.getOrNull(2)?.toIntOrNull()
        if (parts.size != 3 || parts[0] != "fake" || parts[1] != generation.toString() || id == null) throw SecretVaultException("does not open", reason = SecretFailure.DOES_NOT_OPEN)
        val (boundTo, plain) = values[id] ?: throw SecretVaultException("does not open", reason = SecretFailure.DOES_NOT_OPEN)
        if (!boundTo.contentEquals(aad)) throw SecretVaultException("does not open", reason = SecretFailure.DOES_NOT_OPEN)
        plain.copyOf()
    }
}
