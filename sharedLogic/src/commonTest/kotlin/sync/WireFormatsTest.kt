package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.watchFingerprint
import okio.Buffer
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

// why: the fixtures freeze today's identity, pairing and wire formats so a refactor of the X.509, KeyStore and stream code keeps every byte.
// Two P-256 keys and self-signed CN=tyba certificates were made once with openssl (ecparam, pkcs8 -topk8, req -x509). Every expected value
// below was computed outside Kotlin with python hashlib from the exact algorithm in the code: deviceId is the first 16 bytes of
// SHA-256(SubjectPublicKeyInfo DER) in hex, watchFingerprint the whole digest in hex, pairingCode the first 4 bytes of
// SHA-256(dialerDER + listenerDER + dialerNonce + listenerNonce) big-endian modulo 1000000, zero-padded to 6 digits.
class WireFormatsTest {
    private val keyA = "MIGHAgEAMBMGByqGSM49AgEGCCqGSM49AwEHBG0wawIBAQQgD/KvOgYB8cudRVNPe8HvWKXhqyx6MeVSQgiXiFJXgZahRANCAATAWD9hJ63BzsEuAnI3wBjBVXDXSh8Xeph8KhByXKgc1zXcTNZmaXQnuIpuARrdepXmFdsY6LIAYYly0WpC+IGO" // gitleaks:allow (throwaway test key)
    private val certA = "MIIBVDCB+qADAgECAhQXG9W6//+fhUaBCGmCWq8vC77OxzAKBggqhkjOPQQDAjAPMQ0wCwYDVQQDDAR0eWJhMCAXDTI2MTIxMzE1NTQxMloYDzIxMjYxMTE5MTU1NDEyWjAPMQ0wCwYDVQQDDAR0eWJhMFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEwFg/YSetwc7BLgJyN8AYwVVw10ofF3qYfCoQclyoHNc13EzWZml0J7iKbgEa3XqV5hXbGOiyAGGJctFqQviBjqMyMDAwHQYDVR0OBBYEFEL0NTL/GE1YL/cPOc7f5YvMHDIWMA8GA1UdEwEB/wQFMAMBAf8wCgYIKoZIzj0EAwIDSQAwRgIhAOafDu7hE+/XCTYdHb/Zc5T/Lg0f2hFkmcbO+0X0RGgaAiEA7j8mydjx/iLCNB/nJ68QcYANEfrvTA/vuSV3lraYmug="
    private val keyB = "MIGHAgEAMBMGByqGSM49AgEGCCqGSM49AwEHBG0wawIBAQQgLq6sDC7dzrEAdxHWD57GhIL3qLWqoiWghaFsRfDSf1uhRANCAAQ4ZWoeWI27urKLdAb5Ts+o3PWHCOov44onoHqSDbPscTxzAiNfjJ3L9MlIKIWOX5Aq4dsezB78QjFWF6u48edY" // gitleaks:allow (throwaway test key)
    private val certB = "MIIBUzCB+qADAgECAhRB9bOqivR9mq2OCK5x+bE6HrhT5zAKBggqhkjOPQQDAjAPMQ0wCwYDVQQDDAR0eWJhMCAXDTI2MTIxMzE1NTQxMloYDzIxMjYxMTE5MTU1NDEyWjAPMQ0wCwYDVQQDDAR0eWJhMFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEOGVqHliNu7qyi3QG+U7PqNz1hwjqL+OKJ6B6kg2z7HE8cwIjX4ydy/TJSCiFjl+QKuHbHswe/EIxVheruPHnWKMyMDAwHQYDVR0OBBYEFKllXIBdrC8l+m0ZGwtgy0sfNiNyMA8GA1UdEwEB/wQFMAMBAf8wCgYIKoZIzj0EAwIDSAAwRQIgb7zvV/V6KUj3SzkwWydupa0byg98DuqlyqQBXMbkBf4CIQDPWxLwTfudz/FTipzcyl+QwMT8usB/qpqd/VM93L0CTQ=="
    private val nonceDialer = ByteArray(16) { it.toByte() }
    private val nonceListener = ByteArray(16) { (it + 16).toByte() }

    private fun identity(key: String, cert: String) = "$key.$cert"

    @Test fun anEncodedIdentityDecodesToTheSameKeyAndCertificate() {
        val decoded = assertNotNull(DeviceIdentity.decode(identity(keyA, certA)))
        assertEquals(certA, Base64.encode(decoded.certificate.der))
        assertEquals(certA, decoded.certificateText)
        assertEquals(keyA, Base64.encode(decoded.keyPkcs8))
        assertEquals("93eebb42db056d2824ea529623c6b9f1", decoded.id)
    }

