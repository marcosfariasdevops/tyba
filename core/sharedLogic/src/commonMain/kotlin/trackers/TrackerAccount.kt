package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.optionalStringPref
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/** A signed-in tracker account on this device. [needsLogin] is set when the service refused the token. */
@Serializable
public data class TrackerAccount(
    val token: String,
    val refreshToken: String? = null,
    val expiresAtMillis: Long,
    val userName: String,
    val clientId: String,
    val needsLogin: Boolean = false,
) {
    // why: the tokens must never reach a log line or a crash report
    override fun toString(): String = "TrackerAccount(userName=$userName, clientId=$clientId, needsLogin=$needsLogin)"
}

/** The id of the client the person registered at [service] (ADR 0005); null while there is none. Not a secret: the sign-in page shows it. */
public fun trackerClientIdPref(service: TrackerService): Pref<String?> = optionalStringPref("device.trackers.${service.scheme}.clientId", PrefScope.DEVICE)

/** The account of [service]; null (the default) deletes the row. Device-only: no backup or sync carries a token (ADR 0005). */
public fun trackerAccountPref(service: TrackerService): Pref<TrackerAccount?> = Pref(
    "device.trackers.${service.scheme}.account",
    PrefScope.DEVICE,
    null,
    { a -> a?.let { lenientJson.encodeToString<TrackerAccount>(it) }.orEmpty() },
) { runCatching { lenientJson.decodeFromString<TrackerAccount>(it) }.getOrNull() }
