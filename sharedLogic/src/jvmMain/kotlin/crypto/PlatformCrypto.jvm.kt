package io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.bouncycastle.math.ec.rfc7748.X25519
import org.bouncycastle.math.ec.rfc8032.Ed25519
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.KeyPair
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Date
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

private class JdkDigest(private val md: MessageDigest) : Digest {
    override fun update(bytes: ByteArray, offset: Int, length: Int) = md.update(bytes, offset, length)

    override fun finish(): ByteArray = md.digest()
}

internal actual fun newDigest(algorithm: DigestAlgorithm): Digest = JdkDigest(
    MessageDigest.getInstance(
        when (algorithm) {
            DigestAlgorithm.SHA1 -> "SHA-1"
            DigestAlgorithm.SHA256 -> "SHA-256"
        },
    ),
)

private object SecureKotlinRandom : Random() {
    private val secure = SecureRandom()

    override fun nextBits(bitCount: Int): Int = if (bitCount == 0) 0 else secure.nextInt() ushr (32 - bitCount)

    override fun nextInt(): Int = secure.nextInt()

    override fun nextBytes(array: ByteArray): ByteArray = array.also(secure::nextBytes)
}

internal actual fun secureRandom(): Random = SecureKotlinRandom

internal actual fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)

internal actual fun pbkdf2HmacSha256(secret: String, salt: ByteArray, iterations: Int, keyBits: Int): ByteArray {
    val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, keyBits)
    return try {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    } finally {
        spec.clearPassword()
    }
}

internal actual fun aesGcmSeal(key: ByteArray, nonce: ByteArray, tagBits: Int, aad: ByteArray, plain: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(tagBits, nonce))
    cipher.updateAAD(aad)
    return cipher.doFinal(plain)
}

internal actual fun aesGcmOpen(key: ByteArray, nonce: ByteArray, tagBits: Int, aad: ByteArray, sealed: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(tagBits, nonce))
    cipher.updateAAD(aad)
    return try {
        cipher.doFinal(sealed)
    } catch (e: GeneralSecurityException) {
        throw AuthenticationFailed(e)
    }
}

internal actual fun argon2idKey(password: String, salt: ByteArray, iterations: Int, memoryKiB: Int, parallelism: Int, keyBytes: Int): ByteArray {
    val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id).withVersion(Argon2Parameters.ARGON2_VERSION_13)
        .withIterations(iterations).withMemoryAsKB(memoryKiB).withParallelism(parallelism).withSalt(salt).build()
    val chars = password.toCharArray()
    return try {
        ByteArray(keyBytes).also { Argon2BytesGenerator().apply { init(params) }.generateBytes(chars, it) }
    } finally {
        chars.fill(Char(0))
    }
}

internal actual fun ed25519Verify(signature: ByteArray, publicKey: ByteArray, message: ByteArray): Boolean = Ed25519.verify(signature, 0, publicKey, 0, message, 0, message.size)

internal actual fun selfSignedCertificate(pair: KeyPair, serial: BigInteger, notBefore: Date, notAfter: Date): X509Certificate {
    val name = X500Name("CN=tyba")
    val builder = JcaX509v3CertificateBuilder(name, serial, notBefore, notAfter, name, pair.public)
    return JcaX509CertificateConverter().getCertificate(builder.build(JcaContentSignerBuilder("SHA256withECDSA").build(pair.private)))
}

internal actual fun x25519PublicKey(privateKey: ByteArray): ByteArray = ByteArray(X25519.POINT_SIZE).also { X25519.generatePublicKey(privateKey, 0, it, 0) }
