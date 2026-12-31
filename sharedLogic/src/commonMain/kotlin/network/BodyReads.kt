package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.HttpStatement
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.readBuffer
import kotlinx.io.readByteArray
import okio.IOException
import kotlinx.io.IOException as KtorIoException

/**
 * Reads the bytes there are, up to [length], into [into]; -1 only at the end of the body. Ktor's `readAvailable` gives -1 too when the
 * channel broke before the call, so half a body passes for a whole one; this throws what broke it, as okio's IOException.
 */
public suspend fun ByteReadChannel.readOrThrow(into: ByteArray, offset: Int = 0, length: Int = into.size - offset): Int = asOkioFailure {
    readAvailable(into, offset, length).also { if (it < 0) throwIfBroken() }
}

/**
 * Runs [block] on the answer as it arrives. Ktor's `execute` fails with what broke the body, even when [block] threw something else, and
 * off the JVM that is not okio's IOException; this throws that one.
 */
public suspend fun <T> HttpStatement.executeOrThrow(block: suspend (HttpResponse) -> T): T = asOkioFailure { execute(block) }

/** What is left of the body, null when that is more than [max] bytes. Throws when it broke off, which Ktor's `readBuffer(max)` does not. */
internal suspend fun ByteReadChannel.readCapped(max: Long): ByteArray? = asOkioFailure {
    readBuffer(max + 1).readByteArray().also { throwIfBroken() }.takeIf { it.size <= max }
}

private fun ByteReadChannel.throwIfBroken() {
    closedCause?.let { throw it }
}

// why: unlike asIoFailure, a failure that is no IOException stays what it is
private inline fun <T> asOkioFailure(block: () -> T): T = runCatching(block).getOrElse {
    throw if (it is IOException || it !is KtorIoException) it else IOException(it.message, it)
}
