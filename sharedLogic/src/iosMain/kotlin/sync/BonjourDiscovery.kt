@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.IpAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.addressBytes
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.refTo
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okio.IOException
import platform.darwin.DNSServiceBrowse
import platform.darwin.DNSServiceErrorType
import platform.darwin.DNSServiceFlags
import platform.darwin.DNSServiceGetAddrInfo
import platform.darwin.DNSServiceRef
import platform.darwin.DNSServiceRefDeallocate
import platform.darwin.DNSServiceRefVar
import platform.darwin.DNSServiceRegister
import platform.darwin.DNSServiceResolve
import platform.darwin.DNSServiceSetDispatchQueue
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_create
import platform.darwin.dispatch_sync
import platform.posix.sockaddr

/** `kDNSServiceErr_PolicyDenied`: the person has not let the app use the local network. */
internal const val LOCAL_NETWORK_DENIED = -65_570

private const val NO_ERROR = 0

/** `kDNSServiceFlagsAdd`; without it an answer takes back an earlier one. */
private const val ADDED = 0x2u

/** `kDNSServiceProtocol_IPv4` and `kDNSServiceProtocol_IPv6`. */
private const val BOTH_PROTOCOLS = 0x3u
private const val ANY_INTERFACE = 0u
private const val TYPE = "_tyba._tcp"
private const val LOCAL = "local."
private const val BYTE = 0xff

/** The services looked up at once: each holds a connection to the daemon, and whoever is on the network decides how many are announced. */
private const val MAX_SERVICES = 100

/**
 * Bonjour through the system's own daemon, which takes no multicast entitlement: that one is Apple's to grant, and an app signed with a free
 * account cannot have it. `Info.plist` names the service, and iOS asks the person at the first [start].
 */
public class BonjourDiscovery : Discovery {
    private val _found = MutableStateFlow<List<Found>>(emptyList())
    override val found: StateFlow<List<Found>> = _found.asStateFlow()

    private val _refused = MutableStateFlow(false)
    override val refused: StateFlow<Boolean> = _refused.asStateFlow()

    // why: the daemon's answers come on this queue, and an operation may end only on it
    private val queue = dispatch_queue_create("tyba.bonjour", null)
    private var running: Search? = null

    /** Begins the search asked for by [start]; null after [stop]. */
    private var wanted: (() -> Search)? = null

    override fun start(deviceId: String, name: String, port: Int) {
        var failure: Throwable? = null
        dispatch_sync(queue) {
            // why: an exception that leaves a block of the system ends the app
            runCatching {
                val search = { Search(deviceId, name, port) }
                if (running == null) running = search()
                wanted = search
            }.onFailure { failure = it }
        }
        failure?.let { throw it }
    }

    override fun stop(): Unit = dispatch_async(queue) {
        wanted = null
        end()
    }

    override fun retry(): Unit = dispatch_async(queue) {
        val search = wanted
        if (search != null && running?.broken != false) {
            end()
            running = runCatching(search).getOrNull()
        }
    }

    private fun end() {
        running?.close()
        running = null
        _found.value = emptyList()
        _refused.value = false
    }

    /** A service on one interface: the operation that looks it up, and what is known of it so far. */
    private class Service(val instance: String) {
        var lookup: Operation? = null
        var txt = emptyMap<String, String>()
        var port = 0
        val addresses = LinkedHashSet<IpAddress>()
    }

    /** One announcement and one search, from [start] to [stop]; everything in it runs on [queue]. */
    private inner class Search(private val self: String, name: String, port: Int) {
        private val services = LinkedHashMap<Pair<String, UInt>, Service>()
        private val operations = mutableListOf<Operation>()

        /** Whether the daemon ended the announcement or the search, which it does not take up again. */
        var broken = false
            private set

        init {
            try {
                operations += register(name, port)
                operations += browse()
            } catch (e: IOException) {
                close()
                throw e
            }
        }

        fun close() {
            operations.forEach(Operation::close)
            services.values.forEach { it.lookup?.close() }
            services.clear()
        }

        private fun register(name: String, port: Int): Operation {
            val txt = txtRecord(mapOf("id" to self, "name" to name))
            return Operation({ _, _, error -> endedBy(error) }) { ref, context ->
                DNSServiceRegister(ref, 0u, ANY_INTERFACE, "tyba-${self.take(12)}", TYPE, LOCAL, null, swapped(port.toUShort()), txt.size.toUShort(), txt.refTo(0), registered, context)
            }
        }

        private fun endedBy(error: DNSServiceErrorType) {
            if (error != NO_ERROR) broken = true
            refusedBy(error)
        }

        private fun browse() = Operation({ flags, answer, error ->
            endedBy(error)
            if (error == NO_ERROR && answer is Answer.Instance) {
                val key = answer.name to answer.interfaceIndex
                services.remove(key)?.lookup?.close()
                if (flags and ADDED != 0u && services.size < MAX_SERVICES) services[key] = Service(answer.name).also { it.lookup = resolve(it, answer) }
                publish()
            }
        }) { ref, context -> DNSServiceBrowse(ref, 0u, ANY_INTERFACE, TYPE, LOCAL, browsed, context) }

        /** Asks for the host, port and TXT record of [service], then for the host's addresses. */
        private fun resolve(service: Service, instance: Answer.Instance): Operation? = started {
            Operation({ _, answer, error ->
                if (error == NO_ERROR && answer is Answer.Place) {
                    service.txt = readTxtRecord(answer.txt)
                    service.port = answer.port
                    service.lookup?.close()
                    service.lookup = started { addressesOf(service, answer.host, instance.interfaceIndex) }
                }
            }) { ref, context -> DNSServiceResolve(ref, 0u, instance.interfaceIndex, instance.name, TYPE, LOCAL, resolved, context) }
        }

        private fun addressesOf(service: Service, host: String, interfaceIndex: UInt) = Operation({ flags, answer, error ->
            if (error == NO_ERROR && answer is Answer.Address) {
                if (flags and ADDED != 0u) service.addresses += answer.address else service.addresses -= answer.address
                publish()
            }
        }) { ref, context -> DNSServiceGetAddrInfo(ref, 0u, interfaceIndex, BOTH_PROTOCOLS, host, addressed, context) }

        private fun publish() {
            _found.value = foundOf(services.values.filter { it.port > 0 }.map { Announced(it.txt, it.instance, it.port, it.addresses.toList()) }, self, localNets())
        }
    }

