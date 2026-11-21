package io.gitlab.marcosfariasdev.tyba.core.sync

import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import kotlin.io.encoding.Base64

/** Where pairing stands, for the pairing screen. */
public sealed interface PairingState {
    /** This device accepts a pairing request from another one. */
    public data object Open : PairingState
    public data class Connecting(val address: String) : PairingState
    /** Both devices show [code]; the user says whether they match. */
    public data class Compare(val code: String, val peerId: String, val peerName: String) : PairingState
    public data class Waiting(val peerName: String) : PairingState
    public data class Paired(val peerName: String) : PairingState
    public data class Failed(val reason: PairingFailure) : PairingState
}

public enum class PairingFailure { UNREACHABLE, CLOSED, MISMATCH, DECLINED, TIMEOUT, PROTOCOL, VERSION }

internal fun newNonce(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

internal fun sha256(vararg parts: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").run { parts.forEach { update(it) }; digest() }

internal fun commitment(nonce: ByteArray): String = Base64.encode(sha256(nonce))

/**
 * The 6 digits both devices show. They bind both certificates and both nonces; the one who dials commits to its nonce before it sees the other's,
 * so a device in the middle, which holds different certificates on each side, gets two different codes except by a one-in-a-million chance.
 */
internal fun pairingCode(dialer: X509Certificate, listener: X509Certificate, dialerNonce: ByteArray, listenerNonce: ByteArray): String {
    val h = sha256(dialer.encoded, listener.encoded, dialerNonce, listenerNonce)
    val v = ((h[0].toLong() and 0xff) shl 24) or ((h[1].toLong() and 0xff) shl 16) or ((h[2].toLong() and 0xff) shl 8) or (h[3].toLong() and 0xff)
    return (v % 1_000_000).toString().padStart(6, '0')
}
