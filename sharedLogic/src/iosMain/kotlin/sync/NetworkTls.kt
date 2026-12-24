@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.algorithms.EC
import dev.whyoleg.cryptography.algorithms.ECDSA
import dev.whyoleg.cryptography.algorithms.SHA256
import dev.whyoleg.cryptography.providers.cryptokit.CryptoKit
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.CoreFoundation.CFDataCreate
import platform.CoreFoundation.CFDataGetBytePtr
import platform.CoreFoundation.CFDataGetLength
import platform.CoreFoundation.CFDataRef
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Network.nw_parameters_copy_default_protocol_stack
import platform.Network.nw_parameters_create
import platform.Network.nw_parameters_create_secure_tcp
import platform.Network.nw_parameters_set_prefer_no_proxy
import platform.Network.nw_protocol_stack_set_transport_protocol
import platform.Network.nw_tcp_create_options
import platform.Network.nw_tls_copy_sec_protocol_options
import platform.Security.SecCertificateCopyData
import platform.Security.SecCertificateCreateWithData
import platform.Security.SecIdentityCreate
import platform.Security.SecKeyCreateWithData
import platform.Security.kSecAttrKeyClass
import platform.Security.kSecAttrKeyClassPrivate
import platform.Security.kSecAttrKeyType
import platform.Security.kSecAttrKeyTypeECSECPrimeRandom
import platform.Security.sec_certificate_copy_ref
import platform.Security.sec_identity_create
import platform.Security.sec_protocol_metadata_access_peer_certificate_chain
import platform.Security.sec_protocol_options_set_local_identity
import platform.Security.sec_protocol_options_set_max_tls_protocol_version
import platform.Security.sec_protocol_options_set_min_tls_protocol_version
import platform.Security.sec_protocol_options_set_peer_authentication_required
import platform.Security.sec_protocol_options_set_tls_resumption_enabled
import platform.Security.sec_protocol_options_set_tls_tickets_enabled
import platform.Security.sec_protocol_options_set_verify_block
import platform.Security.tls_protocol_version_TLSv13
import platform.darwin.NSObject
import platform.darwin.dispatch_queue_create
import kotlin.time.Clock

/** An uncompressed P-256 point: a byte that says so and the two coordinates, the end of its SubjectPublicKeyInfo. */
private const val POINT_SIZE = 65

private val ecdsa = CryptographyProvider.CryptoKit.get(ECDSA)
private val verifying = dispatch_queue_create("tyba.sync.verify", null)

/**
 * Connection parameters for TLS 1.3 that presents [identity] and takes any valid self-signed certificate from the other side: who may talk is
 * decided after the handshake, from the certificate's device id, not by a certificate authority (ADR 0007).
 */
internal fun syncParameters(identity: DeviceIdentity): NSObject {
    val mine = secIdentity(identity)
    val configure = { tls: NSObject? ->
        val options = nw_tls_copy_sec_protocol_options(tls)
        sec_protocol_options_set_local_identity(options, mine)
        // why: ADR 0007 promises TLS 1.3; a peer that offers only 1.2 is refused
        sec_protocol_options_set_min_tls_protocol_version(options, tls_protocol_version_TLSv13)
        sec_protocol_options_set_max_tls_protocol_version(options, tls_protocol_version_TLSv13)
        // why: a listener asks for no certificate by itself
        sec_protocol_options_set_peer_authentication_required(options, true)
        // why: a resumed session carries no certificate, and the device id is read from it on every connection
        sec_protocol_options_set_tls_resumption_enabled(options, false)
        sec_protocol_options_set_tls_tickets_enabled(options, false)
        sec_protocol_options_set_verify_block(options, { metadata, _, complete -> complete?.invoke(isSelfSigned(metadata)) }, verifying)
    }
    // why: TCP keeps the options it is made with
    return direct(nw_parameters_create_secure_tcp(configure) {})
}

/** Connection parameters for TCP alone. */
// why: `_nw_parameters_configure_protocol_disable` is known by its address, and Kotlin hands the system a block of its own in its place
internal fun plainParameters(): NSObject = direct(nw_parameters_create()).also {
    nw_protocol_stack_set_transport_protocol(nw_parameters_copy_default_protocol_stack(it), nw_tcp_create_options())
}

private fun direct(parameters: NSObject?): NSObject = checkNotNull(parameters) { "no connection parameters" }.also {
    // why: a peer is on this network or a VPN, where a proxy set for the web does not lead
    nw_parameters_set_prefer_no_proxy(it, true)
}

/** The certificates the peer of a handshake presented. */
internal fun peerCertificates(metadata: NSObject?): List<ByteArray> = buildList {
    sec_protocol_metadata_access_peer_certificate_chain(metadata) { certificate ->
        val reference = sec_certificate_copy_ref(certificate)
        val data = SecCertificateCopyData(reference)
        add(data.toByteArray())
        CFRelease(data)
        CFRelease(reference)
    }
}

private fun isSelfSigned(metadata: NSObject?): Boolean = runCatching {
    requireSelfSigned(peerCertificates(metadata).single(), Clock.System.now()) { key, signed, signature ->
        ecdsa.publicKeyDecoder(EC.Curve.P256).decodeFromByteArrayBlocking(EC.PublicKey.Format.DER, key)
            .signatureVerifier(SHA256, ECDSA.SignatureFormat.DER).tryVerifySignatureBlocking(signed, signature)
    }
}.isSuccess

// why: made in memory, so the key is in no Keychain item of its own: the settings store already seals it (docs/network.md)
private fun secIdentity(identity: DeviceIdentity): NSObject {
    val secret = ecdsa.privateKeyDecoder(EC.Curve.P256).decodeFromByteArrayBlocking(EC.PrivateKey.Format.DER, identity.keyPkcs8).encodeToByteArrayBlocking(EC.PrivateKey.Format.RAW)
    val spki = identity.certificate.publicKey
    // why: the form SecKeyCreateWithData takes: the point, then the private number
    val key = (spki.copyOfRange(spki.size - POINT_SIZE, spki.size) + secret).toCfData()
    val der = identity.certificate.der.toCfData()
    val attributes = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
    CFDictionaryAddValue(attributes, kSecAttrKeyType, kSecAttrKeyTypeECSECPrimeRandom)
    CFDictionaryAddValue(attributes, kSecAttrKeyClass, kSecAttrKeyClassPrivate)
    val secKey = SecKeyCreateWithData(key, attributes, null)
    val certificate = SecCertificateCreateWithData(null, der)
    val made = if (secKey == null || certificate == null) null else SecIdentityCreate(null, certificate, secKey)
    try {
        return checkNotNull(made?.let(::sec_identity_create)) { "the system does not take the device identity" }
    } finally {
        listOf(made, certificate, secKey, attributes, der, key).forEach { release(it) }
    }
}

private fun release(reference: CPointer<*>?) {
    if (reference != null) CFRelease(reference)
}

private fun ByteArray.toCfData(): CFDataRef? = usePinned { CFDataCreate(null, it.addressOf(0).reinterpret(), size.convert()) }

private fun CFDataRef?.toByteArray(): ByteArray = CFDataGetBytePtr(this)?.readBytes(CFDataGetLength(this).toInt()) ?: ByteArray(0)
