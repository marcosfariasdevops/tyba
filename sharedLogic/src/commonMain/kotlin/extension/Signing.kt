package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.AudienceSerializer
import io.gitlab.marcosfariasdev.tyba.extensionapi.ExtensionOrigin
import io.gitlab.marcosfariasdev.tyba.extensionapi.LenientOriginSerializer
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.ED25519_PUBLIC_KEY_SIZE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.ED25519_SIGNATURE_SIZE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.ed25519Verify
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha256Of
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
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
    /** Shown in the repo browser only; the signed manifest's origin is what the installed page shows. Never used for install or trust. */
    @Serializable(with = LenientOriginSerializer::class)
    val origin: ExtensionOrigin? = null,
    /** Informative repo browser metadata only; the signed manifest is the source of truth for installation and trust. */
    @Serializable(with = LenientIndexAudienceSerializer::class)
    val audience: Audience? = null,
)

private object LenientIndexAudienceSerializer : KSerializer<Audience?> {
    private val inner = AudienceSerializer.nullable
    override val descriptor: SerialDescriptor = inner.descriptor

    override fun deserialize(decoder: Decoder): Audience? {
        val json = decoder as? JsonDecoder ?: return inner.deserialize(decoder)
        // why: the API serializer handles unknown strings, while other JSON values should count as absent
        val value = json.decodeJsonElement() as? JsonPrimitive ?: return null
        return if (value.isString) json.json.decodeFromJsonElement(AudienceSerializer, value) else null
    }

    override fun serialize(encoder: Encoder, value: Audience?): Unit = inner.serialize(encoder, value)
}

public class VerifiedExtension(public val manifest: Manifest, public val code: String)

internal val lenientJson = Json { ignoreUnknownKeys = true }

public fun parseIndex(json: String): RepoIndex = lenientJson.decodeFromString(json)

public fun decodeKey(base64: String): ByteArray = Base64.decode(base64).also { if (it.size != ED25519_PUBLIC_KEY_SIZE) throw ExtensionRejected("bad repo key") }

internal fun sha256(bytes: ByteArray): ByteArray = sha256Of(bytes)

// why: hashing each file first gives a fixed-length message, so no split point between the two files is ambiguous
public fun signedMessage(manifest: ByteArray, bundle: ByteArray): ByteArray = sha256(manifest) + sha256(bundle)

public fun fingerprint(key: ByteArray): String = sha256(key).take(16).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }.chunked(4).joinToString(":")

// why: the signature covers raw bytes but the database keeps text; lossy decoding would store text that never verifies again
internal fun strictUtf8(bytes: ByteArray): String = try {
    bytes.decodeToString(throwOnInvalidSequence = true)
} catch (_: CharacterCodingException) {
    throw ExtensionRejected("not valid UTF-8")
}

public fun verifyExtension(repoKey: ByteArray, manifest: ByteArray, bundle: ByteArray, signatureBase64: String): VerifiedExtension {
    val sig = runCatching { Base64.decode(signatureBase64) }.getOrNull()
    val msg = signedMessage(manifest, bundle)
    if (sig?.size != ED25519_SIGNATURE_SIZE || !ed25519Verify(sig, repoKey, msg)) {
        throw ExtensionRejected("signature check failed")
    }
    val text = strictUtf8(manifest)
    requireApiOf(text)
    val m = runCatching { lenientJson.decodeFromString<Manifest>(text) }
        .getOrElse { throw ExtensionRejected("bad manifest: ${it.message}") }
    requireLoadable(m)
    return VerifiedExtension(m, strictUtf8(bundle))
}
