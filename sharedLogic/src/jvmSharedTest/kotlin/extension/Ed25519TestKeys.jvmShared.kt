package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import org.bouncycastle.math.ec.rfc8032.Ed25519
import java.security.SecureRandom

internal actual fun generateEd25519KeyPair(): Pair<ByteArray, ByteArray> {
    val secret = ByteArray(Ed25519.SECRET_KEY_SIZE).also { Ed25519.generatePrivateKey(SecureRandom(), it) }
    val public = ByteArray(Ed25519.PUBLIC_KEY_SIZE).also { Ed25519.generatePublicKey(secret, 0, it, 0) }
    return secret to public
}

internal actual fun signEd25519(secret: ByteArray, message: ByteArray): ByteArray = ByteArray(Ed25519.SIGNATURE_SIZE).also { Ed25519.sign(secret, 0, message, 0, message.size, it, 0) }
