package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha256Of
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
