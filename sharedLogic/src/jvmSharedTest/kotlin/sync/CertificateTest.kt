package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Date
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The certificate a platform with no X.509 library writes and reads by itself (ADR 0007), held against Java's reader and Bouncy Castle's writer. */
class CertificateTest {
    private val pair = keys("EC", "secp256r1")
    private val from = Instant.parse("2026-12-22T01:02:03Z")
    private val to = Instant.parse("2126-11-28T23:59:09Z")

    private fun keys(algorithm: String, curve: String? = null): KeyPair = KeyPairGenerator.getInstance(algorithm).apply { curve?.let { initialize(ECGenParameterSpec(it)) } }.generateKeyPair()

    private fun written(serial: ByteArray = byteArrayOf(1, 2, 3, 4), notBefore: Instant = from, notAfter: Instant = to): ByteArray = selfSignedCertificate(pair.public.encoded, serial, notBefore, notAfter) { tbs ->
        Signature.getInstance("SHA256withECDSA").run {
            initSign(pair.private)
            update(tbs)
            sign()
        }
    }

    private fun parsed(der: ByteArray) = CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate

    private fun bouncyCastle(pair: KeyPair, signature: String, serial: BigInteger = BigInteger.TEN): X509CertificateHolder {
        val name = X500Name("CN=tyba")
        return JcaX509v3CertificateBuilder(name, serial, Date(from.toEpochMilliseconds()), Date(to.toEpochMilliseconds()), name, pair.public).build(JcaContentSignerBuilder(signature).build(pair.private))
    }

    @Test fun javaReadsAndVerifiesTheCertificate() {
        val certificate = parsed(written())
        certificate.verify(pair.public)
        assertEquals(3, certificate.version)
        assertEquals("SHA256withECDSA", certificate.sigAlgName)
        assertEquals("CN=tyba", certificate.subjectX500Principal.name)
        assertEquals("CN=tyba", certificate.issuerX500Principal.name)
        assertEquals(BigInteger("01020304", 16), certificate.serialNumber)
        assertEquals(Date(from.toEpochMilliseconds()), certificate.notBefore)
        assertEquals(Date(to.toEpochMilliseconds()), certificate.notAfter)
        assertContentEquals(pair.public.encoded, certificate.publicKey.encoded)
    }

    @Test fun theSignedPartIsBouncyCastlesByteForByte() {
        for (serial in listOf("7f", "80", "0000ff00", "ffffffffffffffff").map { it.hexToByteArray() }) {
            val expected = bouncyCastle(pair, "SHA256withECDSA", BigInteger(1, serial)).toASN1Structure().tbsCertificate.encoded
            assertContentEquals(expected, parsed(written(serial)).tbsCertificate, serial.toHexString())
        }
    }

    @Test fun aYearFrom2050OnTakesTheLongForm() {
        for (time in listOf("2049-12-31T23:59:59Z", "2050-01-01T00:00:00Z").map(Instant::parse)) {
            assertEquals(Date(time.toEpochMilliseconds()), parsed(written(notAfter = time)).notAfter)
        }
    }

    @Test fun theKeyReadBackIsTheOneJavaReads() {
        assertContentEquals(pair.public.encoded, p256KeyOf(written()))
        val other = DeviceIdentity.generate().certificate
        assertContentEquals(other.publicKey, p256KeyOf(other.der))
    }

    @Test fun aKeyThatIsNotP256IsRefused() {
        val others = listOf(bouncyCastle(keys("RSA"), "SHA256withRSA"), bouncyCastle(keys("EC", "secp384r1"), "SHA256withECDSA"))
        for (certificate in others) assertFailsWith<IllegalArgumentException> { p256KeyOf(certificate.encoded) }
        assertFailsWith<IllegalArgumentException> { selfSignedCertificate(keys("RSA").public.encoded, byteArrayOf(1), from, to) { it } }
    }

    @Test fun aCertificateCutShortOrWithMoreBehindItIsRefused() {
        val whole = written()
        for (length in whole.indices) assertFailsWith<IllegalArgumentException>("cut to $length") { p256KeyOf(whole.copyOf(length)) }
        assertFailsWith<IllegalArgumentException> { p256KeyOf(whole + 0) }
    }

    @Test fun aLengthThatIsNotTheShortestOrIsTooLongIsRefused() {
        val body = written().drop(4).toByteArray()
        for (length in listOf("80", "830001ff", "84ffffffff", "8900000000000000ffff", "ff")) {
            assertFailsWith<IllegalArgumentException>(length) { p256KeyOf(byteArrayOf(0x30) + length.hexToByteArray() + body) }
        }
    }

    private fun check(der: ByteArray, at: Instant = from) = requireSelfSigned(der, at) { key, signed, signature ->
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(key)))
            update(signed)
            verify(signature)
        }
    }

    @Test fun aCertificateSignedByItsOwnKeyIsAcceptedWhileItIsValid() {
        for (der in listOf(written(), bouncyCastle(pair, "SHA256withECDSA").encoded, DeviceIdentity.generate().certificate.der)) check(der, at = Instant.parse("2027-01-01T00:00:00Z"))
        for (time in listOf(from, to)) check(written(), time)
        for (time in listOf(from - 1.seconds, to + 1.seconds)) assertFailsWith<IllegalArgumentException>("$time") { check(written(), time) }
        assertFailsWith<IllegalArgumentException> { check(written(notAfter = Instant.parse("2049-12-31T23:59:59Z")), Instant.parse("2050-01-01T00:00:00Z")) }
    }

    @Test fun aCertificateAnotherKeySignedIsRefused() {
        val name = X500Name("CN=tyba")
        val builder = JcaX509v3CertificateBuilder(name, BigInteger.TEN, Date(from.toEpochMilliseconds()), Date(to.toEpochMilliseconds()), name, pair.public)
        val foreign = builder.build(JcaContentSignerBuilder("SHA256withECDSA").build(keys("EC", "secp256r1").private)).encoded
        assertFailsWith<IllegalArgumentException> { check(foreign) }
        assertFailsWith<IllegalArgumentException> { check(builder.build(JcaContentSignerBuilder("SHA384withECDSA").build(pair.private)).encoded) }
    }
}
