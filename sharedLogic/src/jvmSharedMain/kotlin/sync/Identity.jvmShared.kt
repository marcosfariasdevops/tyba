package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date

internal actual fun spkiOf(der: ByteArray): ByteArray = (CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate).publicKey.encoded

internal actual fun ecPrivateKeyPkcs8(pkcs8: ByteArray): ByteArray = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(pkcs8)).encoded

internal actual fun generateDeviceIdentity(): DeviceIdentity {
    val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), SecureRandom()) }.generateKeyPair()
    val now = System.currentTimeMillis()
    val cert = selfSignedCertificate(pair, BigInteger(64, SecureRandom()), Date(now - 24 * 3600_000L), Date(now + 100L * 365 * 24 * 3600_000L))
    return DeviceIdentity(pair.private.encoded, DeviceCertificate(cert.encoded))
}

/** A self-signed X.509 certificate for [pair]'s public key: subject and issuer CN=tyba, SHA256withECDSA, valid from [notBefore] to [notAfter]. */
private fun selfSignedCertificate(pair: KeyPair, serial: BigInteger, notBefore: Date, notAfter: Date): X509Certificate {
    val name = X500Name("CN=tyba")
    val builder = JcaX509v3CertificateBuilder(name, serial, notBefore, notAfter, name, pair.public)
    return JcaX509CertificateConverter().getCertificate(builder.build(JcaContentSignerBuilder("SHA256withECDSA").build(pair.private)))
}
