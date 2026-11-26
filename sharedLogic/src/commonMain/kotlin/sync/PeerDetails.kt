package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * What this device learned about a peer from its connections (#83); never synced. [app] and [platform]: what its hello said, null from a
 * version that does not send them. [connectedAtMillis]: when a connection to it last started or ended. [sent] and [received]: the changes
 * of that connection. [takes]: the types its last pull asked for, null before one arrived. [relays]: whether it last offered to relay.
 */
@Serializable
public data class PeerDetails(
    val app: String? = null,
    val platform: String? = null,
    val protocol: Int? = null,
    val connectedAtMillis: Long? = null,
    val sent: Long = 0,
    val received: Long = 0,
    val takes: List<String>? = null,
    val handoff: Boolean? = null,
    val relays: Boolean? = null,
) {
    /** The types the peer syncs with this device, as its last pull asked; null when unknown. Handoff only when the peer said. */
    val syncs: Set<SyncType>?
        get() = takes?.let { t ->
            SyncType.entries.filter { type -> if (type == SyncType.HANDOFF) handoff == true else type.name in t }.toSet()
        }
}

/** The types whose tables are all in [tables]: what a pull that names them takes. */
internal fun typesOf(tables: Collection<String>): List<String> =
    SyncType.entries.filter { it.tables.isNotEmpty() && tables.containsAll(it.tables) }.map { it.name }

private val detailsJson = Json { ignoreUnknownKeys = true }
private val detailsByPeer = MapSerializer(String.serializer(), PeerDetails.serializer())

// why: the longest platform or version text kept from a peer's hello, so a peer cannot grow this device's settings without bound
internal const val MAX_PEER_TEXT = 120

internal val PeerDetailsPref: Pref<Map<String, PeerDetails>> = Pref(
    "device.sync.details",
    PrefScope.DEVICE,
    emptyMap(),
    { detailsJson.encodeToString(detailsByPeer, it) },
    { s -> runCatching { detailsJson.decodeFromString(detailsByPeer, s) }.getOrNull() },
)
