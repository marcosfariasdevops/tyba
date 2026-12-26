package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import kotlinx.serialization.Serializable

private val API_HASH = Regex("[0-9a-f]{32}")

/** The person's own `api_id` and `api_hash` from my.telegram.org; [of] makes one. */
public class TelegramKey private constructor(public val id: Int, public val hash: String) {
    override fun equals(other: Any?): Boolean = other is TelegramKey && other.id == id && other.hash == hash

    override fun hashCode(): Int = 31 * id + hash.hashCode()

    // why: it must never reach a log line or a crash report
    override fun toString(): String = "TelegramKey"

    public companion object {
        /** The key in the two fields of the form; null when they cannot be one. */
        public fun of(id: String, hash: String): TelegramKey? {
            val number = numberOf(id) ?: return null
            return if (isHash(hash)) TelegramKey(number, hash.trim().lowercase()) else null
        }

        public fun isId(id: String): Boolean = numberOf(id) != null

        public fun isHash(hash: String): Boolean = API_HASH.matches(hash.trim().lowercase())

        private fun numberOf(id: String): Int? = id.trim().toIntOrNull()?.takeIf { it > 0 }
    }
}

/** The sign-in of this device: the [account], and the [storageKey] that opens the client's files. One setting, so neither is kept without the other. */
@Serializable
public data class TelegramSession(private val accountId: Long, private val accountName: String, val storageKey: String) {
    public val account: TelegramAccount get() = TelegramAccount(accountId, accountName)

    override fun toString(): String = "TelegramSession"
}

/** Null (the default) deletes it. It never syncs and enters only an encrypted backup (ADR 0029). */
public val TelegramKeyPref: Pref<TelegramKey?> = Pref("device.telegram.key", PrefScope.DEVICE, null, { k -> k?.let { "${it.id}:${it.hash}" }.orEmpty() }) {
    TelegramKey.of(it.substringBefore(':'), it.substringAfter(':', ""))
}

/** Never leaves the device, in a backup or otherwise (ADR 0029). */
public val TelegramSessionPref: Pref<TelegramSession?> = Pref(
    "device.telegram.session",
    PrefScope.DEVICE,
    null,
    { s -> s?.let { lenientJson.encodeToString(TelegramSession.serializer(), it) }.orEmpty() },
) { runCatching { lenientJson.decodeFromString(TelegramSession.serializer(), it) }.getOrNull() }
