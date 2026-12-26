package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

private const val GZIP_FLAGS = 3
private const val GZIP_FHCRC = 0x02
private const val GZIP_FEXTRA = 0x04
private const val GZIP_XLEN = 10

/**
 * Whether [gzip] has a header checksum over an empty extra field. okio's GzipSource throws a NullPointerException, not an IOException, on one
 * that ends there, so untrusted input is refused before it is read; common gzip writers write no header checksum.
 */
internal fun hasHeaderCrcOverEmptyExtra(gzip: ByteArray): Boolean {
    if (gzip.size < GZIP_XLEN + 2) return false
    val flags = gzip[GZIP_FLAGS].toInt()
    val crcOverExtra = (flags and GZIP_FHCRC) != 0 && (flags and GZIP_FEXTRA) != 0
    return crcOverExtra && gzip[GZIP_XLEN].toInt() == 0 && gzip[GZIP_XLEN + 1].toInt() == 0
}