    @Test fun anIdentityEncodesToTheIdenticalString() {
        assertEquals(identity(keyA, certA), assertNotNull(DeviceIdentity.decode(identity(keyA, certA))).encode())
        assertEquals(identity(keyB, certB), assertNotNull(DeviceIdentity.decode(identity(keyB, certB))).encode())
    }

    @Test fun anIdentityKeepsItsOwnCopyOfTheConstructorBytes() {
        val key = Base64.decode(keyA)
        val der = Base64.decode(certA)
        val device = DeviceIdentity(key, DeviceCertificate(der))
        key.fill(0)
        der.fill(0)
        assertEquals(identity(keyA, certA), device.encode())
        assertEquals(certificateOf(certA), device.certificate)
    }

    @Test fun editingReturnedBytesCannotChangeAnIdentityOrItsPairingCode() {
        val device = assertNotNull(DeviceIdentity.decode(identity(keyA, certA)))
        val cert = device.certificate
        val hash = cert.hashCode()
        cert.der.fill(0)
        cert.publicKey.fill(0)
        device.keyPkcs8.fill(0)
        assertEquals(hash, cert.hashCode())
        assertEquals(certificateOf(certA), cert)
        assertEquals(device.id, deviceIdOf(cert))
        assertEquals("623291", pairingCode(cert, certificateOf(certB), nonceDialer, nonceListener))
        assertEquals(keyA, Base64.encode(device.keyPkcs8))
        assertEquals(identity(keyA, certA), device.encode())
    }

    @Test fun deviceIdsAreTheHalfDigestOfThePublicKey() {
        assertEquals("93eebb42db056d2824ea529623c6b9f1", deviceIdOf(certificateOf(certA)))
        assertEquals("8db25c5d1e3f8dc6ad2f586d6d84ab5e", deviceIdOf(certificateOf(certB)))
    }

    @Test fun watchFingerprintsAreTheFullDigestOfThePublicKey() {
        assertEquals("93eebb42db056d2824ea529623c6b9f195957e07c7422b245eedc0d55027f20d", watchFingerprint(certificateOf(certA)))
        assertEquals("8db25c5d1e3f8dc6ad2f586d6d84ab5e4e919978ad9f4a57e1250f81b0a38285", watchFingerprint(certificateOf(certB)))
    }

    @Test fun pairingCodesBindBothCertificatesAndBothNonces() {
        val a = certificateOf(certA)
        val b = certificateOf(certB)
        assertEquals("623291", pairingCode(a, b, nonceDialer, nonceListener))
        assertEquals("968010", pairingCode(b, a, nonceDialer, nonceListener))
    }

    @Test fun aNonceCommitmentIsTheBase64OfItsDigest() {
        assertEquals("vkXLJgW/Nr695oSEGijw/UPGmFCj3OX+26aZKO46iZE=", commitment(nonceDialer))
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    private fun syncFrame(m: Message): String = hex(Buffer().also { it.writeMessage(m) }.readByteArray())

    private fun readSync(hex: String): Message? = Buffer().write(hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()).readMessage()

    private fun assertSyncFrame(expected: String, message: Message) {
        assertEquals(expected, syncFrame(message))
        assertEquals(message, readSync(expected))
    }

    @Test fun syncFramesAreABigEndianLengthThenJson() {
        // why: the hex is the 4-byte length, then {"type":"hello","name":"Phone","dbVersion":24,"protocol":4,"pairing":false,"app":null,"platform":null}
        assertSyncFrame("000000667b2274797065223a2268656c6c6f222c226e616d65223a2250686f6e65222c22646256657273696f6e223a32342c2270726f746f636f6c223a342c2270616972696e67223a66616c73652c22617070223a6e756c6c2c22706c6174666f726d223a6e756c6c7d", Message.Hello("Phone", 24))
        assertSyncFrame("000000227b2274797065223a22636f6e6669726d222c226163636570746564223a747275657d", Message.Confirm(true))
        assertSyncFrame("0000000f7b2274797065223a2270696e67227d", Message.Ping)
        assertSyncFrame("000000287b2274797065223a2270616365222c2270696e6745766572794d696c6c6973223a3234303030307d", Message.Pace(240_000))
        assertSyncFrame("0000001e7b2274797065223a22627965222c22726561736f6e223a22646f6e65227d", Message.Bye("done"))
    }
}
