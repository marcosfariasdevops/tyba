package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A tyba device announced on the local network; [hosts] are best first and never empty. */
public data class Found(val deviceId: String, val name: String, val hosts: List<String>, val port: Int) {
    val host: String get() = hosts.first()

    /** [hosts] as addresses to dial. */
    val addresses: List<String> get() = hosts.map { "${if (':' in it) "[$it]" else it}:$port" }
}

/** How devices find each other without an address typed in: mDNS on the LAN (ADR 0007). */
public interface Discovery {
    public val found: StateFlow<List<Found>>

    /** Whether the person has not let the app use the local network, where the system asks for that (iOS). */
    public val refused: StateFlow<Boolean> get() = NEVER_REFUSED

    public fun start(deviceId: String, name: String, port: Int)
    public fun stop()

    /** Searches and announces again if the system ended that or refused it since [start]; the person may have allowed the local network meanwhile. */
    public fun retry() {}
}

private val NEVER_REFUSED: StateFlow<Boolean> = MutableStateFlow(false)

public object NoDiscovery : Discovery {
    override val found: StateFlow<List<Found>> = MutableStateFlow(emptyList())
    override fun start(deviceId: String, name: String, port: Int) {}
    override fun stop() {}
}

public const val SYNC_SERVICE_TYPE: String = "_tyba._tcp.local."
