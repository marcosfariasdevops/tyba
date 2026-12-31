package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.algorithms.EC
import dev.whyoleg.cryptography.algorithms.ECDSA
import dev.whyoleg.cryptography.algorithms.SHA256
import dev.whyoleg.cryptography.providers.cryptokit.CryptoKit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

private const val SERIAL_SIZE = 8
private val VALID_FOR = (100 * 365).days

private val ecdsa = CryptographyProvider.CryptoKit.get(ECDSA)

// why: the shape is checked in common code, and CryptoKit then refuses numbers that are no point of the curve
internal actual fun spkiOf(der: ByteArray): ByteArray = p256KeyOf(der).also { val _ = ecdsa.publicKeyDecoder(EC.Curve.P256).decodeFromByteArrayBlocking(EC.PublicKey.Format.DER, it) }

internal actual fun ecPrivateKeyPkcs8(pkcs8: ByteArray): ByteArray = ecdsa.privateKeyDecoder(EC.Curve.P256).decodeFromByteArrayBlocking(EC.PrivateKey.Format.DER, pkcs8).encodeToByteArrayBlocking(EC.PrivateKey.Format.DER)

/** The private number of the P-256 key in [pkcs8]. */
internal fun ecPrivateNumber(pkcs8: ByteArray): ByteArray = ecdsa.privateKeyDecoder(EC.Curve.P256).decodeFromByteArrayBlocking(EC.PrivateKey.Format.DER, pkcs8).encodeToByteArrayBlocking(EC.PrivateKey.Format.RAW)

/** Whether [signature] over [signed] is of the P-256 key [spki], with SHA-256. Throws if [spki] is no such key. */
internal fun isSignedBy(spki: ByteArray, signed: ByteArray, signature: ByteArray): Boolean = ecdsa.publicKeyDecoder(EC.Curve.P256).decodeFromByteArrayBlocking(EC.PublicKey.Format.DER, spki)
    .signatureVerifier(SHA256, ECDSA.SignatureFormat.DER).tryVerifySignatureBlocking(signed, signature)

internal actual fun generateDeviceIdentity(): DeviceIdentity {
    val pair = ecdsa.keyPairGenerator(EC.Curve.P256).generateKeyBlocking()
    val now = Clock.System.now()
    val certificate = selfSignedCertificate(
        pair.publicKey.encodeToByteArrayBlocking(EC.PublicKey.Format.DER),
        secureRandom().nextBytes(SERIAL_SIZE),
        now - 1.days,
        now + VALID_FOR,
        pair.privateKey.signatureGenerator(SHA256, ECDSA.SignatureFormat.DER)::generateSignatureBlocking,
    )
    return DeviceIdentity(pair.privateKey.encodeToByteArrayBlocking(EC.PrivateKey.Format.DER), DeviceCertificate(certificate))
}
