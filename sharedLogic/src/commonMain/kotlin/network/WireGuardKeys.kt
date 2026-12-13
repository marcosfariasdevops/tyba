package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.x25519PrivateKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.x25519PublicKey
import java.util.Base64
import kotlin.random.Random

/** A WireGuard key pair, each key the standard base64 of 32 bytes. */
public data class WireGuardKeyPair(val privateKey: String, val publicKey: String) {
    /** Never prints the private key. */
    override fun toString(): String = "WireGuardKeyPair(publicKey=$publicKey)"
}

/**
 * A fresh X25519 key pair; [random] is a parameter so a test can fix it. Outside a test it must be a CSPRNG such as
 * `secureRandom()`, never a seeded or default `Random`.
 */
public fun generateWireGuardKeyPair(random: Random = secureRandom()): WireGuardKeyPair {
    val k = x25519PrivateKey(random)
    return WireGuardKeyPair(Base64.getEncoder().encodeToString(k), publicOf(k))
}

/** The public key (base64) of the base64 [privateKey]. */
public fun wireGuardPublicKey(privateKey: String): String = publicOf(Base64.getDecoder().decode(privateKey))

private fun publicOf(k: ByteArray): String = Base64.getEncoder().encodeToString(x25519PublicKey(k))
