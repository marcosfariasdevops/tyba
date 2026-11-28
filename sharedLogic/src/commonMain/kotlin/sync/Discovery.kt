package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.net.Inet6Address
import java.net.InetAddress
import javax.jmdns.JmmDNS
import javax.jmdns.ServiceEvent
import javax.jmdns.ServiceInfo
import javax.jmdns.ServiceListener

/** A tyba device announced on the local network; [hosts] are best first and never empty. */
public data class Found(val deviceId: String, val name: String, val hosts: List<String>, val port: Int) {
    val host: String get() = hosts.first()

    /** [hosts] as addresses to dial. */
    val addresses: List<String> get() = hosts.map { "${if (':' in it) "[$it]" else it}:$port" }
}

/** How devices find each other without an address typed in: mDNS on the LAN (ADR 0028). */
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

/**
 * jmDNS on every network interface, so a device on Wi-Fi and Ethernet is found on both.
 * [beforeStart]/[afterStop] let Android hold a multicast lock while it runs.
 */
public class MdnsDiscovery(private val beforeStart: () -> Unit = {}, private val afterStop: () -> Unit = {}) : Discovery {
    private val _found = MutableStateFlow<List<Found>>(emptyList())
    override val found: StateFlow<List<Found>> = _found.asStateFlow()

    @Volatile private var dns: JmmDNS? = null

    @Volatile private var self: String? = null

    private val listener = object : ServiceListener {
        override fun serviceAdded(event: ServiceEvent) {
            dns?.requestServiceInfo(event.type, event.name, 3_000)
        }
        override fun serviceRemoved(event: ServiceEvent) {
            _found.update { l -> l.filterNot { it.deviceId == event.info.getPropertyString("id") } }
        }
        override fun serviceResolved(event: ServiceEvent) {
            val info = event.info
            val id = info.getPropertyString("id")?.takeIf { it != self } ?: return
            // why: JmmDNS resolves once per interface, each time with that interface's view, so the addresses add up instead of replacing
            _found.update { l ->
                val before = l.firstOrNull { it.deviceId == id }
                val all = before?.hosts.orEmpty().map(InetAddress::getByName) + info.inet4Addresses + info.inet6Addresses.filterNot { (it as Inet6Address).isLinkLocalAddress }
                val hosts = rankHosts(all, localNets()).mapNotNull { it.hostAddress }
                if (hosts.isEmpty()) l else l.filterNot { it.deviceId == id } + Found(id, info.getPropertyString("name") ?: info.name, hosts, info.port)
            }
        }
    }

    override fun start(deviceId: String, name: String, port: Int) {
        if (dns != null) return
        beforeStart()
        self = deviceId
        val d = JmmDNS.Factory.getInstance()
        dns = d
        d.registerService(ServiceInfo.create(SYNC_SERVICE_TYPE, "tyba-${deviceId.take(12)}", port, 0, 0, mapOf("id" to deviceId, "name" to name)))
        d.addServiceListener(SYNC_SERVICE_TYPE, listener)
    }

    override fun stop() {
        val d = dns ?: return
        dns = null
        runCatching {
            d.removeServiceListener(SYNC_SERVICE_TYPE, listener)
            d.unregisterAllServices()
            d.close()
        }
        // why: JmmDNS keeps one process-wide instance; closing it without this makes the next getInstance return the closed one
        runCatching { JmmDNS.Factory.close() }
        _found.value = emptyList()
        afterStop()
    }
}
