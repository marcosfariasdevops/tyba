package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

/** Whether a connection's certificate names a device worth greeting: not this device, and the one dialed when a dial [expect]ed one. */
internal fun greets(peerId: String, selfId: String, expect: String?): Boolean = peerId != selfId && (expect == null || peerId == expect)

/** What [SyncService] does with a connection once the greeting is in (ADR 0007 and docs/sync.md). */
internal sealed interface Admission {
    /** Close without a word (a tunnel greeting on a connection this device dialed). */
    data object Drop : Admission

    /** Serve the peer's tunnel request ([Greeting.Tunnel]) under the relay rules. */
    data object Tunnel : Admission

    /** The versions differ: record [problem]; [pairingFailed]: this connection was for pairing, which fails with VERSION. */
    data class Mismatch(val problem: PeerProblem, val pairingFailed: Boolean) : Admission

    /** This device dialed to pair, but the peer is not open for pairing: pairing fails with CLOSED. */
    data object PairingClosedThere : Admission

    /** Run the pairing exchange; [claim]: this device answers and must take the one pairing slot first, else it replies Bye(BYE_PAIRING_CLOSED). */
    data class Pair(val claim: Boolean) : Admission

    /** Reply Bye([reason]) and close. */
    data class Reject(val reason: String) : Admission

    /** A group member: admit, register, run the session. */
    data object Admit : Admission
}

/**
 * The admission rules, in order: a tunnel request is served only on an accepted connection; a version mismatch ends it; a connection for
 * pairing (this device dialed with [pairingAsked], or the peer's hello asks) pairs when both sides are open for it; anything else needs a
 * group member ([member]). [pairingOpen]: this device shows its pairing code and no exchange runs.
 */
internal fun admission(greeting: Greeting, dialed: Boolean, pairingAsked: Boolean, pairingOpen: Boolean, member: Boolean): Admission {
    val hello = when (greeting) {
        is Greeting.Tunnel -> return if (dialed) Admission.Drop else Admission.Tunnel
        is Greeting.Ready -> greeting.hello
        is Greeting.Mismatch -> greeting.hello
    }
    val wantsPairing = if (dialed) pairingAsked else hello.pairing
    return when {
        greeting is Greeting.Mismatch -> Admission.Mismatch(greeting.problem, pairingFailed = wantsPairing)
        wantsPairing && dialed && !hello.pairing -> Admission.PairingClosedThere
        wantsPairing && dialed -> Admission.Pair(claim = false)
        wantsPairing && !pairingOpen -> Admission.Reject(BYE_PAIRING_CLOSED)
        wantsPairing -> Admission.Pair(claim = true)
        !member -> Admission.Reject(BYE_NOT_PAIRED)
        else -> Admission.Admit
    }
}
