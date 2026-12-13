package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha256Of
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
import kotlin.io.encoding.Base64

/** A device's self-signed X.509 certificate as DER (ADR 0007). Bytes that are no certificate throw here, as a parse would. */
public class DeviceCertificate(der: ByteArray) {
    private val certificateBytes = der.copyOf()
    private val spki = spkiOf(certificateBytes)

    public val der: ByteArray get() = certificateBytes.copyOf()

    /** The certificate's SubjectPublicKeyInfo, DER. */
    public val publicKey: ByteArray get() = spki.copyOf()

    override fun equals(other: Any?): Boolean = other is DeviceCertificate && certificateBytes.contentEquals(other.certificateBytes)

    override fun hashCode(): Int = certificateBytes.contentHashCode()
}

/** The SubjectPublicKeyInfo DER of the X.509 certificate [der]; throws when [der] is no certificate. */
internal expect fun spkiOf(der: ByteArray): ByteArray

/** A device's key and self-signed certificate (ADR 0007). Its [id] is the fingerprint of the public key, so a certificate cannot claim another device's id. */
public class DeviceIdentity(keyPkcs8: ByteArray, public val certificate: DeviceCertificate) {
    private val keyBytes = keyPkcs8.copyOf()

    public val keyPkcs8: ByteArray get() = keyBytes.copyOf()
    public val id: String = deviceIdOf(certificate)

    /** base64 DER of the certificate, as `sync_devices` stores it. */
    public val certificateText: String get() = Base64.encode(certificate.der)

    /** Stored as one device setting: the PKCS#8 key and the certificate, base64, joined by a dot. */
    public fun encode(): String = Base64.encode(keyBytes) + "." + certificateText

    public companion object {
        public fun generate(): DeviceIdentity = generateDeviceIdentity()

        public fun decode(text: String): DeviceIdentity? = runCatching {
            val (k, c) = text.split('.', limit = 2)
            DeviceIdentity(ecPrivateKeyPkcs8(Base64.decode(k)), certificateOf(c))
        }.getOrNull()
    }
}

/** A new P-256 key and its self-signed certificate: subject and issuer CN=tyba, SHA256withECDSA, valid from a day ago for 100 years. */
internal expect fun generateDeviceIdentity(): DeviceIdentity

/** The EC private key in [pkcs8] as the platform encodes it again; throws when it is no EC key. */
internal expect fun ecPrivateKeyPkcs8(pkcs8: ByteArray): ByteArray

public fun certificateOf(base64: String): DeviceCertificate = DeviceCertificate(Base64.decode(base64))

/** 32 hex characters: the first half of the SHA-256 of the public key. */
public fun deviceIdOf(cert: DeviceCertificate): String = sha256Of(cert.publicKey).take(16).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

/** The one certificate the peer of this handshaken socket presented. */
internal fun SSLSocket.peerCertificate(): DeviceCertificate = DeviceCertificate((session.peerCertificates.single() as X509Certificate).encoded)

/**
 * TLS 1.3 that presents [identity] and takes any certificate from the other side: who may talk is decided after the handshake,
 * from the certificate's device id (a group member, or a device being paired), not by a certificate authority.
 * Make sockets with [syncServerSocket] and [syncSocket], which enable nothing but TLS 1.3.
 */
internal fun syncTls(identity: DeviceIdentity): SSLContext {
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
internal fun SSLContext.syncServerSocket(port: Int): SSLServerSocket = (serverSocketFactory.createServerSocket(port) as SSLServerSocket).apply {
    // why: ADR 0007 promises TLS 1.3; a peer that offers only 1.2 is refused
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
