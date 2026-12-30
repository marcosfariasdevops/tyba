package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest

public class UnsignedExtension(public val manifest: Manifest, public val manifestBytes: ByteArray, public val bundleBytes: ByteArray)

public fun parseUnsignedExtension(manifest: ByteArray, bundle: ByteArray): UnsignedExtension {
    if (bundle.isEmpty()) throw ExtensionRejected("empty bundle")
    val text = strictUtf8(manifest)
    requireApiOf(text)
    val m = runCatching { lenientJson.decodeFromString<Manifest>(text) }
        .getOrElse { throw ExtensionRejected("bad manifest: ${it.message}") }
    requireLoadable(m)
    strictUtf8(bundle)
    return UnsignedExtension(m, manifest, bundle)
}

internal expect fun unzip(bytes: ByteArray): Map<String, ByteArray>
