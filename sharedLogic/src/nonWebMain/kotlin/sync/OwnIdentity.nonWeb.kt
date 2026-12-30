package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.SecretRead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.optionalStringPref
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile

internal val IdentityPref = optionalStringPref("device.sync.identity", PrefScope.DEVICE)

/** The id of [IdentityPref]'s identity, public and in the open, so rows are written under it while the secret store withholds the key. */
internal val DeviceIdPref: Pref<String?> = optionalStringPref("device.sync.id", PrefScope.DEVICE)

/**
 * This device's identity over the secret settings (ADR 0023), made on first use. While the secret store fails there is one for this run only,
 * in memory: its key is never written in the open, and a sealed identity the store withholds is never replaced. Each use asks the store again.
 */
internal class OwnIdentity(private val prefs: PrefStore, private val store: SyncStore) {
    private val lock = Mutex()

    private val _kept = MutableStateFlow<DeviceIdentity?>(null)

    /** The identity in the database, once a use of it found it or put it there. */
    val kept: StateFlow<DeviceIdentity?> = _kept.asStateFlow()
    private var made: DeviceIdentity? = null

    private val _temporary = MutableStateFlow(false)

    /** Whether the last use found no store for the identity, so it lasts for this run only. */
    val temporary: StateFlow<Boolean> = _temporary.asStateFlow()

    /** The id of this device once something asked for it, without a wait. */
    @Volatile var knownId: String? = null
        private set

    /** The identity in the database, or null while the secret store withholds it or cannot take it. */
    suspend fun stored(): DeviceIdentity? = kept.value ?: lock.withLock { kept.value ?: load() }

    /** [stored], or the one for this run. */
    suspend fun current(): DeviceIdentity = stored() ?: lock.withLock { kept.value ?: temporary() }

    /** The id this device writes its rows under, the same in every run, with or without the secret store. */
    suspend fun id(): String {
        val me = stored()?.id ?: prefs.prefValue(DeviceIdPref) ?: store.deviceId() ?: current().id.also { prefs.set(DeviceIdPref, it) }
        knownId = me
        return me
    }

    private suspend fun load(): DeviceIdentity? {
        val row = prefs.secrets.read(IdentityPref.key)
        val identity = (row as? SecretRead.Value)?.let { DeviceIdentity.decode(it.text) } ?: if (row == SecretRead.Withheld) null else seal(temporary())
        _temporary.value = identity == null
        if (identity == null) return null
        if (prefs.prefValue(DeviceIdPref) != identity.id) prefs.set(DeviceIdPref, identity.id)
        made = null
        knownId = identity.id
        _kept.value = identity
        return identity
    }

    private suspend fun seal(identity: DeviceIdentity): DeviceIdentity? = try {
        prefs.set(IdentityPref, identity.encode())
        identity
    } catch (_: SecretVaultException) {
        null
    }

    private fun temporary(): DeviceIdentity = made ?: DeviceIdentity.generate().also { made = it }
}
