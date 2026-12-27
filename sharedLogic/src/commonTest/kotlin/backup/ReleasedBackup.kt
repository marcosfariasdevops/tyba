package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.gunzipText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.gzipOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * A backup file as versions 0.14 to 0.19 write and read it: one value with every table in it. A copy of their code on purpose, so a test can hand a
 * file from here to them and one of theirs to here; it must not follow a change of the app's own.
 */
@Serializable internal data class ReleasedBackup(val version: Int, val createdAtMillis: Long, val sections: Set<BackupSection>, val tables: Map<String, JsonElement> = emptyMap())

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

internal fun ReleasedBackup.text(): String = json.encodeToString(ReleasedBackup.serializer(), this)

internal fun ReleasedBackup.encode(): ByteArray = gzipOf(text())

/** The file as those versions read it. */
internal fun releasedDecode(bytes: ByteArray, password: String? = null): ReleasedBackup = json.decodeFromString(ReleasedBackup.serializer(), gunzipText(if (password == null) bytes else decryptBackup(bytes, password)))

/** The Secrets section of an encrypted backup. */
internal fun ReleasedBackup.secrets(): BSecrets = json.decodeFromJsonElement(BSecrets.serializer(), tables.getValue("secrets"))
