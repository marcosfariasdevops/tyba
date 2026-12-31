package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import kotlin.io.encoding.Base64

internal fun manifest(
    domains: List<String> = listOf("example.org"),
    minApi: String = "2.0.0",
    userDomains: Boolean = false,
) = Manifest("test.ext", "Test", "1.0.0", minApi, domains, setOf(Capability.SEARCH), userDomains, audience = Audience.GENERAL)

internal class Keys {
    private val pair = generateEd25519KeyPair()
    val secret: ByteArray = pair.first
    val public: ByteArray = pair.second

    fun sign(manifest: ByteArray, bundle: ByteArray): String {
        val msg = signedMessage(manifest, bundle)
        return Base64.encode(signEd25519(secret, msg))
    }
}
