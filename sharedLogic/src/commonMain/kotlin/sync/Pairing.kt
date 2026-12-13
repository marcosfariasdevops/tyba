package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.DigestAlgorithm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.newDigest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom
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

internal fun newNonce(): ByteArray = secureRandom().nextBytes(16)

internal fun sha256(vararg parts: ByteArray): ByteArray = newDigest(DigestAlgorithm.SHA256).run {
    parts.forEach { update(it) }
    finish()
}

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

/**
 * The pairing exchange after both hellos: the dialer commits to its nonce, the listener answers with its own, the dialer reveals,
 * then both users say whether the codes match. [ask] shows the code and returns the user's answer, null when none came in time;
 * [onAccepted] runs once this side said yes and waits for the peer. Returns null when both accepted.
 */
internal suspend fun exchangePairing(
    channel: MessageChannel,
    dialed: Boolean,
    mine: X509Certificate,
    theirs: X509Certificate,
    ask: suspend (code: String) -> Boolean?,
    onAccepted: () -> Unit = {},
): PairingFailure? {
    val code = if (dialed) {
        val nonce = newNonce()
        channel.send(Message.Commit(commitment(nonce)))
        val other = (channel.receive() as? Message.Nonce)?.nonce?.let { Base64.decode(it) } ?: return PairingFailure.PROTOCOL
        channel.send(Message.Reveal(Base64.encode(nonce)))
        pairingCode(mine, theirs, nonce, other)
    } else {
        val commit = (channel.receive() as? Message.Commit)?.hash ?: return PairingFailure.PROTOCOL
        val nonce = newNonce()
        channel.send(Message.Nonce(Base64.encode(nonce)))
        val other = (channel.receive() as? Message.Reveal)?.nonce?.let { Base64.decode(it) } ?: return PairingFailure.PROTOCOL
        if (commitment(other) != commit) return PairingFailure.MISMATCH
        pairingCode(theirs, mine, other, nonce)
    }
    val yes = ask(code)
    if (yes == null) {
        channel.send(Message.Confirm(false))
        return PairingFailure.TIMEOUT
    }
    channel.send(Message.Confirm(yes))
    if (yes) onAccepted()
    val other = (channel.receive() as? Message.Confirm)?.accepted ?: return PairingFailure.PROTOCOL
    return if (yes && other) null else PairingFailure.DECLINED
}
