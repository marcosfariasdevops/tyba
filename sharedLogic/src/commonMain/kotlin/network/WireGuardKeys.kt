package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import org.bouncycastle.math.ec.rfc7748.X25519
import java.security.SecureRandom
import kotlin.io.encoding.Base64

/** A WireGuard key pair, each key the standard base64 of 32 bytes. */
public data class WireGuardKeyPair(val privateKey: String, val publicKey: String) {
    /** Never prints the private key. */
    override fun toString(): String = "WireGuardKeyPair(publicKey=$publicKey)"
}

/** A fresh X25519 key pair; [random] is a parameter so a test can fix it. */
public fun generateWireGuardKeyPair(random: SecureRandom = SecureRandom()): WireGuardKeyPair {
    val k = ByteArray(X25519.SCALAR_SIZE)
    X25519.generatePrivateKey(random, k)
    return WireGuardKeyPair(Base64.encode(k), publicOf(k))
}

/** The public key (base64) of the base64 [privateKey]. */
public fun wireGuardPublicKey(privateKey: String): String = publicOf(Base64.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL).decode(privateKey))

private fun publicOf(k: ByteArray): String {
    val pub = ByteArray(X25519.POINT_SIZE)
    X25519.generatePublicKey(k, 0, pub, 0)
    return Base64.encode(pub)
}
