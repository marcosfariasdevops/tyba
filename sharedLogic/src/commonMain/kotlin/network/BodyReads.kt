package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.readBuffer
import kotlinx.io.readByteArray

/**
 * Reads the bytes there are, up to [length], into [into]; -1 only at the end of the body. Ktor's `readAvailable` gives -1 too when the
 * channel broke before the call, so half a body passes for a whole one; this throws what broke it, as okio's IOException.
 */
public suspend fun ByteReadChannel.readOrThrow(into: ByteArray, offset: Int = 0, length: Int = into.size - offset): Int = asIoFailure {
    readAvailable(into, offset, length).also { if (it < 0) throwIfBroken() }
}

/** What is left of the body, null when that is more than [max] bytes. Throws when it broke off, which Ktor's `readBuffer(max)` does not. */
internal suspend fun ByteReadChannel.readCapped(max: Long): ByteArray? = asIoFailure {
    readBuffer(max + 1).readByteArray().also { throwIfBroken() }.takeIf { it.size <= max }
}

private fun ByteReadChannel.throwIfBroken() {
    closedCause?.let { throw it }
}
