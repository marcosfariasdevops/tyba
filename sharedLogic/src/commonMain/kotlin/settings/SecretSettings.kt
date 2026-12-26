package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import androidx.room.PooledConnection
import androidx.room.execSQL
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SettingsDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.isSecretKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.secretRefusal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlin.io.encoding.Base64

/** A stored value sealed by the [SecretVault]: this, then the sealed bytes in Base64. The number is the format's version (ADR 0023). */
internal const val SEALED_PREFIX: String = "sealed:1:"

private const val OPENED_CACHE = 64

/** Set in the transaction that seals plain rows, cleared once a checkpoint that was not busy and a VACUUM ran: until then each start scrubs again. */
internal val SecretScrubPendingPref: Pref<Boolean> = boolPref("device.secrets.scrubPending", PrefScope.DEVICE, false)

/** Where this device keeps its secret settings (ADR 0023). */
public enum class SecretStore {
    /** Sealed with a key from the platform's secret store. */
    SEALED,

    /** This device has no secret store: plain text in the database, guarded only by the platform's file isolation. */
    PLAIN,

    /** The store failed, or sealed values exist and this device has no store: they read as unset and a secret write fails rather than go in plain text. */
    UNAVAILABLE,
}

/**
 * [store], and the secret settings whose sealed value does not open (a lost key): they read as unset until the user signs in or imports again.
 * [failure] is what the store last failed with, while it is [SecretStore.UNAVAILABLE] and this device has one. [withheld] are those the store
 * cannot be asked for now: they read as unset too, and may open later, so nothing asks the user to enter them again.
 */
public data class SecretState(val store: SecretStore, val unreadable: Set<String> = emptySet(), val failure: SecretFailure? = null, val withheld: Set<String> = emptySet())

/** What a secret setting's row holds, for a caller that must not take a value the store withholds for one that is not there. */
internal sealed interface SecretRead {
    data object Unset : SecretRead

    class Value(val text: String) : SecretRead

    /** Sealed, and no key opens it any more. */
    data object Lost : SecretRead

    /** Sealed, and the store cannot be asked now: the value may open later. */
    data object Withheld : SecretRead
}

/** Where this device keeps its secret settings, for a screen to show. */
public val PrefStore.secretState: Flow<SecretState> get() = secrets.state()

/** The vault's store, for a screen to name it; null when this device has no vault. */
public val PrefStore.secretStore: SecretBackend? get() = secrets.store

/**
 * The settings table with secret keys ([isSecretKey]) sealed by [vault], below [Pref]: reads open, writes seal (ADR 0023).
 * A value that does not open reads as unset. Without a vault secrets stay plain, but a sealed value is never rewritten in plain text.
 */
internal class SecretSettings(private val dao: SettingsDao, private val vault: SecretVault?) {
    val store: SecretBackend? get() = vault?.store

    private val failed = MutableStateFlow<SecretFailure?>(null)

    // why: prefRows opens every sealed row on each settings change and a store call can be slow, so an opened value is kept by its key and sealed text
    private val opened = MutableStateFlow<Map<String, String>>(emptyMap())

    suspend fun get(key: String): String? = reveal(key, dao.get(key))

    suspend fun read(key: String): SecretRead = read(key, dao.get(key))

    fun observe(key: String): Flow<String?> = dao.observe(key).map { reveal(key, it) }

    fun observeAll(): Flow<Map<String, String>> = dao.observeAll().map { rows -> rows.mapNotNull { r -> reveal(r.key, r.value)?.let { r.key to it } }.toMap() }

    suspend fun list(): List<Setting> = dao.list().mapNotNull { r -> reveal(r.key, r.value)?.let { Setting(r.key, it) } }

    suspend fun put(key: String, value: String) = dao.put(Setting(key, conceal(key, value)))

    /** Why a value for [key] could not be stored now, or null when it could, for work that must not start if its secret has nowhere to go. */
    suspend fun refusal(key: String): SecretFailure? = secretRefusal { conceal(key, "") }

