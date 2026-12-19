package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

internal actual fun readFb2Protected(block: () -> Fb2Book): Fb2Book = try {
    block()
} catch (e: StackOverflowError) {
    throw BookRejected(BookRejection.BROKEN, "elements nested too deep", e)
}
