package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.signedMessage
import okio.Path
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Collections
import java.util.WeakHashMap

internal actual fun <K : Any, V : Any> weakFixtureMap(): MutableMap<K, V> = Collections.synchronizedMap(WeakHashMap())

internal actual fun tempDirectory(prefix: String): Path = Files.createTempDirectory(prefix).also { it.toFile().deleteOnExit() }.toOkioPath()

internal actual fun signManifestBundle(manifest: ByteArray, bundle: ByteArray): Pair<ByteArray, ByteArray> {
    val keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    val publicKey = keys.public.encoded.takeLast(32).toByteArray()
    val signer = Signature.getInstance("Ed25519").apply {
        initSign(keys.private)
        update(signedMessage(manifest, bundle))
    }
    return publicKey to signer.sign()
}
