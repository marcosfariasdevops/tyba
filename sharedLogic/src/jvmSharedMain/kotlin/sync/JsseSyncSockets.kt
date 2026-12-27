package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import okio.buffer
import okio.sink
import okio.source
import java.net.BindException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedTrustManager

/** [SyncSockets] on the platform's JSSE provider, the same on the JVM and Android. */
public class JsseSyncSockets : SyncSockets {
    override fun tls(identity: DeviceIdentity): SyncTls = JvmSyncTls(syncContext(identity))

    override fun probe(address: String, target: PeerAddress, identity: DeviceIdentity, timeoutMillis: Int): Probe = probePeer(address, target, identity, timeoutMillis)

    override fun splice(peer: Upstream, destination: Upstream): Unit = spliceTunnel(peer, destination)
}

private class JvmSyncTls(private val context: SSLContext) : SyncTls {
    override fun syncSocket(): TlsSocket = JvmTlsSocket(context.syncSocket())

    override fun syncServerSocket(port: Int): TlsListener = JvmTlsListener(context.syncServerSocket(port))

    override fun watchListener(port: Int): TlsListener = try {
        syncServerSocket(port)
    } catch (_: BindException) {
        syncServerSocket(0)
    }
}

private class JvmTlsListener(private val server: SSLServerSocket) : TlsListener {
    override val localPort: Int get() = server.localPort
    override val isClosed: Boolean get() = server.isClosed
    override fun accept(): TlsSocket = JvmTlsSocket(server.accept() as SSLSocket)
    override fun close() = server.close()
}

private class JvmTlsSocket(private val socket: SSLSocket) : TlsSocket {
    override val input by lazy { socket.inputStream.source().buffer() }
    override val output by lazy { socket.outputStream.sink().buffer() }
    override val remoteHost: String? get() = socket.inetAddress?.hostAddress
    override val isClosed: Boolean get() = socket.isClosed
    override var soTimeout: Int
        get() = socket.soTimeout
        set(value) {
            socket.soTimeout = value
        }

    override fun connect(target: PeerAddress, timeoutMillis: Int) = socket.connect(InetSocketAddress(target.hostString, target.port), timeoutMillis)
    override fun startHandshake() = socket.startHandshake()
    override fun peerCertificate(): DeviceCertificate = socket.peerCertificate()
    override fun close() = socket.close()

    // why: keep bytes read ahead with the last frame. The JDK buffer also answers the final zero-length read
    // from readNBytes immediately, before Okio can block refilling from the open tunnel.
    override fun asUpstream(): Upstream = Upstream(socket, input.inputStream().buffered())
}

/** The one certificate the peer of this handshaken socket presented. */
internal fun SSLSocket.peerCertificate(): DeviceCertificate = DeviceCertificate((session.peerCertificates.single() as X509Certificate).encoded)

/**
 * TLS 1.3 that presents [identity] and takes any certificate from the other side: who may talk is decided after the handshake,
 * from the certificate's device id (a group member, or a device being paired), not by a certificate authority.
 * Make sockets with [syncServerSocket] and [syncSocket], which enable nothing but TLS 1.3.
 */
internal fun syncContext(identity: DeviceIdentity): SSLContext {
    val store = KeyStore.getInstance("PKCS12").apply {
        load(null, null)
        val key = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(identity.keyPkcs8))
        val certificate = CertificateFactory.getInstance("X.509").generateCertificate(identity.certificate.der.inputStream()) as X509Certificate
        setKeyEntry("device", key, CharArray(0), arrayOf(certificate))
    }
    val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, CharArray(0)) }
    return SSLContext.getInstance("TLSv1.3").apply { init(keys.keyManagers, arrayOf(AnyCertificate), SecureRandom()) }
}

private val SYNC_PROTOCOLS = arrayOf("TLSv1.3")

/** A listening sync socket on [port] (0 for any) that wants a client certificate and speaks TLS 1.3 only. */
private fun SSLContext.syncServerSocket(port: Int): SSLServerSocket = (serverSocketFactory.createServerSocket(port) as SSLServerSocket).apply {
    // why: ADR 0007 promises TLS 1.3; a peer that offers only 1.2 is refused
    needClientAuth = true
    enabledProtocols = SYNC_PROTOCOLS
}

/** An unconnected sync client socket that speaks TLS 1.3 only. */
internal fun SSLContext.syncSocket(): SSLSocket = (socketFactory.createSocket() as SSLSocket).apply {
    // why: ADR 0007 promises TLS 1.3; a peer that offers only 1.2 is refused
    enabledProtocols = SYNC_PROTOCOLS
}

// why: a sync peer has a self-signed device certificate, which no platform trust store knows; the device id is checked after the handshake (above)
@Suppress("CustomX509TrustManager")
private object AnyCertificate : X509ExtendedTrustManager() {
    private fun check(chain: Array<out X509Certificate>?) {
        val cert = chain?.singleOrNull() ?: throw CertificateException("Expected one self-signed certificate")
        cert.checkValidity()
        runCatching { cert.verify(cert.publicKey) }.getOrElse { throw CertificateException("Not self-signed", it) }
    }
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = check(chain)
    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = check(chain)
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) = check(chain)
    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) = check(chain)
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) = check(chain)
    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) = check(chain)
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}
