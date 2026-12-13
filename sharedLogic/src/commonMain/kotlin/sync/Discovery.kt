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
    public fun start(deviceId: String, name: String, port: Int)
    public fun stop()
}

public object NoDiscovery : Discovery {
    override val found: StateFlow<List<Found>> = MutableStateFlow(emptyList())
    override fun start(deviceId: String, name: String, port: Int) {}
    override fun stop() {}
}

public const val SYNC_SERVICE_TYPE: String = "_tyba._tcp.local."