    private fun refusedBy(error: DNSServiceErrorType) {
        if (error == LOCAL_NETWORK_DENIED) _refused.value = true
    }

    // why: one device that cannot be looked up must not end the search for the others
    private fun started(operation: () -> Operation): Operation? = try {
        operation()
    } catch (ignored: IOException) {
        null
    }

    /** One request to the daemon, which calls [onAnswer] on [queue] with its flags and error until it is closed there. */
    private inner class Operation(val onAnswer: (DNSServiceFlags, Answer?, DNSServiceErrorType) -> Unit, begin: (CPointer<DNSServiceRefVar>, COpaquePointer) -> DNSServiceErrorType) : Answers {
        private val context = StableRef.create<Answers>(this)
        private var ref: DNSServiceRef? = null

        // why: an answer already on its way when the operation closed is for a service that is gone
        private var closed = false

        init {
            val error = memScoped {
                val out = alloc<DNSServiceRefVar>()
                begin(out.ptr, context.asCPointer()).also { ref = out.value }
            }.let { if (it == NO_ERROR) DNSServiceSetDispatchQueue(ref, queue) else it }
            if (error != NO_ERROR) {
                refusedBy(error)
                close()
                throw IOException("Bonjour answered $error")
            }
        }

        override fun take(flags: DNSServiceFlags, answer: Answer?, error: DNSServiceErrorType) {
            if (!closed) onAnswer(flags, answer, error)
        }

        fun close() {
            if (closed) return
            closed = true
            ref?.let(::DNSServiceRefDeallocate)
            context.dispose()
        }
    }
}

/** What the daemon says of a service: that it is there, where it is, and an address of its host. */
private sealed interface Answer {
    class Instance(val name: String, val interfaceIndex: UInt) : Answer
    class Place(val host: String, val port: Int, val txt: ByteArray) : Answer
    class Address(val address: IpAddress) : Answer
}

private interface Answers {
    fun take(flags: DNSServiceFlags, answer: Answer?, error: DNSServiceErrorType)
}

private fun COpaquePointer?.take(flags: DNSServiceFlags, error: DNSServiceErrorType, answer: () -> Answer?) {
    val answers = this?.asStableRef<Answers>()?.get() ?: return
    answers.take(flags, if (error == NO_ERROR) answer() else null, error)
}

/** A port in network order, or back. */
private fun swapped(port: UShort): UShort = ((port.toInt() and BYTE shl Byte.SIZE_BITS) or (port.toInt() shr Byte.SIZE_BITS)).toUShort()

private val registered = staticCFunction { _: DNSServiceRef?, flags: DNSServiceFlags, error: DNSServiceErrorType, _: CPointer<ByteVar>?, _: CPointer<ByteVar>?, _: CPointer<ByteVar>?, context: COpaquePointer? ->
    context.take(flags, error) { null }
}

private val browsed = staticCFunction { _: DNSServiceRef?, flags: DNSServiceFlags, interfaceIndex: UInt, error: DNSServiceErrorType, name: CPointer<ByteVar>?, _: CPointer<ByteVar>?, _: CPointer<ByteVar>?, context: COpaquePointer? ->
    context.take(flags, error) { name?.toKString()?.let { Answer.Instance(it, interfaceIndex) } }
}

private val resolved = staticCFunction { _: DNSServiceRef?, flags: DNSServiceFlags, _: UInt, error: DNSServiceErrorType, _: CPointer<ByteVar>?, host: CPointer<ByteVar>?, port: UShort, size: UShort, txt: CPointer<UByteVar>?, context: COpaquePointer? ->
    context.take(flags, error) { host?.toKString()?.let { Answer.Place(it, swapped(port).toInt(), txt?.readBytes(size.toInt()) ?: ByteArray(0)) } }
}

private val addressed = staticCFunction { _: DNSServiceRef?, flags: DNSServiceFlags, _: UInt, error: DNSServiceErrorType, _: CPointer<ByteVar>?, address: CPointer<sockaddr>?, _: UInt, context: COpaquePointer? ->
    context.take(flags, error) { address?.addressBytes()?.let { Answer.Address(IpAddress(it)) } }
}
