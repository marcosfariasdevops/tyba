package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** The largest image a cover may be; a phone photo fits, a raw scan does not. */
public const val CUSTOM_COVER_MAX_BYTES: Int = 10 * 1024 * 1024

/** Why an image cannot become a cover. */
public class CoverRejected(public val reason: Reason) : Exception(reason.name) {
    public enum class Reason { NOT_AN_IMAGE, TOO_LARGE }
}

/** PNG, JPEG, WebP or GIF, by their first bytes. */
internal fun looksLikeImage(b: ByteArray): Boolean {
    fun at(i: Int, vararg v: Int) = b.size >= i + v.size && v.indices.all { b[i + it].toInt() and 0xFF == v[it] }
    return at(0, 0x89, 0x50, 0x4E, 0x47) || at(0, 0xFF, 0xD8, 0xFF) || (at(0, 0x52, 0x49, 0x46, 0x46) && at(8, 0x57, 0x45, 0x42, 0x50)) || at(0, 0x47, 0x49, 0x46, 0x38)
}