    fun state(): Flow<SecretState> = combine(dao.observeAll(), failed) { rows, _ ->
        val sealed = rows.filter { it.value.startsWith(SEALED_PREFIX) }
        val found = sealed.map { it.key to read(it.key, it.value) }
        fun keysOf(read: SecretRead) = found.filter { it.second == read }.map { it.first }.toSet()
        // why: read after the rows, whose opening is what tells whether the store answers
        val failure = failed.value
        val store = when {
            vault == null -> if (sealed.isEmpty()) SecretStore.PLAIN else SecretStore.UNAVAILABLE
            failure != null -> SecretStore.UNAVAILABLE
            else -> SecretStore.SEALED
        }
        SecretState(store, keysOf(SecretRead.Lost), failure, keysOf(SecretRead.Withheld))
    }

    /** Seals the plain secret rows and marks the scrub pending, in one write transaction; how many it sealed. None without a vault. */
    suspend fun sealPlainRows(db: TybaDatabase): Int {
        if (vault == null) return 0
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val plain = dao.list().filter { isSecretKey(it.key) && !it.value.startsWith(SEALED_PREFIX) }
                plain.forEach { put(it.key, it.value) }
                if (plain.isNotEmpty()) dao.put(Setting(SecretScrubPendingPref.key, SecretScrubPendingPref.encode(true)))
                plain.size
            }
        }
    }

    private suspend fun reveal(key: String, stored: String?): String? = (read(key, stored) as? SecretRead.Value)?.text

    private suspend fun read(key: String, stored: String?): SecretRead = when {
        stored == null -> SecretRead.Unset
        stored.startsWith(SEALED_PREFIX) -> open(key, stored)
        else -> SecretRead.Value(stored)
    }

    private suspend fun open(key: String, stored: String): SecretRead {
        val v = vault ?: return SecretRead.Withheld
        val id = "$key $stored"
        opened.value[id]?.let { return SecretRead.Value(it) }
        val bytes = runCatching { Base64.decode(stored.removePrefix(SEALED_PREFIX)) }.getOrNull() ?: return SecretRead.Lost
        val plain = try {
            v.open(bytes, key.encodeToByteArray()).decodeToString()
        } catch (e: SecretVaultException) {
            if (e.reason == SecretFailure.DOES_NOT_OPEN) return SecretRead.Lost
            failed.value = e.reason
            return SecretRead.Withheld
        }
        // why: the store answered, so what failed before no longer says it is unavailable
        failed.value = null
        remember(id, plain)
        return SecretRead.Value(plain)
    }

    private suspend fun conceal(key: String, value: String): String {
        if (!isSecretKey(key)) return value
        val v = vault
        if (v == null) {
            if (dao.get(key)?.startsWith(SEALED_PREFIX) == true) throw SecretVaultException("$key is sealed and this device has no secret store")
            return value
        }
        val sealed = try {
            v.seal(value.encodeToByteArray(), key.encodeToByteArray())
        } catch (e: SecretVaultException) {
            failed.value = e.reason
            throw e
        }
        failed.value = null
        return SEALED_PREFIX + Base64.encode(sealed)
    }

    private fun remember(id: String, plain: String) = opened.update { (if (it.size >= OPENED_CACHE) emptyMap() else it) + (id to plain) }
}

/**
 * Seals the secret rows still in plain text, then, while [SecretScrubPendingPref] is set, [scrub]s the files so no old page keeps a plain
 * copy (ADR 0023). The mark goes only when [scrub] returns true, so a crash or a busy checkpoint leaves it for the next start.
 * Start-up runs it. Returns how many rows it sealed.
 */
internal suspend fun PrefStore.sealPlainSecrets(scrub: suspend () -> Boolean = { scrubDatabase() }): Int {
    val n = secrets.sealPlainRows(db)
    if (prefValue(SecretScrubPendingPref) && scrub()) set(SecretScrubPendingPref, false)
    return n
}

/** Checkpoints the WAL, runs VACUUM and checkpoints again; false when a checkpoint was busy (a reader held the WAL), so pages may remain. */
private suspend fun PrefStore.scrubDatabase(): Boolean = db.useWriterConnection { c ->
    if (!c.checkpoint()) return@useWriterConnection false
    c.execSQL("VACUUM")
    c.checkpoint()
}

// why: a busy checkpoint does not throw; it says so in the first column of its row
private suspend fun PooledConnection.checkpoint(): Boolean = usePrepared("PRAGMA wal_checkpoint(TRUNCATE)") { st -> !st.step() || st.getLong(0) == 0L }
