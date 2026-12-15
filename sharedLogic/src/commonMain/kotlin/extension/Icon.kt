package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import kotlin.io.encoding.Base64

public const val MAX_ICON_BYTES: Int = 64 * 1024

private const val PNG_PREFIX = "data:image/png;base64,"
private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

/** The PNG bytes of a `data:image/png;base64,` URI of at most [MAX_ICON_BYTES], or null when [uri] is null or not one. Never throws. */
public fun pngDataUriBytes(uri: String?): ByteArray? {
    val u = uri?.trim()?.takeIf { it.startsWith(PNG_PREFIX) } ?: return null
    val bytes = runCatching { Base64.Default.decode(u.removePrefix(PNG_PREFIX)) }.getOrNull() ?: return null
    val ok = bytes.size in (PNG_SIGNATURE.size + 1)..MAX_ICON_BYTES &&
        PNG_SIGNATURE.indices.all { bytes[it] == PNG_SIGNATURE[it] }
    return bytes.takeIf { ok }
}

/** The icon's PNG bytes, or null when there is none or it is invalid. Never throws. */
public fun Manifest.iconBytes(): ByteArray? = pngDataUriBytes(icon)

/** Same for an installed extension; null when its stored manifest does not parse. */
public fun InstalledExtension.iconBytes(): ByteArray? = runCatching { parsedManifest() }.getOrNull()?.iconBytes()
