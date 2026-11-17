package io.gitlab.marcosfariasdev.tyba.core.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.bouncycastle.math.ec.rfc8032.Ed25519
import java.security.MessageDigest
import kotlin.io.encoding.Base64

@Serializable
public data class RepoIndex(val publicKey: String, val extensions: List<IndexEntry>)

@Serializable
public data class IndexEntry(
    val id: String,
    val name: String,
    val version: String,
    val manifest: String,
    val bundle: String,
    val signature: String,
)

public class VerifiedExtension(public val manifest: Manifest, public val code: String)

internal val lenientJson = Json { ignoreUnknownKeys = true }

public fun parseIndex(json: String): RepoIndex = lenientJson.decodeFromString(json)

public fun decodeKey(base64: String): ByteArray =
    Base64.decode(base64).also { if (it.size != Ed25519.PUBLIC_KEY_SIZE) throw ExtensionRejected("bad repo key") }

internal fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

// why: hashing each file first gives a fixed-length message, so no split point between the two files is ambiguous
public fun signedMessage(manifest: ByteArray, bundle: ByteArray): ByteArray = sha256(manifest) + sha256(bundle)

public fun fingerprint(key: ByteArray): String =
    sha256(key).take(16).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }.chunked(4).joinToString(":")

public fun verifyExtension(repoKey: ByteArray, manifest: ByteArray, bundle: ByteArray, signatureBase64: String): VerifiedExtension {
    val sig = runCatching { Base64.decode(signatureBase64) }.getOrNull()
    val msg = signedMessage(manifest, bundle)
    if (sig?.size != Ed25519.SIGNATURE_SIZE || !Ed25519.verify(sig, 0, repoKey, 0, msg, 0, msg.size)) {
        throw ExtensionRejected("signature check failed")
    }
    val m = runCatching { lenientJson.decodeFromString<Manifest>(manifest.decodeToString()) }
        .getOrElse { throw ExtensionRejected("bad manifest: ${it.message}") }
    requireLoadable(m)
    return VerifiedExtension(m, bundle.decodeToString())
}

public sealed interface KeyCheck {
    public data object Trusted : KeyCheck
    public data class FirstUse(val fingerprint: String) : KeyCheck
    public data object Mismatch : KeyCheck
}

public fun checkRepoKey(pinned: ByteArray?, presented: ByteArray): KeyCheck = when {
    pinned == null -> KeyCheck.FirstUse(fingerprint(presented))
    pinned.contentEquals(presented) -> KeyCheck.Trusted
    else -> KeyCheck.Mismatch
}
