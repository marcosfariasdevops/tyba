package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedTrustManager
import kotlin.io.encoding.Base64

/** A device's key and self-signed certificate (ADR 0007). Its [id] is the fingerprint of the public key, so a certificate cannot claim another device's id. */
public class DeviceIdentity(public val key: PrivateKey, public val certificate: X509Certificate) {
    public val id: String = deviceIdOf(certificate)

    /** base64 DER of the certificate, as `sync_devices` stores it. */
    public val certificateText: String get() = Base64.encode(certificate.encoded)

    /** Stored as one device setting: the PKCS#8 key and the certificate, base64, joined by a dot. */
    public fun encode(): String = Base64.encode(key.encoded) + "." + certificateText

    public companion object {
        public fun generate(): DeviceIdentity {
            val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), SecureRandom()) }.generateKeyPair()
            val name = X500Name("CN=tyba")
            val now = System.currentTimeMillis()
            val builder = JcaX509v3CertificateBuilder(
                name,
                BigInteger(64, SecureRandom()),
                Date(now - 24 * 3600_000L),
                Date(now + 100L * 365 * 24 * 3600_000L),
                name,
                pair.public,
            )
            val cert = JcaX509CertificateConverter().getCertificate(builder.build(JcaContentSignerBuilder("SHA256withECDSA").build(pair.private)))
            return DeviceIdentity(pair.private, cert)
        }

        public fun decode(text: String): DeviceIdentity? = runCatching {
            val (k, c) = text.split('.', limit = 2)
            DeviceIdentity(KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(Base64.decode(k))), certificateOf(c))
        }.getOrNull()
    }
}

public fun certificateOf(base64: String): X509Certificate = CertificateFactory.getInstance("X.509").generateCertificate(Base64.decode(base64).inputStream()) as X509Certificate

/** 32 hex characters: the first half of the SHA-256 of the public key. */
public fun deviceIdOf(cert: X509Certificate): String = MessageDigest.getInstance("SHA-256").digest(cert.publicKey.encoded).take(16).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

/**
 * TLS 1.3 that presents [identity] and takes any certificate from the other side: who may talk is decided after the handshake,
 * from the certificate's device id (a group member, or a device being paired), not by a certificate authority.
 * Make sockets with [syncServerSocket] and [syncSocket], which enable nothing but TLS 1.3.
 */
internal fun syncTls(identity: DeviceIdentity): SSLContext {
    val store = KeyStore.getInstance("PKCS12").apply {
        load(null, null)
        setKeyEntry("device", identity.key, CharArray(0), arrayOf(identity.certificate))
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
