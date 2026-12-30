package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * The app's settings: reads and writes each [Pref] over the settings table, with secret keys sealed by [SecretSettings] (ADR 0023).
 * Koin holds one ([coreModule][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule]); [scope] is [BackgroundScope].
 */
public class PrefStore(
    internal val db: TybaDatabase,
    private val scope: CoroutineScope,
    /** The platform's secret store, which seals secret settings at rest (ADR 0023); null: they stay plain text. */
    secretVault: SecretVault? = null,
) {
    internal val secrets: SecretSettings = SecretSettings(db.settings(), secretVault)

    // why: a screen reads many prefs in its first frame; one in-memory copy of the rows, kept current by the table's own flow, lets it do so without a query per pref (null until the first read)
    internal val prefRows: StateFlow<Map<String, String>?> by lazy {
        secrets.observeAll().keptUp().stateIn(scope, SharingStarted.Eagerly, null)
    }

    /** Whether [prefState] reads the stored values; the first call starts loading them. */
    internal val prefsLoaded: Boolean get() = prefRows.value != null

    /** Unset or undecodable reads as the default. */
    public fun <T> pref(p: Pref<T>): Flow<T> = secrets.observe(p.key).map { v -> v?.let(p.decode) ?: p.default }

    /**
     * The setting as state whose first value is the stored one, so a screen's first frame shows it with no default flash.
     * Use [pref] where no frame is drawn. The default stands only until the rows have loaded, which the first call starts.
     */
    public fun <T> prefState(p: Pref<T>): StateFlow<T> = rowsState { it.read(p) }

    /** [read] over the rows held in memory as state, whose first value is the stored one (see [prefState]). */
    internal fun <T> rowsState(read: (Map<String, String>?) -> T): StateFlow<T> {
        // why: WhileSubscribed, so a screen that is gone does not keep a collector on the rows
        return prefRows.map(read).stateIn(scope, SharingStarted.WhileSubscribed(5_000), read(prefRows.value))
    }

    public suspend fun <T> prefValue(p: Pref<T>): T = secrets.get(p.key)?.let(p.decode) ?: p.default

    /** Writes [value] only while [p] still holds [expected], in one write transaction; false when it changed meanwhile. */
    public suspend fun <T> setIf(p: Pref<T>, expected: T, value: T): Boolean = atOnce {
        if (prefValue(p) != expected) {
            false
        } else {
            set(p, value)
            true
        }
    }

    /** Runs [block], which reads and writes settings, in one write transaction. */
    internal suspend fun <R> atOnce(block: suspend () -> R): R = db.useWriterConnection { tx -> tx.immediateTransaction { block() } }

    /** The default deletes the key. A secret key is sealed ([SecretSettings]), and throws a SecretVaultException rather than go in plain text where it was sealed. */
    public suspend fun <T> set(p: Pref<T>, value: T) {
        if (value == p.default) db.settings().delete(p.key) else secrets.put(p.key, p.encode(value))
    }
}
