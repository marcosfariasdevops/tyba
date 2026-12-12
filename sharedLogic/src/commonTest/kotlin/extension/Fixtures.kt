package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import org.bouncycastle.math.ec.rfc8032.Ed25519
import java.security.SecureRandom
import kotlin.io.encoding.Base64

internal fun manifest(
    domains: List<String> = listOf("example.org"),
    minApi: String = "2.0.0",
    userDomains: Boolean = false,
) = Manifest("test.ext", "Test", "1.0.0", minApi, domains, setOf(Capability.SEARCH), userDomains, audience = Audience.GENERAL)

internal class Keys {
    val secret = ByteArray(Ed25519.SECRET_KEY_SIZE).also { Ed25519.generatePrivateKey(SecureRandom(), it) }
    val public = ByteArray(Ed25519.PUBLIC_KEY_SIZE).also { Ed25519.generatePublicKey(secret, 0, it, 0) }

    fun sign(manifest: ByteArray, bundle: ByteArray): String {
        val msg = signedMessage(manifest, bundle)
        val sig = ByteArray(Ed25519.SIGNATURE_SIZE)
        Ed25519.sign(secret, 0, msg, 0, msg.size, sig, 0)
        return Base64.encode(sig)
    }
}
